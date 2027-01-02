package cz.sferaplay.system

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher

/**
 * Minimal pure-Kotlin ADB-over-TCP client targeting 127.0.0.1:5555 so the user can
 * toggle the stock TV launcher or switch the Digital Assistant role directly from
 * SferaPlay when local wireless/network ADB debugging is enabled on the device.
 */
actual object LocalAdbControl {
    private const val DEFAULT_HOST = "127.0.0.1"
    private const val DEFAULT_PORT = 5555
    private const val CONNECT_TIMEOUT_MS = 3_500
    private const val AUTH_TIMEOUT_MS = 25_000
    private const val SHELL_TIMEOUT_MS = 10_000

    private const val A_CNXN = 0x4e584e43
    private const val A_AUTH = 0x48545541
    private const val A_OPEN = 0x4e45504f
    private const val A_OKAY = 0x59414b4f
    private const val A_WRTE = 0x45545257
    private const val A_CLSE = 0x45534c43

    private const val ADB_AUTH_TOKEN = 1
    private const val ADB_AUTH_SIGNATURE = 2
    private const val ADB_AUTH_RSAPUBLICKEY = 3

    private const val ADB_PROTOCOL_VERSION = 0x01000000
    private const val ADB_MAX_DATA = 4096

    // ASN.1 DigestInfo prefix for SHA-1 used by ADB's RSA signature on the raw 20-byte token.
    private val SHA1_DIGEST_INFO_PREFIX = byteArrayOf(
        0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e,
        0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14
    )

    private val SAFE_PACKAGE_REGEX = Regex("^[a-zA-Z0-9._]+$")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(LocalAdbState(isSupported = false))
    actual val state: StateFlow<LocalAdbState> = _state.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    fun configure(context: Context) {
        appContext = context.applicationContext
        _state.update { it.copy(isSupported = true) }
    }

    actual fun testConnection(onDone: (Boolean, String) -> Unit) {
        runAction("id") { ok, out ->
            val msg = if (ok) "OK: ${out.trim().take(120)}" else out
            onDone(ok, msg)
        }
    }

    actual fun setStockLauncherEnabled(
        stockPackageName: String,
        enabled: Boolean,
        onDone: (Boolean, String) -> Unit
    ) {
        val pkg = stockPackageName.trim()
        if (!SAFE_PACKAGE_REGEX.matches(pkg)) {
            onDone(false, "Invalid package name")
            return
        }
        val cmd = if (enabled) {
            "pm enable $pkg"
        } else {
            // Safety guard: only disable stock launcher when SferaPlay's HOME alias is enabled.
            "cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME | grep -q 'cz.sferaplay/.HomeLauncherAlias' && pm disable-user --user 0 $pkg || echo 'SFERA_HOME_MISSING'"
        }
        runAction(cmd) { ok, out ->
            val failedGuard = out.contains("SFERA_HOME_MISSING")
            val finalOk = ok && !failedGuard
            TvAppsLauncher.refreshStatus()
            val msg = when {
                failedGuard -> "Nejprve zapni režim výchozího launcheru (SferaPlay HOME)."
                finalOk -> out.trim().ifBlank { "OK" }
                else -> out
            }
            onDone(finalOk, msg)
        }
    }

    actual fun setAssistantRole(
        targetPackageName: String,
        grantRecordAudio: Boolean,
        onDone: (Boolean, String) -> Unit
    ) {
        val pkg = targetPackageName.trim()
        if (!SAFE_PACKAGE_REGEX.matches(pkg)) {
            onDone(false, "Invalid package name")
            return
        }
        val grantPart = if (grantRecordAudio) "pm grant $pkg android.permission.RECORD_AUDIO ; " else ""
        val cmd = "${grantPart}cmd role add-role-holder android.app.role.ASSISTANT $pkg && echo 'ROLE_OK'"
        runAction(cmd) { ok, out ->
            val finalOk = ok && out.contains("ROLE_OK")
            RemoteKeyMapper.refreshStatus()
            onDone(finalOk, out.trim().ifBlank { if (finalOk) "OK" else "Failed" })
        }
    }

    private fun runAction(shellCommand: String, onDone: (Boolean, String) -> Unit) {
        val ctx = appContext
        if (ctx == null) {
            onDone(false, "ADB klient není inicializován.")
            return
        }
        if (_state.value.isBusy) return
        _state.update {
            it.copy(
                isBusy = true,
                status = LocalAdbStatus.CONNECTING,
                lastMessage = "Připojuji se na $DEFAULT_HOST:$DEFAULT_PORT…"
            )
        }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                executeShellCommand(ctx, shellCommand)
            }
            result.fold(
                onSuccess = { output ->
                    _state.update {
                        it.copy(
                            isBusy = false,
                            status = LocalAdbStatus.CONNECTED,
                            lastMessage = output.trim().take(160).ifBlank { "OK" }
                        )
                    }
                    onDone(true, output)
                },
                onFailure = { err ->
                    val msg = err.message?.takeIf { it.isNotBlank() } ?: err.javaClass.simpleName
                    _state.update {
                        it.copy(
                            isBusy = false,
                            status = LocalAdbStatus.ERROR,
                            lastMessage = msg.take(200)
                        )
                    }
                    onDone(false, msg)
                }
            )
        }
    }

    private fun executeShellCommand(ctx: Context, command: String): Result<String> = runCatching {
        val keyPair = loadOrCreateKeyPair(ctx)
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(DEFAULT_HOST, DEFAULT_PORT), CONNECT_TIMEOUT_MS)
            socket.soTimeout = AUTH_TIMEOUT_MS
            val input = socket.getInputStream()
            val output = socket.getOutputStream()

            // 1. Handshake
            val banner = "host::features=shell_v2,cmd\u0000".toByteArray(Charsets.UTF_8)
            writePacket(output, A_CNXN, ADB_PROTOCOL_VERSION, ADB_MAX_DATA, banner)

            var sentSignature = false
            var sentPublicKey = false
            var connected = false

            while (!connected) {
                val pkt = try {
                    readPacket(input)
                } catch (e: SocketTimeoutException) {
                    if (sentPublicKey) {
                        error("Vypršel čas čekání na potvrzení na obrazovce TV.")
                    }
                    throw e
                }
                when (pkt.command) {
                    A_CNXN -> {
                        connected = true
                    }
                    A_AUTH -> {
                        if (pkt.arg0 == ADB_AUTH_TOKEN) {
                            if (!sentSignature) {
                                val sig = signAdbToken(keyPair, pkt.data)
                                writePacket(output, A_AUTH, ADB_AUTH_SIGNATURE, 0, sig)
                                sentSignature = true
                            } else if (!sentPublicKey) {
                                _state.update {
                                    it.copy(
                                        status = LocalAdbStatus.AWAITING_AUTHORIZATION,
                                        lastMessage = "Potvrď dialog „Povolit ladění?“ na obrazovce TV…"
                                    )
                                }
                                val pubBytes = encodeAdbPublicKey(keyPair.public as RSAPublicKey, "sferaplay@localhost")
                                writePacket(output, A_AUTH, ADB_AUTH_RSAPUBLICKEY, 0, pubBytes)
                                sentPublicKey = true
                            } else {
                                error("ADB autentizace byla odmítnuta.")
                            }
                        }
                    }
                    else -> error("Neočekávaná ADB odpověď: 0x${pkt.command.toString(16)}")
                }
            }

            // 2. Open shell stream and read output
            socket.soTimeout = SHELL_TIMEOUT_MS
            val localId = 1
            val openPayload = "shell:$command\u0000".toByteArray(Charsets.UTF_8)
            writePacket(output, A_OPEN, localId, 0, openPayload)

            var remoteId = 0
            val resultBuf = ByteArrayOutputStream()
            while (true) {
                val pkt = try {
                    readPacket(input)
                } catch (_: EOFException) {
                    break
                } catch (_: SocketTimeoutException) {
                    break
                }
                when (pkt.command) {
                    A_OKAY -> {
                        if (pkt.arg1 == localId && remoteId == 0) {
                            remoteId = pkt.arg0
                        }
                    }
                    A_WRTE -> {
                        if (pkt.arg1 == localId) {
                            resultBuf.write(pkt.data)
                            val ackRemote = if (remoteId != 0) remoteId else pkt.arg0
                            writePacket(output, A_OKAY, localId, ackRemote, ByteArray(0))
                        }
                    }
                    A_CLSE -> {
                        if (pkt.arg1 == localId || pkt.arg0 == remoteId) {
                            writePacket(output, A_CLSE, localId, pkt.arg0, ByteArray(0))
                            break
                        }
                    }
                }
            }
            resultBuf.toString(Charsets.UTF_8.name())
        } finally {
            runCatching { socket.close() }
        }
    }

    private data class AdbPacket(
        val command: Int,
        val arg0: Int,
        val arg1: Int,
        val data: ByteArray
    )

    private fun writePacket(out: OutputStream, command: Int, arg0: Int, arg1: Int, data: ByteArray) {
        val checksum = data.fold(0) { acc, b -> acc + (b.toInt() and 0xFF) }
        val header = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(command)
        header.putInt(arg0)
        header.putInt(arg1)
        header.putInt(data.size)
        header.putInt(checksum)
        header.putInt(command xor -1)
        out.write(header.array())
        if (data.isNotEmpty()) {
            out.write(data)
        }
        out.flush()
    }

    private fun readPacket(input: InputStream): AdbPacket {
        val headerBytes = readFully(input, 24)
        val header = ByteBuffer.wrap(headerBytes).order(ByteOrder.LITTLE_ENDIAN)
        val command = header.int
        val arg0 = header.int
        val arg1 = header.int
        val dataLen = header.int
        header.int // checksum
        header.int // magic
        val data = if (dataLen > 0) readFully(input, dataLen) else ByteArray(0)
        return AdbPacket(command, arg0, arg1, data)
    }

    private fun readFully(input: InputStream, count: Int): ByteArray {
        val buf = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val read = input.read(buf, offset, count - offset)
            if (read < 0) throw EOFException("ADB stream closed")
            offset += read
        }
        return buf
    }

    private fun loadOrCreateKeyPair(ctx: Context): KeyPair {
        val dir = File(ctx.filesDir, "local_adb").apply { mkdirs() }
        val privFile = File(dir, "adbkey.der")
        val pubFile = File(dir, "adbkey_pub.der")
        if (privFile.isFile && pubFile.isFile) {
            val restored = runCatching {
                val kf = KeyFactory.getInstance("RSA")
                val priv = kf.generatePrivate(PKCS8EncodedKeySpec(privFile.readBytes()))
                val pub = kf.generatePublic(X509EncodedKeySpec(pubFile.readBytes()))
                KeyPair(pub, priv)
            }.getOrNull()
            if (restored != null) return restored
        }
        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048)
        val pair = kpg.generateKeyPair()
        privFile.writeBytes(pair.private.encoded)
        pubFile.writeBytes(pair.public.encoded)
        return pair
    }

    private fun signAdbToken(keyPair: KeyPair, token: ByteArray): ByteArray {
        val payload = ByteArray(SHA1_DIGEST_INFO_PREFIX.size + token.size)
        System.arraycopy(SHA1_DIGEST_INFO_PREFIX, 0, payload, 0, SHA1_DIGEST_INFO_PREFIX.size)
        System.arraycopy(token, 0, payload, SHA1_DIGEST_INFO_PREFIX.size, token.size)
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, keyPair.private)
        return cipher.doFinal(payload)
    }

    private fun encodeAdbPublicKey(pub: RSAPublicKey, comment: String): ByteArray {
        val modBytes = 256 // 2048-bit key
        val words = modBytes / 4 // 64
        val n = pub.modulus
        val r32 = BigInteger.ONE.shiftLeft(32)
        val r = BigInteger.ONE.shiftLeft(modBytes * 8)
        val rr = r.multiply(r).mod(n)
        val n0inv = r32.subtract(n.mod(r32).modInverse(r32)).toInt()

        val buf = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(words)
        buf.putInt(n0inv)
        buf.put(toLittleEndianFixed(n, modBytes))
        buf.put(toLittleEndianFixed(rr, modBytes))
        buf.putInt(pub.publicExponent.toInt())

        val b64 = Base64.encodeToString(buf.array(), Base64.NO_WRAP)
        return "$b64 $comment\u0000".toByteArray(Charsets.UTF_8)
    }

    private fun toLittleEndianFixed(value: BigInteger, size: Int): ByteArray {
        val bigEndian = value.toByteArray()
        val out = ByteArray(size)
        var outIdx = 0
        for (i in bigEndian.size - 1 downTo 0) {
            if (outIdx >= size) break
            out[outIdx++] = bigEndian[i]
        }
        return out
    }
}

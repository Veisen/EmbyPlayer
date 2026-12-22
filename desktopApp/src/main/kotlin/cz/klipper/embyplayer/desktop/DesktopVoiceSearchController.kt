package cz.klipper.embyplayer.desktop

import cz.klipper.embyplayer.voice.VoiceSearchController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.util.zip.ZipInputStream
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.TargetDataLine

class DesktopVoiceSearchController : VoiceSearchController {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _statusMessage = MutableStateFlow<String?>(null)
    override val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    override val isSupported: Boolean = true

    private var activeJob: Job? = null
    private var cachedModelDir: String? = null
    private var cachedModel: Model? = null

    private data class ModelSpec(val dirName: String, val url: String, val label: String)

    private val modelSpecs = listOf(
        ModelSpec(
            dirName = "vosk-model-small-cs-0.4-rhasspy",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-cs-0.4-rhasspy.zip",
            label = "český"
        ),
        ModelSpec(
            dirName = "vosk-model-small-en-us-0.15",
            url = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip",
            label = "anglický"
        )
    )

    override fun startVoiceSearch(onResult: (String) -> Unit, onError: (String) -> Unit) {
        if (activeJob?.isActive == true) {
            cancelVoiceSearch()
            return
        }

        activeJob = scope.launch {
            try {
                LibVosk.setLogLevel(LogLevel.WARNINGS)
                val model = ensureModel()
                if (!isActive) return@launch

                _statusMessage.value = "Poslouchám z mikrofonu… mluvte"
                val spokenText = captureAndRecognize(model)
                _statusMessage.value = null

                withContext(Dispatchers.Main) {
                    if (!spokenText.isNullOrBlank()) {
                        onResult(spokenText)
                    } else {
                        onError("Nepodařilo se zachytit žádnou řeč.")
                    }
                }
            } catch (t: Throwable) {
                _statusMessage.value = null
                withContext(Dispatchers.Main) {
                    onError("Hlasové vyhledávání: ${t.message ?: "Chyba mikrofonu"}")
                }
            }
        }
    }

    override fun cancelVoiceSearch() {
        activeJob?.cancel()
        activeJob = null
        _statusMessage.value = null
    }

    /**
     * Native libvosk on Windows converts JNI UTF-8 paths with ANSI codepage APIs, which fails when
     * the user's home directory contains diacritics (e.g. Czech characters). Prefer an ASCII-only
     * directory on Windows and migrate any previously downloaded model from user.home.
     */
    private fun resolveModelBaseDir(): File {
        val isWindows = System.getProperty("os.name").orEmpty().startsWith("Windows", ignoreCase = true)
        val legacyHomeDir = File(System.getProperty("user.home"), ".embyplayer/models")

        if (!isWindows) {
            if (isWritableDir(legacyHomeDir)) return legacyHomeDir
            val tmpDir = File(System.getProperty("java.io.tmpdir"), "embyplayer/models")
            tmpDir.mkdirs()
            return tmpDir
        }

        val candidates = buildList {
            if (isAsciiPath(legacyHomeDir)) add(legacyHomeDir)
            System.getenv("PUBLIC")?.takeIf { it.isNotBlank() }?.let {
                add(File(it, "EmbyPlayer\\models"))
            }
            add(File("C:\\Users\\Public\\EmbyPlayer\\models"))
            System.getenv("ProgramData")?.takeIf { it.isNotBlank() }?.let {
                add(File(it, "EmbyPlayer\\models"))
            }
            add(File(System.getProperty("java.io.tmpdir"), "EmbyPlayer\\models"))
            add(File("C:\\EmbyPlayer\\models"))
        }

        for (candidate in candidates) {
            if (isAsciiPath(candidate) && isWritableDir(candidate)) {
                return candidate
            }
        }
        legacyHomeDir.mkdirs()
        return legacyHomeDir
    }

    private fun isAsciiPath(file: File): Boolean =
        file.absolutePath.all { it.code in 32..126 }

    private fun isWritableDir(dir: File): Boolean {
        return runCatching {
            if (!dir.exists() && !dir.mkdirs()) return@runCatching false
            if (!dir.isDirectory) return@runCatching false
            val probe = File(dir, ".write-test.tmp")
            probe.writeText("ok")
            probe.delete()
            true
        }.getOrDefault(false)
    }

    private fun ensureModel(): Model {
        val baseDir = resolveModelBaseDir()
        val legacyHomeDir = File(System.getProperty("user.home"), ".embyplayer/models")

        // 1. Use already cached model in ASCII-safe baseDir
        for (spec in modelSpecs) {
            val dir = File(baseDir, spec.dirName)
            if (isValidModelDir(dir)) {
                runCatching { return loadOrReuseModel(dir) }
                    .onFailure { dir.deleteRecursively() }
            }
        }

        // 2. Migrate previously downloaded valid model from user.home if different path
        if (legacyHomeDir.absolutePath != baseDir.absolutePath) {
            for (spec in modelSpecs) {
                val legacyDir = File(legacyHomeDir, spec.dirName)
                val targetDir = File(baseDir, spec.dirName)
                if (isValidModelDir(legacyDir)) {
                    _statusMessage.value = "Připravuji ${spec.label} hlasový model…"
                    runCatching {
                        targetDir.deleteRecursively()
                        legacyDir.copyRecursively(targetDir, overwrite = true)
                        if (isValidModelDir(targetDir)) {
                            return loadOrReuseModel(targetDir)
                        }
                    }.onFailure {
                        targetDir.deleteRecursively()
                    }
                }
            }
        }

        // 3. Download primary (Czech) or fallback (English) small Vosk model (~44 MB)
        var lastError: Throwable? = null
        for (spec in modelSpecs) {
            val targetDir = File(baseDir, spec.dirName)
            val zipFile = File(baseDir, "${spec.dirName}.zip.tmp")
            try {
                _statusMessage.value = "Stahuji ${spec.label} hlasový model (~44 MB)…"
                downloadFile(spec.url, zipFile)
                _statusMessage.value = "Rozbaluji hlasový model…"
                targetDir.deleteRecursively()
                unzipToDir(zipFile, baseDir)
                zipFile.delete()
                if (isValidModelDir(targetDir)) {
                    return loadOrReuseModel(targetDir)
                } else {
                    throw IllegalStateException("Rozbalený model je neúplný (${targetDir.name})")
                }
            } catch (t: Throwable) {
                zipFile.delete()
                targetDir.deleteRecursively()
                lastError = t
            }
        }
        throw IllegalStateException(
            "Nepodařilo se připravit hlasový model (${lastError?.message ?: "zkontroluj připojení"})."
        )
    }

    private fun downloadFile(urlStr: String, destFile: File) {
        val conn = (URI.create(urlStr).toURL().openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 60_000
            setRequestProperty("User-Agent", "EmbyPlayer/1.0")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code při stahování modelu")
            }
            conn.inputStream.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    @Synchronized
    private fun loadOrReuseModel(dir: File): Model {
        val path = dir.absolutePath
        val existing = cachedModel
        if (existing != null && cachedModelDir == path) {
            return existing
        }
        existing?.close()
        cachedModel = null
        cachedModelDir = null
        _statusMessage.value = "Načítám hlasový model…"
        val loaded = Model(path)
        cachedModel = loaded
        cachedModelDir = path
        return loaded
    }

    private fun isValidModelDir(dir: File): Boolean {
        if (!dir.isDirectory) return false
        val hasFinalMdl = File(dir, "am/final.mdl").isFile
        val hasConf = File(dir, "conf/model.conf").isFile || File(dir, "conf/mfcc.conf").isFile
        return hasFinalMdl && hasConf
    }

    private fun unzipToDir(zipFile: File, destRoot: File) {
        val canonicalRoot = destRoot.canonicalPath + File.separator
        ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val outFile = File(destRoot, entry.name)
                if (!outFile.canonicalPath.startsWith(canonicalRoot)) {
                    throw SecurityException("Neplatná cesta v archivu: ${entry.name}")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos -> zis.copyTo(fos) }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    private suspend fun captureAndRecognize(model: Model): String? {
        val targetFormat = AudioFormat(16000f, 16, 1, true, false)
        val micPair = openMicrophoneStream(targetFormat)
        val line = micPair.first
        val sourceStream = micPair.second
        var lastPartial = ""
        var recognizedFinal = ""

        try {
            line.start()
            Recognizer(model, 16000f).use { recognizer ->
                val buffer = ByteArray(4096)
                val startTime = System.currentTimeMillis()
                var lastSpeechAt = startTime
                val maxListenMs = 7000L

                while (currentCoroutineContext().isActive) {
                    val now = System.currentTimeMillis()
                    if (now - startTime >= maxListenMs) break
                    if (recognizedFinal.isNotBlank() && now - lastSpeechAt >= 900L) break

                    val bytesRead = sourceStream.read(buffer, 0, buffer.size)
                    if (bytesRead <= 0) continue

                    if (recognizer.acceptWaveForm(buffer, bytesRead)) {
                        val txt = extractTextField(recognizer.result, "text")
                        if (txt.isNotBlank()) {
                            recognizedFinal = listOf(recognizedFinal, txt)
                                .filter { it.isNotBlank() }
                                .joinToString(" ")
                            lastSpeechAt = now
                            _statusMessage.value = "Rozpoznáno: „$recognizedFinal“"
                        }
                    } else {
                        val partial = extractTextField(recognizer.partialResult, "partial")
                        if (partial.isNotBlank() && partial != lastPartial) {
                            lastPartial = partial
                            lastSpeechAt = now
                            _statusMessage.value = "Slyším: „$partial“"
                        }
                    }
                }

                val tail = extractTextField(recognizer.finalResult, "text")
                val combined = listOf(recognizedFinal, tail)
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                    .ifBlank { lastPartial }
                return combined.trim().takeIf { it.isNotBlank() }
            }
        } finally {
            runCatching { line.stop() }
            runCatching { line.close() }
            runCatching { sourceStream.close() }
        }
    }

    private fun openMicrophoneStream(targetFormat: AudioFormat): Pair<TargetDataLine, AudioInputStream> {
        val directInfo = DataLine.Info(TargetDataLine::class.java, targetFormat)
        if (AudioSystem.isLineSupported(directInfo)) {
            val line = AudioSystem.getLine(directInfo) as TargetDataLine
            line.open(targetFormat, 16000 * 2 * 2)
            return line to AudioInputStream(line)
        }

        val fallbackRates = listOf(48000f, 44100f, 16000f)
        for (rate in fallbackRates) {
            for (channels in listOf(1, 2)) {
                val srcFmt = AudioFormat(rate, 16, channels, true, false)
                val srcInfo = DataLine.Info(TargetDataLine::class.java, srcFmt)
                if (AudioSystem.isLineSupported(srcInfo)) {
                    val line = AudioSystem.getLine(srcInfo) as TargetDataLine
                    line.open(srcFmt, (rate * channels * 2).toInt())
                    val converted = AudioSystem.getAudioInputStream(targetFormat, AudioInputStream(line))
                    return line to converted
                }
            }
        }
        error("Nebyl nalezen žádný podporovaný mikrofon.")
    }

    private fun extractTextField(jsonStr: String, field: String): String {
        return runCatching {
            Json.parseToJsonElement(jsonStr).jsonObject[field]?.jsonPrimitive?.content.orEmpty().trim()
        }.getOrDefault("")
    }
}

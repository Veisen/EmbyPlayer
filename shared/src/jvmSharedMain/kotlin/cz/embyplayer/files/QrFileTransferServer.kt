package cz.embyplayer.files

import cz.embyplayer.model.FileLocation
import cz.embyplayer.model.QrTransferInfo
import cz.embyplayer.model.SmbShareConfig
import cz.embyplayer.model.formatFileSize
import kotlinx.coroutines.runBlocking
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

internal object QrFileTransferServer {
    private val lock = Any()
    private var serverSocket: ServerSocket? = null
    private val running = AtomicBoolean(false)

    fun start(
        targetDir: FileLocation,
        smbShares: List<SmbShareConfig>,
        onFilesChanged: (uploadedFileName: String?) -> Unit
    ): Result<QrTransferInfo> = synchronized(lock) {
        stopInternal()
        runCatching {
            val ip = FileManagerJvmCore.findBestLanIpv4()
                ?: error("Nepodařilo se zjistit lokální IP adresu v síti.")
            val server = ServerSocket(0, 16)
            val token = UUID.randomUUID().toString().replace("-", "").take(6)
            serverSocket = server
            running.set(true)
            val port = server.localPort
            val targetLabel = FileManagerJvmCore.formatLocationLabel(targetDir, smbShares)
            thread(isDaemon = true, name = "QrFileTransferServer") {
                while (running.get() && !server.isClosed) {
                    val socket = runCatching { server.accept() }.getOrNull() ?: break
                    thread(isDaemon = true, name = "QrTransferClient") {
                        handleClient(socket, token, targetDir, smbShares, targetLabel, onFilesChanged)
                    }
                }
            }
            QrTransferInfo(
                url = "http://$ip:$port/$token/",
                targetLabel = targetLabel,
                port = port
            )
        }
    }

    fun stop() = synchronized(lock) {
        stopInternal()
    }

    private fun stopInternal() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private fun handleClient(
        socket: Socket,
        token: String,
        targetDir: FileLocation,
        smbShares: List<SmbShareConfig>,
        targetLabel: String,
        onFilesChanged: (String?) -> Unit
    ) {
        socket.use { s ->
            runCatching {
                s.soTimeout = 120_000
                val rawIn = BufferedInputStream(s.getInputStream(), 64 * 1024)
                val out = s.getOutputStream()

                val requestLine = readAsciiLine(rawIn) ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) return
                val method = parts[0].uppercase()
                val fullTarget = parts[1]
                val pathOnly = fullTarget.substringBefore('?')
                val query = fullTarget.substringAfter('?', "")

                val headers = mutableMapOf<String, String>()
                while (true) {
                    val line = readAsciiLine(rawIn) ?: break
                    if (line.isEmpty()) break
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
                    }
                }

                val prefix = "/$token"
                if (!pathOnly.startsWith(prefix)) {
                    sendSimpleResponse(out, 403, "text/plain; charset=utf-8", "Neplatný nebo vypršený odkaz.")
                    return
                }
                val subPath = pathOnly.removePrefix(prefix).ifEmpty { "/" }

                when {
                    method == "GET" && (subPath == "/" || subPath.isEmpty()) -> {
                        val html = buildWebUi(token, targetDir, smbShares, targetLabel)
                        sendSimpleResponse(out, 200, "text/html; charset=utf-8", html)
                    }
                    method == "GET" && subPath == "/download" -> {
                        val params = parseQueryParams(query)
                        val name = FileManagerJvmCore.sanitizeEntryName(params["name"].orEmpty())
                        if (name.isEmpty()) {
                            sendSimpleResponse(out, 400, "text/plain; charset=utf-8", "Neplatný soubor.")
                            return
                        }
                        serveDownload(out, targetDir, smbShares, name)
                    }
                    method == "POST" && subPath == "/upload" -> {
                        val contentType = headers["content-type"].orEmpty()
                        val contentLength = headers["content-length"]?.toLongOrNull() ?: -1L
                        val boundary = contentType.substringAfter("boundary=", "").trim().trim('"')
                        if (boundary.isEmpty()) {
                            sendSimpleResponse(out, 400, "application/json", """{"ok":false,"error":"Missing boundary"}""")
                            return
                        }
                        val uploaded = parseAndSaveMultipart(
                            input = rawIn,
                            contentLength = contentLength,
                            boundary = boundary,
                            targetDir = targetDir,
                            smbShares = smbShares,
                            onUploaded = onFilesChanged
                        )
                        val jsonNames = uploaded.joinToString(",") { "\"${escapeJson(it)}\"" }
                        sendSimpleResponse(out, 200, "application/json; charset=utf-8", """{"ok":true,"files":[$jsonNames]}""")
                    }
                    method == "POST" && subPath == "/mkdir" -> {
                        val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
                        val bodyBytes = readExact(rawIn, contentLength.coerceIn(0, 8192))
                        val params = parseQueryParams(bodyBytes.toString(Charsets.UTF_8))
                        val folderName = FileManagerJvmCore.sanitizeEntryName(params["name"].orEmpty())
                        if (folderName.isEmpty()) {
                            sendSimpleResponse(out, 400, "application/json", """{"ok":false,"error":"Neplatný název"}""")
                            return
                        }
                        val result = runBlocking {
                            FileManagerJvmCore.createDirectory(targetDir, folderName, smbShares)
                        }
                        if (result.isSuccess) {
                            onFilesChanged(null)
                            sendSimpleResponse(out, 200, "application/json", """{"ok":true}""")
                        } else {
                            val msg = escapeJson(result.exceptionOrNull()?.message ?: "Chyba")
                            sendSimpleResponse(out, 400, "application/json", """{"ok":false,"error":"$msg"}""")
                        }
                    }
                    else -> {
                        sendSimpleResponse(out, 404, "text/plain; charset=utf-8", "Not found")
                    }
                }
            }
        }
    }

    private fun serveDownload(
        out: OutputStream,
        targetDir: FileLocation,
        smbShares: List<SmbShareConfig>,
        fileName: String
    ) {
        val mime = FileManagerJvmCore.guessMimeType(fileName)
        val encoded = URLEncoder.encode(fileName, "UTF-8").replace("+", "%20")
        when (targetDir) {
            is FileLocation.Local -> {
                val f = java.io.File(targetDir.path, fileName)
                if (!f.exists() || !f.isFile) {
                    sendSimpleResponse(out, 404, "text/plain; charset=utf-8", "Soubor nenalezen.")
                    return
                }
                val hdr = buildString {
                    append("HTTP/1.1 200 OK\r\n")
                    append("Content-Type: $mime\r\n")
                    append("Content-Length: ${f.length()}\r\n")
                    append("Content-Disposition: attachment; filename*=UTF-8''$encoded\r\n")
                    append("Connection: close\r\n\r\n")
                }
                out.write(hdr.toByteArray(Charsets.ISO_8859_1))
                f.inputStream().use { inp -> inp.copyTo(out, 64 * 1024) }
                out.flush()
            }
            is FileLocation.Smb -> {
                val cfg = smbShares.firstOrNull { it.id == targetDir.shareId } ?: run {
                    sendSimpleResponse(out, 404, "text/plain; charset=utf-8", "SMB nenalezeno.")
                    return
                }
                val rel = FileManagerJvmCore.normalizeRelativeSmbPath("${targetDir.path}/$fileName")
                FileManagerJvmCore.openSmbInputStream(cfg, rel) { totalSize, readRange ->
                    val hdr = buildString {
                        append("HTTP/1.1 200 OK\r\n")
                        append("Content-Type: $mime\r\n")
                        append("Content-Length: $totalSize\r\n")
                        append("Content-Disposition: attachment; filename*=UTF-8''$encoded\r\n")
                        append("Connection: close\r\n\r\n")
                    }
                    out.write(hdr.toByteArray(Charsets.ISO_8859_1))
                    readRange(0L, out, totalSize)
                }
            }
        }
    }

    /**
     * Streaming multipart/form-data parser that writes uploaded files straight to disk/SMB
     * without buffering the whole upload in RAM (safe for multi-GB video files on TV).
     */
    private fun parseAndSaveMultipart(
        input: BufferedInputStream,
        contentLength: Long,
        boundary: String,
        targetDir: FileLocation,
        smbShares: List<SmbShareConfig>,
        onUploaded: (String?) -> Unit
    ): List<String> {
        val uploadedNames = mutableListOf<String>()
        val delimiter = "--$boundary".toByteArray(Charsets.ISO_8859_1)
        val delimWithCrlf = "\r\n--$boundary".toByteArray(Charsets.ISO_8859_1)
        val boundedIn = if (contentLength >= 0L) LimitedInputStream(input, contentLength) else input

        // Skip preamble up to first boundary
        val preambleLine = readLineBytes(boundedIn) ?: return uploadedNames
        if (!preambleLine.startsWithBytes(delimiter)) return uploadedNames

        while (true) {
            if (preambleLine.size >= delimiter.size + 2 &&
                preambleLine[delimiter.size] == '-'.code.toByte() &&
                preambleLine[delimiter.size + 1] == '-'.code.toByte()
            ) break

            // Read part headers
            var fileName: String? = null
            while (true) {
                val hBytes = readLineBytes(boundedIn) ?: return uploadedNames
                val hStr = hBytes.toString(Charsets.UTF_8).trimEnd('\r', '\n')
                if (hStr.isEmpty()) break
                if (hStr.startsWith("Content-Disposition:", ignoreCase = true)) {
                    val match = Regex("""filename="([^"]+)"""").find(hStr)
                        ?: Regex("""filename\*=UTF-8''([^\s;]+)""").find(hStr)
                    if (match != null) {
                        val raw = match.groupValues[1]
                        fileName = runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
                    }
                }
            }

            val partStream = BoundaryDelimitedInputStream(boundedIn, delimWithCrlf)
            if (!fileName.isNullOrBlank()) {
                val savedName = FileManagerJvmCore.writeUploadedStreamToLocation(
                    targetDir = targetDir,
                    smbShares = smbShares,
                    fileName = fileName,
                    inputStream = partStream
                )
                uploadedNames.add(savedName)
                onUploaded(savedName)
            } else {
                partStream.drain()
            }

            // After boundary delimiter, read trailing CRLF or "--"
            val tail = readLineBytes(boundedIn) ?: break
            if (tail.startsWithBytes("--".toByteArray(Charsets.ISO_8859_1))) break
        }
        return uploadedNames
    }

    private fun readAsciiLine(input: InputStream): String? {
        val baos = ByteArrayOutputStream()
        var b = input.read()
        if (b == -1) return null
        while (b != -1 && b != '\n'.code) {
            if (b != '\r'.code) baos.write(b)
            b = input.read()
        }
        return baos.toString("ISO-8859-1")
    }

    private fun readLineBytes(input: InputStream): ByteArray? {
        val baos = ByteArrayOutputStream()
        var b = input.read()
        if (b == -1) return null
        while (b != -1) {
            baos.write(b)
            if (b == '\n'.code) break
            b = input.read()
        }
        return baos.toByteArray()
    }

    private fun readExact(input: InputStream, count: Int): ByteArray {
        val buf = ByteArray(count)
        var off = 0
        while (off < count) {
            val n = input.read(buf, off, count - off)
            if (n <= 0) break
            off += n
        }
        return if (off == count) buf else buf.copyOf(off)
    }

    private fun ByteArray.startsWithBytes(prefix: ByteArray): Boolean {
        if (size < prefix.size) return false
        for (i in prefix.indices) if (this[i] != prefix[i]) return false
        return true
    }

    private fun parseQueryParams(query: String): Map<String, String> =
        query.split('&').mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null
            else {
                val k = runCatching { URLDecoder.decode(pair.substring(0, idx), "UTF-8") }.getOrDefault("")
                val v = runCatching { URLDecoder.decode(pair.substring(idx + 1), "UTF-8") }.getOrDefault("")
                k to v
            }
        }.toMap()

    private fun sendSimpleResponse(out: OutputStream, status: Int, contentType: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val reason = when (status) {
            200 -> "OK"
            400 -> "Bad Request"
            403 -> "Forbidden"
            404 -> "Not Found"
            else -> "Error"
        }
        val hdr = buildString {
            append("HTTP/1.1 $status $reason\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(hdr.toByteArray(Charsets.ISO_8859_1))
        out.write(bytes)
        out.flush()
    }

    private fun escapeHtml(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun escapeJson(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "")

    private fun buildWebUi(
        token: String,
        targetDir: FileLocation,
        smbShares: List<SmbShareConfig>,
        targetLabel: String
    ): String {
        val entries = runBlocking {
            FileManagerJvmCore.listDirectory(targetDir, smbShares, showHidden = false)
        }.getOrDefault(emptyList())
            .sortedWith(compareByDescending<cz.embyplayer.model.FileEntry> { it.isDirectory }.thenBy { it.name.lowercase() })

        val fileRows = entries.joinToString("\n") { e ->
            if (e.isDirectory) {
                """<div class="row"><span class="ico">📁</span><span class="name">${escapeHtml(e.name)}</span><span class="meta">Složka</span></div>"""
            } else {
                val enc = URLEncoder.encode(e.name, "UTF-8").replace("+", "%20")
                """<a class="row" href="/$token/download?name=$enc"><span class="ico">📄</span><span class="name">${escapeHtml(e.name)}</span><span class="meta">${formatFileSize(e.sizeBytes)}</span></a>"""
            }
        }.ifBlank { """<div class="empty">Složka je prázdná</div>""" }

        return """<!doctype html>
<html lang="cs">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>EmbyPlayer — Přenos souborů</title>
<style>
  *{box-sizing:border-box}
  body{margin:0;font-family:-apple-system,Segoe UI,Roboto,sans-serif;background:#071320;color:#eaf4ff;padding:16px}
  .card{max-width:680px;margin:0 auto;background:#0d2236;border:1px solid #264f73;border-radius:14px;padding:18px;box-shadow:0 10px 30px rgba(0,0,0,.45)}
  h1{margin:0 0 6px;font-size:20px;color:#5fd0ff}
  .path{font-size:12px;color:#9cc2e0;word-break:break-all;margin-bottom:16px}
  .drop{border:2px dashed #2e8bc0;border-radius:12px;padding:22px;text-align:center;background:#091a2a;margin-bottom:12px}
  input[type=file]{width:100%;margin:8px 0 12px;color:#cfe7fb}
  button{background:#12a0e3;color:#fff;border:none;border-radius:9px;padding:11px 16px;font-weight:600;font-size:15px;cursor:pointer}
  button:disabled{opacity:.5}
  .bar{height:8px;background:#163149;border-radius:6px;overflow:hidden;margin-top:12px;display:none}
  .fill{height:100%;width:0;background:linear-gradient(90deg,#12a0e3,#6de4ff);transition:width .15s}
  .status{font-size:13px;color:#9fe8ff;margin-top:8px;min-height:18px}
  .mkdir{display:flex;gap:8px;margin:14px 0}
  .mkdir input{flex:1;padding:9px 12px;border-radius:8px;border:1px solid #2e5a80;background:#071522;color:#fff;font-size:14px}
  .list{margin-top:14px;border-top:1px solid #1e4160;padding-top:10px}
  .row{display:flex;align-items:center;gap:10px;padding:9px 8px;border-radius:8px;color:#eaf4ff;text-decoration:none}
  .row:hover{background:#12304c}
  .ico{font-size:16px}
  .name{flex:1;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;font-size:14px}
  .meta{font-size:12px;color:#8cb2d1}
  .empty{text-align:center;color:#7ca1bf;padding:16px;font-size:13px}
</style>
</head>
<body>
<div class="card">
  <h1>EmbyPlayer — Přenos souborů</h1>
  <div class="path">Cílová složka: ${escapeHtml(targetLabel)}</div>
  <div class="drop">
    <div><strong>Vyber soubory k odeslání do TV</strong></div>
    <input id="files" type="file" multiple>
    <button id="sendBtn" onclick="upload()">Nahrát do TV</button>
    <div class="bar" id="bar"><div class="fill" id="fill"></div></div>
    <div class="status" id="status"></div>
  </div>
  <div class="mkdir">
    <input id="folderName" type="text" placeholder="Název nové složky…">
    <button onclick="mkdir()">+ Složka</button>
  </div>
  <div class="list">
    <div style="font-size:13px;color:#9cc2e0;margin-bottom:6px">Obsah složky (klepnutím stáhneš):</div>
    $fileRows
  </div>
</div>
<script>
function upload(){
  const input=document.getElementById('files');
  const status=document.getElementById('status');
  const bar=document.getElementById('bar');
  const fill=document.getElementById('fill');
  const btn=document.getElementById('sendBtn');
  if(!input.files.length){status.textContent='Vyber nejdřív soubor.';return;}
  const fd=new FormData();
  for(const f of input.files) fd.append('file',f,f.name);
  const xhr=new XMLHttpRequest();
  btn.disabled=true; bar.style.display='block'; fill.style.width='0%';
  status.textContent='Odesílám…';
  xhr.upload.onprogress=(e)=>{
    if(e.lengthComputable){
      const p=Math.round((e.loaded/e.total)*100);
      fill.style.width=p+'%';
      status.textContent='Nahráno '+p+'% ('+(e.loaded/1048576).toFixed(1)+' / '+(e.total/1048576).toFixed(1)+' MB)';
    }
  };
  xhr.onload=()=>{
    btn.disabled=false;
    if(xhr.status===200){status.textContent='Hotovo! Obnovuji seznam…';setTimeout(()=>location.reload(),600);}
    else{status.textContent='Chyba při nahrávání: '+xhr.status;}
  };
  xhr.onerror=()=>{btn.disabled=false;status.textContent='Spojení selhalo.';};
  xhr.open('POST','/$token/upload');
  xhr.send(fd);
}
function mkdir(){
  const name=document.getElementById('folderName').value.trim();
  if(!name) return;
  fetch('/$token/mkdir',{method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded'},body:'name='+encodeURIComponent(name)})
    .then(r=>r.json()).then(j=>{if(j.ok)location.reload();else alert(j.error||'Chyba');});
}
</script>
</body>
</html>"""
    }

    private class LimitedInputStream(
        private val delegate: InputStream,
        private var remaining: Long
    ) : InputStream() {
        override fun read(): Int {
            if (remaining <= 0L) return -1
            val b = delegate.read()
            if (b >= 0) remaining--
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (remaining <= 0L) return -1
            val toRead = minOf(len.toLong(), remaining).toInt()
            val n = delegate.read(b, off, toRead)
            if (n > 0) remaining -= n
            return n
        }
    }

    /**
     * Reads bytes from [delegate] until [boundary] (`\r\n--<bound>`) is encountered,
     * consuming the boundary itself and leaving [delegate] right after it.
     */
    private class BoundaryDelimitedInputStream(
        private val delegate: InputStream,
        private val boundary: ByteArray
    ) : InputStream() {
        private val ring = ByteArray(boundary.size)
        private var ringLen = 0
        private var finished = false

        private fun fillRing() {
            while (!finished && ringLen < ring.size) {
                val n = delegate.read(ring, ringLen, ring.size - ringLen)
                if (n <= 0) break
                ringLen += n
            }
        }

        override fun read(): Int {
            if (finished) return -1
            fillRing()
            if (ringLen == 0) {
                finished = true
                return -1
            }
            if (ringLen == boundary.size && ring.contentEquals(boundary)) {
                finished = true
                return -1
            }
            val out = ring[0].toInt() and 0xFF
            System.arraycopy(ring, 1, ring, 0, ringLen - 1)
            ringLen--
            return out
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (finished) return -1
            var written = 0
            while (written < len && !finished) {
                val next = read()
                if (next == -1) break
                b[off + written] = next.toByte()
                written++
            }
            return if (written == 0 && finished) -1 else written
        }

        fun drain() {
            val buf = ByteArray(8192)
            while (read(buf) != -1) {
                // discard
            }
        }
    }
}

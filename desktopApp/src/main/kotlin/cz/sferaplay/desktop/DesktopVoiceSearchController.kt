package cz.sferaplay.desktop

import cz.sferaplay.i18n.AppLanguage
import cz.sferaplay.i18n.AppStringsRegistry
import cz.sferaplay.voice.VoiceSearchController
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
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.io.Closeable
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
    private var cachedModel: VoskModelHandle? = null

    private val isMacOs: Boolean =
        System.getProperty("os.name").orEmpty().contains("mac", ignoreCase = true)

    private val macVoskLib: VoskMacLibrary? by lazy {
        if (isMacOs) Native.load("vosk", VoskMacLibrary::class.java) else null
    }

    private data class ModelSpec(val dirName: String, val url: String, val lang: AppLanguage)

    private val czechModel = ModelSpec(
        dirName = "vosk-model-small-cs-0.4-rhasspy",
        url = "https://alphacephei.com/vosk/models/vosk-model-small-cs-0.4-rhasspy.zip",
        lang = AppLanguage.CS
    )
    private val englishModel = ModelSpec(
        dirName = "vosk-model-small-en-us-0.15",
        url = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip",
        lang = AppLanguage.EN
    )
    private val germanModel = ModelSpec(
        dirName = "vosk-model-small-de-0.15",
        url = "https://alphacephei.com/vosk/models/vosk-model-small-de-0.15.zip",
        lang = AppLanguage.DE
    )
    private val polishModel = ModelSpec(
        dirName = "vosk-model-small-pl-0.22",
        url = "https://alphacephei.com/vosk/models/vosk-model-small-pl-0.22.zip",
        lang = AppLanguage.PL
    )
    private val spanishModel = ModelSpec(
        dirName = "vosk-model-small-es-0.42",
        url = "https://alphacephei.com/vosk/models/vosk-model-small-es-0.42.zip",
        lang = AppLanguage.ES
    )
    private val frenchModel = ModelSpec(
        dirName = "vosk-model-small-fr-0.22",
        url = "https://alphacephei.com/vosk/models/vosk-model-small-fr-0.22.zip",
        lang = AppLanguage.FR
    )
    private val ukrainianModel = ModelSpec(
        dirName = "vosk-model-small-uk-v3-small",
        url = "https://alphacephei.com/vosk/models/vosk-model-small-uk-v3-small.zip",
        lang = AppLanguage.UK
    )
    private val russianModel = ModelSpec(
        dirName = "vosk-model-small-ru-0.22",
        url = "https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip",
        lang = AppLanguage.RU
    )

    private fun orderedModelSpecs(): List<ModelSpec> = when (AppStringsRegistry.resolvedLanguage) {
        AppLanguage.CS, AppLanguage.SK -> listOf(czechModel, englishModel)
        AppLanguage.DE -> listOf(germanModel, englishModel)
        AppLanguage.PL -> listOf(polishModel, englishModel)
        AppLanguage.ES -> listOf(spanishModel, englishModel)
        AppLanguage.FR -> listOf(frenchModel, englishModel)
        AppLanguage.UK -> listOf(ukrainianModel, englishModel)
        AppLanguage.RU -> listOf(russianModel, englishModel)
        AppLanguage.EN, AppLanguage.SYSTEM -> listOf(englishModel, czechModel)
    }

    private fun ModelSpec.displayLabel(): String {
        val v = AppStringsRegistry.current.voice
        return when (lang) {
            AppLanguage.CS -> v.langCzech
            AppLanguage.EN, AppLanguage.SYSTEM -> v.langEnglish
            AppLanguage.SK -> "Slovenčina"
            AppLanguage.DE -> "Deutsch"
            AppLanguage.PL -> "Polski"
            AppLanguage.ES -> "Español"
            AppLanguage.FR -> "Français"
            AppLanguage.UK -> "Українська"
            AppLanguage.RU -> "Русский"
        }
    }

    override fun startVoiceSearch(onResult: (String) -> Unit, onError: (String) -> Unit) {
        if (activeJob?.isActive == true) {
            cancelVoiceSearch()
            return
        }

        val v = AppStringsRegistry.current.voice
        activeJob = scope.launch {
            try {
                setVoskWarningsLogLevel()
                val model = ensureModel()
                if (!isActive) return@launch

                _statusMessage.value = v.listeningMic
                val spokenText = captureAndRecognize(model)
                _statusMessage.value = null

                withContext(Dispatchers.Main) {
                    if (!spokenText.isNullOrBlank()) {
                        onResult(spokenText)
                    } else {
                        onError(v.noSpeechCaptured)
                    }
                }
            } catch (t: Throwable) {
                _statusMessage.value = null
                withContext(Dispatchers.Main) {
                    onError(v.micError(t.message ?: AppStringsRegistry.current.common.unknownError))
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
        val legacyHomeDir = File(System.getProperty("user.home"), ".sferaplay/models")

        if (!isWindows) {
            if (isWritableDir(legacyHomeDir)) return legacyHomeDir
            val tmpDir = File(System.getProperty("java.io.tmpdir"), "sferaplay/models")
            tmpDir.mkdirs()
            return tmpDir
        }

        val candidates = buildList {
            if (isAsciiPath(legacyHomeDir)) add(legacyHomeDir)
            System.getenv("PUBLIC")?.takeIf { it.isNotBlank() }?.let {
                add(File(it, "SferaPlay\\models"))
            }
            add(File("C:\\Users\\Public\\SferaPlay\\models"))
            System.getenv("ProgramData")?.takeIf { it.isNotBlank() }?.let {
                add(File(it, "SferaPlay\\models"))
            }
            add(File(System.getProperty("java.io.tmpdir"), "SferaPlay\\models"))
            add(File("C:\\SferaPlay\\models"))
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

    private fun ensureModel(): VoskModelHandle {
        val baseDir = resolveModelBaseDir()
        val legacyHomeDir = File(System.getProperty("user.home"), ".sferaplay/models")
        val modelSpecs = orderedModelSpecs()
        val v = AppStringsRegistry.current.voice

        // 1. Use already cached model in ASCII-safe baseDir (prefer active UI language)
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
                    _statusMessage.value = v.preparingModel(spec.displayLabel())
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

        // 3. Download primary (matches UI language) or fallback small Vosk model (~44 MB)
        var lastError: Throwable? = null
        for (spec in modelSpecs) {
            val targetDir = File(baseDir, spec.dirName)
            val zipFile = File(baseDir, "${spec.dirName}.zip.tmp")
            try {
                _statusMessage.value = v.downloadingModel(spec.displayLabel())
                downloadFile(spec.url, zipFile)
                _statusMessage.value = v.extractingModel
                targetDir.deleteRecursively()
                unzipToDir(zipFile, baseDir)
                zipFile.delete()
                if (isValidModelDir(targetDir)) {
                    return loadOrReuseModel(targetDir)
                } else {
                    throw IllegalStateException(v.modelIncomplete(targetDir.name))
                }
            } catch (t: Throwable) {
                zipFile.delete()
                targetDir.deleteRecursively()
                lastError = t
            }
        }
        throw IllegalStateException(
            v.modelFailed(lastError?.message ?: AppStringsRegistry.current.common.unknownError)
        )
    }

    private fun downloadFile(urlStr: String, destFile: File) {
        val conn = (URI.create(urlStr).toURL().openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 60_000
            setRequestProperty("User-Agent", "SferaPlay/1.0")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException(AppStringsRegistry.current.platform.voskDownloadHttpErr(code))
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
    private fun loadOrReuseModel(dir: File): VoskModelHandle {
        val path = dir.absolutePath
        val existing = cachedModel
        if (existing != null && cachedModelDir == path) {
            return existing
        }
        existing?.close()
        cachedModel = null
        cachedModelDir = null
        _statusMessage.value = AppStringsRegistry.current.voice.loadingModel
        val loaded = openModel(path)
        cachedModel = loaded
        cachedModelDir = path
        return loaded
    }

    private fun setVoskWarningsLogLevel() {
        val level = LogLevel.WARNINGS
        val mac = macVoskLib
        if (mac != null) {
            mac.vosk_set_log_level(level.value)
        } else {
            LibVosk.setLogLevel(level)
        }
    }

    private fun openModel(path: String): VoskModelHandle {
        val mac = macVoskLib
        return if (mac != null) {
            val ptr = mac.vosk_model_new(path)
                ?: throw IllegalStateException("Failed to load Vosk model from $path")
            VoskModelHandle.Mac(mac, ptr)
        } else {
            VoskModelHandle.Standard(Model(path))
        }
    }

    private fun openRecognizer(model: VoskModelHandle): VoskRecognizerHandle {
        val sampleRate = 16000f
        return when (model) {
            is VoskModelHandle.Mac -> {
                val ptr = model.lib.vosk_recognizer_new(model.pointer, sampleRate)
                    ?: throw IllegalStateException("Failed to create Vosk recognizer")
                VoskRecognizerHandle.Mac(model.lib, ptr)
            }
            is VoskModelHandle.Standard -> {
                VoskRecognizerHandle.Standard(Recognizer(model.model, sampleRate))
            }
        }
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
                    throw SecurityException(AppStringsRegistry.current.platform.voskInvalidZipPath(entry.name))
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

    private suspend fun captureAndRecognize(model: VoskModelHandle): String? {
        val targetFormat = AudioFormat(16000f, 16, 1, true, false)
        val micPair = openMicrophoneStream(targetFormat)
        val line = micPair.first
        val sourceStream = micPair.second
        var lastPartial = ""
        var recognizedFinal = ""

        try {
            line.start()
            openRecognizer(model).use { recognizer ->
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
                            _statusMessage.value = AppStringsRegistry.current.voice.recognizedPrefix(recognizedFinal)
                        }
                    } else {
                        val partial = extractTextField(recognizer.partialResult, "partial")
                        if (partial.isNotBlank() && partial != lastPartial) {
                            lastPartial = partial
                            lastSpeechAt = now
                            _statusMessage.value = AppStringsRegistry.current.voice.hearingPrefix(partial)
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
        val candidateFormats = buildList {
            add(targetFormat)
            for (rate in listOf(48000f, 44100f, 16000f)) {
                for (channels in listOf(1, 2)) {
                    val fmt = AudioFormat(rate, 16, channels, true, false)
                    if (fmt != targetFormat) add(fmt)
                }
            }
        }

        // 1. Try default system mixer first
        for (srcFmt in candidateFormats) {
            val srcInfo = DataLine.Info(TargetDataLine::class.java, srcFmt)
            if (AudioSystem.isLineSupported(srcInfo)) {
                runCatching {
                    val line = AudioSystem.getLine(srcInfo) as TargetDataLine
                    val bufSize = (srcFmt.sampleRate * srcFmt.channels * 2).toInt().coerceAtLeast(16000 * 4)
                    line.open(srcFmt, bufSize)
                    val stream = if (srcFmt == targetFormat) {
                        AudioInputStream(line)
                    } else {
                        AudioSystem.getAudioInputStream(targetFormat, AudioInputStream(line))
                    }
                    return line to stream
                }
            }
        }

        // 2. Fallback: probe every available audio input mixer (important on macOS / multi-device setups)
        for (mixerInfo in AudioSystem.getMixerInfo()) {
            val mixer = runCatching { AudioSystem.getMixer(mixerInfo) }.getOrNull() ?: continue
            for (srcFmt in candidateFormats) {
                val srcInfo = DataLine.Info(TargetDataLine::class.java, srcFmt)
                if (!mixer.isLineSupported(srcInfo)) continue
                runCatching {
                    val line = mixer.getLine(srcInfo) as TargetDataLine
                    val bufSize = (srcFmt.sampleRate * srcFmt.channels * 2).toInt().coerceAtLeast(16000 * 4)
                    line.open(srcFmt, bufSize)
                    val stream = if (srcFmt == targetFormat) {
                        AudioInputStream(line)
                    } else {
                        AudioSystem.getAudioInputStream(targetFormat, AudioInputStream(line))
                    }
                    return line to stream
                }
            }
        }

        val isMac = System.getProperty("os.name").orEmpty().contains("mac", ignoreCase = true)
        if (isMac) {
            error(
                "${AppStringsRegistry.current.voice.noMicrophone} " +
                    "(macOS: System Settings → Privacy & Security → Microphone)"
            )
        }
        error(AppStringsRegistry.current.voice.noMicrophone)
    }

    private fun extractTextField(jsonStr: String, field: String): String {
        return runCatching {
            Json.parseToJsonElement(jsonStr).jsonObject[field]?.jsonPrimitive?.content.orEmpty().trim()
        }.getOrDefault("")
    }
}

/**
 * Minimal JNA binding for macOS `darwin/libvosk.dylib` bundled in `com.alphacephei:vosk:0.3.45`.
 * That binary omits `vosk_recognizer_set_grm`, which causes `org.vosk.LibVosk` to fail with
 * `UnsatisfiedLinkError` during `dlsym` lookup even though all core functions are present.
 */
@Suppress("FunctionName")
internal interface VoskMacLibrary : Library {
    fun vosk_set_log_level(level: Int)
    fun vosk_model_new(modelPath: String): Pointer?
    fun vosk_model_free(model: Pointer)
    fun vosk_recognizer_new(model: Pointer, sampleRate: Float): Pointer?
    fun vosk_recognizer_free(recognizer: Pointer)
    fun vosk_recognizer_accept_waveform(recognizer: Pointer, data: ByteArray, length: Int): Int
    fun vosk_recognizer_result(recognizer: Pointer): String?
    fun vosk_recognizer_partial_result(recognizer: Pointer): String?
    fun vosk_recognizer_final_result(recognizer: Pointer): String?
}

private sealed class VoskModelHandle : Closeable {
    class Standard(val model: Model) : VoskModelHandle() {
        override fun close() = model.close()
    }

    class Mac(val lib: VoskMacLibrary, val pointer: Pointer) : VoskModelHandle() {
        override fun close() = lib.vosk_model_free(pointer)
    }
}

private sealed class VoskRecognizerHandle : Closeable {
    abstract fun acceptWaveForm(data: ByteArray, length: Int): Boolean
    abstract val result: String
    abstract val partialResult: String
    abstract val finalResult: String

    class Standard(private val recognizer: Recognizer) : VoskRecognizerHandle() {
        override fun acceptWaveForm(data: ByteArray, length: Int): Boolean =
            recognizer.acceptWaveForm(data, length)

        override val result: String
            get() = recognizer.result

        override val partialResult: String
            get() = recognizer.partialResult

        override val finalResult: String
            get() = recognizer.finalResult

        override fun close() = recognizer.close()
    }

    class Mac(private val lib: VoskMacLibrary, private val pointer: Pointer) : VoskRecognizerHandle() {
        override fun acceptWaveForm(data: ByteArray, length: Int): Boolean =
            lib.vosk_recognizer_accept_waveform(pointer, data, length) > 0

        override val result: String
            get() = lib.vosk_recognizer_result(pointer).orEmpty()

        override val partialResult: String
            get() = lib.vosk_recognizer_partial_result(pointer).orEmpty()

        override val finalResult: String
            get() = lib.vosk_recognizer_final_result(pointer).orEmpty()

        override fun close() = lib.vosk_recognizer_free(pointer)
    }
}

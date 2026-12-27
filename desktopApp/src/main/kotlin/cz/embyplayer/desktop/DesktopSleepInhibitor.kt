package cz.embyplayer.desktop

import java.io.File

/**
 * Prevents display and system idle sleep while media is actively playing on macOS
 * using the built-in `/usr/bin/caffeinate` utility bound to the current JVM PID.
 */
class DesktopSleepInhibitor {
    private val isMac: Boolean = System.getProperty("os.name").orEmpty().contains("mac", ignoreCase = true)
    private val caffeinateBin: File = File("/usr/bin/caffeinate")
    private var activeProcess: Process? = null

    @Synchronized
    fun setActive(preventSleep: Boolean) {
        if (!isMac || !caffeinateBin.isFile) return
        if (preventSleep) {
            if (activeProcess?.isAlive == true) return
            runCatching {
                val pid = ProcessHandle.current().pid().toString()
                activeProcess = ProcessBuilder(caffeinateBin.absolutePath, "-d", "-i", "-w", pid)
                    .redirectErrorStream(true)
                    .start()
            }.onFailure { err ->
                System.err.println("Failed to start caffeinate: ${err.message}")
            }
        } else {
            release()
        }
    }

    @Synchronized
    fun release() {
        val proc = activeProcess ?: return
        activeProcess = null
        runCatching {
            if (proc.isAlive) {
                proc.destroy()
            }
        }
    }
}

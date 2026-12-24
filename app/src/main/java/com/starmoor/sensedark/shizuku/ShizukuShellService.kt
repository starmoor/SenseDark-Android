package com.starmoor.sensedark.shizuku

import com.starmoor.sensedark.ISenseDarkShellService
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.system.exitProcess

class ShizukuShellService : ISenseDarkShellService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun execCommand(command: Array<out String>?): Int {
        if (command.isNullOrEmpty()) return -1
        return try {
            val process = ProcessBuilder(*command)
                .redirectErrorStream(true)
                .start()
            val drainer = thread(isDaemon = true, name = "sd-shizuku-drain") {
                runCatching {
                    process.inputStream.bufferedReader().use { it.readText() }
                }
            }
            val finished = process.waitFor(COMMAND_TIMEOUT_SEC, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                drainer.join(200)
                return -2
            }
            drainer.join(500)
            process.exitValue()
        } catch (_: Throwable) {
            -1
        }
    }

    companion object {
        private const val COMMAND_TIMEOUT_SEC = 10L
    }
}

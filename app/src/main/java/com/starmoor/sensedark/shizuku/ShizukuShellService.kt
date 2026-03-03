package com.starmoor.sensedark.shizuku

import com.starmoor.sensedark.ISenseDarkShellService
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
            process.inputStream.bufferedReader().use { it.readText() }
            process.waitFor()
        } catch (_: Throwable) {
            -1
        }
    }
}

package com.antigravity.terminal.pty

object NativePty {
    init {
        System.loadLibrary("agpty")
    }

    external fun createSubprocess(
        cmd: String,
        cwd: String,
        args: Array<String>,
        envVars: Array<String>,
        rows: Int,
        cols: Int,
        pidOut: IntArray
    ): Int

    external fun setPtyWindowSize(fd: Int, rows: Int, cols: Int): Int

    external fun readFd(fd: Int, buffer: ByteArray): Int

    external fun writeFd(fd: Int, data: ByteArray, len: Int): Int

    external fun waitFor(pid: Int): Int

    external fun killProcessGroup(pid: Int, signalNum: Int)

    external fun closeFd(fd: Int)
}

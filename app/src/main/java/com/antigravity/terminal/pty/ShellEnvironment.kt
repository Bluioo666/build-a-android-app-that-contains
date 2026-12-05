package com.antigravity.terminal.pty

import android.content.Context
import android.os.Build
import android.os.Environment
import android.system.Os
import java.io.File

/**
 * Configures the POSIX shell environment, directory hierarchy, storage symlinks,
 * and Antigravity CLI defaults inside the app's private writable data directory.
 */
class ShellEnvironment(private val context: Context) {

    val rootDir: File = context.filesDir
    val homeDir: File = File(rootDir, "home")
    val localBinDir: File = File(homeDir, ".local/bin")
    val tmpDir: File = File(context.cacheDir, "tmp")
    val workspaceDir: File = File(homeDir, "workspace")
    val storageLinksDir: File = File(homeDir, "storage")
    val agyConfigDir: File = File(homeDir, ".gemini/antigravity-cli")
    val agyBinary: File = File(localBinDir, "agy")
    val mkshrcFile: File = File(homeDir, ".mkshrc")

    fun ensureInitialized(hasAllFilesAccess: Boolean) {
        homeDir.mkdirs()
        localBinDir.mkdirs()
        tmpDir.mkdirs()
        workspaceDir.mkdirs()
        agyConfigDir.mkdirs()

        ensureBrowserOpenHelpers()
        ensureShellRc()
        ensureAgyDefaultConfig()
        if (hasAllFilesAccess) {
            ensureStorageSymlinks()
        }
    }

    fun isAgyInstalled(): Boolean {
        return agyBinary.exists() && agyBinary.canExecute() && agyBinary.length() > 1_000_000L
    }

    fun isArm64Device(): Boolean {
        return Build.SUPPORTED_ABIS.any { it.equals("arm64-v8a", ignoreCase = true) }
    }

    fun buildEnvArray(): Array<String> {
        val pathEntries = listOf(
            localBinDir.absolutePath,
            "/system/bin",
            "/system/xbin",
            "/vendor/bin"
        )
        val envMap = linkedMapOf(
            "HOME" to homeDir.absolutePath,
            "USER" to "agent",
            "LOGNAME" to "agent",
            "SHELL" to "/system/bin/sh",
            "ENV" to mkshrcFile.absolutePath,
            "TMPDIR" to tmpDir.absolutePath,
            "TEMP" to tmpDir.absolutePath,
            "TMP" to tmpDir.absolutePath,
            "TERM" to "xterm-256color",
            "COLORTERM" to "truecolor",
            "LANG" to "C.UTF-8",
            "LC_ALL" to "C.UTF-8",
            "PATH" to pathEntries.joinToString(":"),
            "BROWSER" to File(localBinDir, "ag-open").absolutePath,
            "SSL_CERT_DIR" to "/system/etc/security/cacerts",
            "ANTIGRAVITY_HOME" to homeDir.absolutePath,
            "ANTIGRAVITY_WORKSPACE" to workspaceDir.absolutePath,
            "EXTERNAL_STORAGE" to "/storage/emulated/0"
        )
        return envMap.entries.map { "${it.key}=${it.value}" }.toTypedArray()
    }

    fun ensureStorageSymlinks() {
        storageLinksDir.mkdirs()
        val extRoot = Environment.getExternalStorageDirectory()
        val links = mapOf(
            "shared" to extRoot,
            "downloads" to File(extRoot, "Download"),
            "documents" to File(extRoot, "Documents"),
            "dcim" to File(extRoot, "DCIM"),
            "pictures" to File(extRoot, "Pictures")
        )
        for ((name, target) in links) {
            val linkFile = File(storageLinksDir, name)
            try {
                if (linkFile.exists() || isSymlink(linkFile)) {
                    continue
                }
                Os.symlink(target.absolutePath, linkFile.absolutePath)
            } catch (_: Throwable) {
                // Best effort; Android /sdcard remains directly accessible by absolute path.
            }
        }
    }

    private fun isSymlink(file: File): Boolean {
        return try {
            Os.lstat(file.absolutePath)
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun ensureBrowserOpenHelpers() {
        val openScript = """
            #!/system/bin/sh
            if [ -n "$1" ]; then
                printf '\033]777;open_url;%s\007' "$1"
            fi
        """.trimIndent() + "\n"

        for (name in listOf("ag-open", "xdg-open", "termux-open-url")) {
            val file = File(localBinDir, name)
            if (!file.exists()) {
                file.writeText(openScript)
            }
            file.setExecutable(true, false)
        }
    }

    private fun ensureShellRc() {
        if (mkshrcFile.exists()) return
        val content = """
            # Antigravity Android Terminal Shell Profile
            export PATH="${localBinDir.absolutePath}:/system/bin:/system/xbin:/vendor/bin"
            export HOME="${homeDir.absolutePath}"
            export TMPDIR="${tmpDir.absolutePath}"
            export TERM="xterm-256color"
            export COLORTERM="truecolor"
            export BROWSER="${File(localBinDir, "ag-open").absolutePath}"
            export SSL_CERT_DIR="/system/etc/security/cacerts"

            alias ll='ls -la'
            alias sdcard='cd /storage/emulated/0'
            alias ws='cd "${workspaceDir.absolutePath}"'

            # Minimalist Antigravity-inspired prompt
            PS1=$'\033[38;2;83;127;196m\u25c6\033[0m \033[38;2;253;253;254m${'$'}{PWD##*/}\033[0m \033[38;2;154;160;172m\u203a\033[0m '
        """.trimIndent() + "\n"
        mkshrcFile.writeText(content)
    }

    private fun ensureAgyDefaultConfig() {
        val settingsFile = File(agyConfigDir, "settings.json")
        if (!settingsFile.exists()) {
            settingsFile.writeText("{\n}\n")
        }
    }
}

package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.BootstrapInstallInfo
import com.example.model.CursorStyle
import com.example.model.ShellMode
import com.example.model.SnippetItem
import com.example.model.TerminalPreferencesState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.terminalDataStore by preferencesDataStore(name = "terminal_pro_prefs")

class TerminalPreferencesRepository(private val context: Context) {

    private object Keys {
        val themeId = stringPreferencesKey("theme_id")
        val fontSizeSp = floatPreferencesKey("font_size_sp")
        val cursorStyle = stringPreferencesKey("cursor_style")
        val lineWrap = booleanPreferencesKey("line_wrap")
        val showExtraKeys = booleanPreferencesKey("show_extra_keys")
        val showStatusStrip = booleanPreferencesKey("show_status_strip")
        val hapticsEnabled = booleanPreferencesKey("haptics_enabled")
        val keepScreenOn = booleanPreferencesKey("keep_screen_on")
        val shellMode = stringPreferencesKey("shell_mode")
        val mirrorBaseUrl = stringPreferencesKey("bootstrap_mirror_base_url")
        val customSnippetsJson = stringPreferencesKey("custom_snippets_json")

        val bsArch = stringPreferencesKey("bs_arch")
        val bsFileCount = intPreferencesKey("bs_file_count")
        val bsSymlinkCount = intPreferencesKey("bs_symlink_count")
        val bsSha256 = stringPreferencesKey("bs_sha256")
        val bsSizeBytes = longPreferencesKey("bs_size_bytes")
        val bsInstalledAt = longPreferencesKey("bs_installed_at")
        val bsSource = stringPreferencesKey("bs_source")
        val bsNativeExec = booleanPreferencesKey("bs_native_exec")
        val bsPrefixPath = stringPreferencesKey("bs_prefix_path")
    }

    val preferencesFlow: Flow<TerminalPreferencesState> = context.terminalDataStore.data.map { prefs ->
        TerminalPreferencesState(
            themeId = prefs[Keys.themeId] ?: "phosphor",
            fontSizeSp = (prefs[Keys.fontSizeSp] ?: 13f).coerceIn(10f, 22f),
            cursorStyle = CursorStyle.entries.find { it.name == prefs[Keys.cursorStyle] } ?: CursorStyle.BLOCK,
            lineWrap = prefs[Keys.lineWrap] ?: true,
            showExtraKeys = prefs[Keys.showExtraKeys] ?: true,
            showStatusStrip = prefs[Keys.showStatusStrip] ?: true,
            hapticsEnabled = prefs[Keys.hapticsEnabled] ?: true,
            keepScreenOn = prefs[Keys.keepScreenOn] ?: false,
            shellMode = ShellMode.entries.find { it.name == prefs[Keys.shellMode] } ?: ShellMode.AUTO,
            bootstrapMirrorBaseUrl = prefs[Keys.mirrorBaseUrl] ?: TerminalPreferencesState.DEFAULT_TERMUX_MIRROR,
        )
    }

    val customSnippetsFlow: Flow<List<SnippetItem>> = context.terminalDataStore.data.map { prefs ->
        val raw = prefs[Keys.customSnippetsJson] ?: return@map emptyList()
        decodeSnippets(raw)
    }

    val bootstrapInfoFlow: Flow<BootstrapInstallInfo?> = context.terminalDataStore.data.map { prefs ->
        val arch = prefs[Keys.bsArch] ?: return@map null
        val sha = prefs[Keys.bsSha256] ?: return@map null
        BootstrapInstallInfo(
            arch = arch,
            fileCount = prefs[Keys.bsFileCount] ?: 0,
            symlinkCount = prefs[Keys.bsSymlinkCount] ?: 0,
            sha256 = sha,
            sizeBytes = prefs[Keys.bsSizeBytes] ?: 0L,
            installedAtEpochMs = prefs[Keys.bsInstalledAt] ?: 0L,
            source = prefs[Keys.bsSource] ?: "",
            nativeExecSupported = prefs[Keys.bsNativeExec] ?: false,
            prefixPath = prefs[Keys.bsPrefixPath] ?: "",
        )
    }

    suspend fun updateTheme(themeId: String) {
        context.terminalDataStore.edit { it[Keys.themeId] = themeId }
    }

    suspend fun updateFontSize(sizeSp: Float) {
        context.terminalDataStore.edit { it[Keys.fontSizeSp] = sizeSp.coerceIn(10f, 22f) }
    }

    suspend fun updateCursorStyle(style: CursorStyle) {
        context.terminalDataStore.edit { it[Keys.cursorStyle] = style.name }
    }

    suspend fun updateLineWrap(enabled: Boolean) {
        context.terminalDataStore.edit { it[Keys.lineWrap] = enabled }
    }

    suspend fun updateShowExtraKeys(enabled: Boolean) {
        context.terminalDataStore.edit { it[Keys.showExtraKeys] = enabled }
    }

    suspend fun updateShowStatusStrip(enabled: Boolean) {
        context.terminalDataStore.edit { it[Keys.showStatusStrip] = enabled }
    }

    suspend fun resetAllPreferences() {
        context.terminalDataStore.edit { prefs ->
            prefs.remove(Keys.themeId)
            prefs.remove(Keys.fontSizeSp)
            prefs.remove(Keys.cursorStyle)
            prefs.remove(Keys.lineWrap)
            prefs.remove(Keys.showExtraKeys)
            prefs.remove(Keys.showStatusStrip)
            prefs.remove(Keys.hapticsEnabled)
            prefs.remove(Keys.keepScreenOn)
            prefs.remove(Keys.shellMode)
            prefs.remove(Keys.mirrorBaseUrl)
        }
    }

    suspend fun updateHaptics(enabled: Boolean) {
        context.terminalDataStore.edit { it[Keys.hapticsEnabled] = enabled }
    }

    suspend fun updateKeepScreenOn(enabled: Boolean) {
        context.terminalDataStore.edit { it[Keys.keepScreenOn] = enabled }
    }

    suspend fun updateShellMode(mode: ShellMode) {
        context.terminalDataStore.edit { it[Keys.shellMode] = mode.name }
    }

    suspend fun updateMirrorBaseUrl(url: String) {
        context.terminalDataStore.edit {
            it[Keys.mirrorBaseUrl] = url.trim().ifEmpty { TerminalPreferencesState.DEFAULT_TERMUX_MIRROR }
        }
    }

    suspend fun saveCustomSnippets(items: List<SnippetItem>) {
        context.terminalDataStore.edit { it[Keys.customSnippetsJson] = encodeSnippets(items) }
    }

    suspend fun saveBootstrapInfo(info: BootstrapInstallInfo?) {
        context.terminalDataStore.edit { prefs ->
            if (info == null) {
                prefs.remove(Keys.bsArch)
                prefs.remove(Keys.bsFileCount)
                prefs.remove(Keys.bsSymlinkCount)
                prefs.remove(Keys.bsSha256)
                prefs.remove(Keys.bsSizeBytes)
                prefs.remove(Keys.bsInstalledAt)
                prefs.remove(Keys.bsSource)
                prefs.remove(Keys.bsNativeExec)
                prefs.remove(Keys.bsPrefixPath)
            } else {
                prefs[Keys.bsArch] = info.arch
                prefs[Keys.bsFileCount] = info.fileCount
                prefs[Keys.bsSymlinkCount] = info.symlinkCount
                prefs[Keys.bsSha256] = info.sha256
                prefs[Keys.bsSizeBytes] = info.sizeBytes
                prefs[Keys.bsInstalledAt] = info.installedAtEpochMs
                prefs[Keys.bsSource] = info.source
                prefs[Keys.bsNativeExec] = info.nativeExecSupported
                prefs[Keys.bsPrefixPath] = info.prefixPath
            }
        }
    }

    private fun encodeSnippets(items: List<SnippetItem>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("command", item.command)
                    put("description", item.description)
                    put("category", item.category)
                },
            )
        }
        return arr.toString()
    }

    private fun decodeSnippets(raw: String): List<SnippetItem> {
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { idx ->
                val obj = arr.getJSONObject(idx)
                SnippetItem(
                    id = obj.optString("id", "custom_$idx"),
                    title = obj.optString("title", "Command"),
                    command = obj.optString("command", ""),
                    description = obj.optString("description", ""),
                    category = obj.optString("category", "Custom"),
                    isCustom = true,
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        val builtInSnippets: List<SnippetItem> = listOf(
            SnippetItem(
                id = "bi_neofetch",
                title = "System Overview (neofetch)",
                command = "neofetch",
                description = "Display ASCII logo, Android version, kernel, CPU, RAM, and Termux status",
                category = "System",
            ),
            SnippetItem(
                id = "bi_termux_info",
                title = "Termux Diagnostics",
                command = "termux-info",
                description = "Inspect PREFIX, HOME, architecture, and bootstrapper execution mode",
                category = "Termux",
            ),
            SnippetItem(
                id = "bi_bootstrap",
                title = "Open Bootstrap Installer",
                command = "termux-setup-bootstrap",
                description = "Jump directly to the official Termux bootstrapper downloader screen",
                category = "Termux",
            ),
            SnippetItem(
                id = "bi_setup_storage",
                title = "Setup Shared Storage",
                command = "termux-setup-storage",
                description = "Request Android storage permission and symlink ~/storage/shared, downloads, dcim, etc.",
                category = "Termux",
            ),
            SnippetItem(
                id = "bi_uname",
                title = "Kernel & Architecture",
                command = "uname -a",
                description = "Show full Linux kernel release, build info, and hardware machine type",
                category = "System",
            ),
            SnippetItem(
                id = "bi_ls",
                title = "List Home Directory",
                command = "ls -la",
                description = "Show all files including hidden dotfiles (.bashrc, .termux)",
                category = "Files",
            ),
            SnippetItem(
                id = "bi_disk",
                title = "Disk Free Space",
                command = "df -h",
                description = "Inspect mounted partition capacity and available storage",
                category = "Files",
            ),
            SnippetItem(
                id = "bi_mem",
                title = "Memory Usage",
                command = "cat /proc/meminfo | head -n 10",
                description = "Read live RAM statistics from Linux /proc/meminfo",
                category = "System",
            ),
            SnippetItem(
                id = "bi_env",
                title = "Environment Variables",
                command = "env | sort",
                description = "Print sorted PREFIX, HOME, PATH, TMPDIR, and Android environment",
                category = "Termux",
            ),
            SnippetItem(
                id = "bi_ping",
                title = "Network Latency Check",
                command = "ping -c 4 1.1.1.1",
                description = "Send 4 ICMP echo requests to verify internet connectivity",
                category = "Network",
            ),
            SnippetItem(
                id = "bi_getprop",
                title = "Android Build Properties",
                command = "getprop ro.product.model; getprop ro.build.version.release; getprop ro.product.cpu.abi",
                description = "Query model, Android version, and primary CPU ABI",
                category = "System",
            ),
            SnippetItem(
                id = "bi_tree",
                title = "Inspect PREFIX/bin",
                command = "ls -la \$PREFIX/bin 2>/dev/null | head -n 25 || echo 'Install bootstrap first'",
                description = "Preview extracted Termux binaries inside PREFIX/bin",
                category = "Termux",
            ),
            SnippetItem(
                id = "bi_apt_conf",
                title = "Check Termux apt.conf",
                command = "cat \$PREFIX/etc/apt/apt.conf 2>/dev/null || echo 'apt.conf not generated yet'",
                description = "Verify rewritten PREFIX paths configured for apt & dpkg",
                category = "Termux",
            ),
            SnippetItem(
                id = "bi_ports",
                title = "Active Connections",
                command = "cat /proc/net/tcp /proc/net/tcp6 2>/dev/null | head -n 20",
                description = "Inspect active TCP socket states on this device",
                category = "Network",
            ),
        )
    }
}

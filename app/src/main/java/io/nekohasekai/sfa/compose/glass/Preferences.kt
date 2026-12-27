package io.nekohasekai.sfa.compose.glass

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

internal data class AppOptions(
    val version: String,
    val language: String,
    val notifications: Boolean,
    val speed: Boolean,
    val automatic: Boolean,
    val fdroid: Boolean,
    val multipleSources: Boolean,
    val customUpdates: Boolean,
    val token: Boolean,
    val mirror: String,
    val beta: Boolean,
    val checking: Boolean,
    val update: String?,
    val silent: Boolean,
    val method: String,
    val background: Boolean,
    val cache: String,
    val verifying: Boolean = false,
    val installError: String? = null,
)

internal enum class AppAction {
    Version,
    Language,
    Notifications,
    Speed,
    Terminal,
    Automatic,
    Source,
    Token,
    Mirror,
    Track,
    Check,
    Download,
    Silent,
    Method,
    Permission,
    Background,
    Cache,
}

@Composable
internal fun AppRows(
    s: AppOptions,
    action: (AppAction) -> Unit,
) {
    GroupTitle("常规", initial = true)
    Section {
        Option("应用版本", Glyph.Info, s.version) { action(AppAction.Version) }
        Rule()
        PairLine("语言", s.language) { action(AppAction.Language) }
        Rule()
        Option("服务通知", Glyph.Info, toggle = s.notifications) { action(AppAction.Notifications) }
        Rule(50)
        Option("通知显示实时网速", Glyph.Activity, toggle = s.speed) { action(AppAction.Speed) }
        Rule(50)
        Option("Tailscale 终端", Glyph.Tools) { action(AppAction.Terminal) }
    }
    GroupTitle("应用更新")
    Section {
        Option("自动检查更新", Glyph.Refresh, toggle = s.automatic) { action(AppAction.Automatic) }
        Rule()
        PairLine("更新来源", if (s.fdroid) "F-Droid" else "GitHub", if (s.multipleSources) ({ action(AppAction.Source) }) else null)
        if (s.fdroid) {
            Rule()
            Option("F-Droid 镜像", Glyph.Nodes, s.mirror) { action(AppAction.Mirror) }
        } else if (s.customUpdates) {
            Rule()
            Option("GitHub Token", Glyph.Shield, if (s.token) "已设置" else "未设置") { action(AppAction.Token) }
        }
        if (s.customUpdates) {
            Rule()
            PairLine("更新通道", if (!s.fdroid && s.beta) "Beta 版" else "稳定版", if (!s.fdroid) ({ action(AppAction.Track) }) else null)
        }
        Rule()
        Option("检查更新", Glyph.Refresh, if (s.checking) "检查中" else "") { if (!s.checking) action(AppAction.Check) }
        if (s.update != null) {
            Rule(50)
            Option("下载更新", Glyph.Down, s.update) { action(AppAction.Download) }
        }
    }
    if (s.customUpdates) {
        GroupTitle("安装")
        Section {
            Option(if (s.verifying) "验证中…" else "静默安装", Glyph.Down, toggle = s.silent) { if (!s.verifying) action(AppAction.Silent) }
            Rule()
            PairLine("安装方式", s.method) { action(AppAction.Method) }
            Rule()
            Option("授予安装权限", Glyph.Shield) { action(AppAction.Permission) }
            Rule(50)
            Option("后台自动更新", Glyph.Refresh, toggle = s.background) { action(AppAction.Background) }
        }
        if (!s.installError.isNullOrEmpty()) Caption(s.installError)
    }
    GroupTitle("存储")
    Section { Option("清理缓存", Glyph.Trash, s.cache) { action(AppAction.Cache) } }
}

@Composable
internal fun TerminalRows(
    light: String,
    dark: String,
    lightCustom: Boolean,
    darkCustom: Boolean,
    font: String,
    size: Int,
    theme: (Boolean) -> Unit,
    toggle: (Boolean) -> Unit,
    edit: (Boolean) -> Unit,
    pickFont: () -> Unit,
    pickSize: () -> Unit,
) {
    for (night in listOf(false, true)) {
        val custom = if (night) darkCustom else lightCustom
        GroupTitle(if (night) "深色配置" else "浅色配置", initial = !night)
        Section {
            Option("主题", if (night) Glyph.Moon else Glyph.Sun, if (night) dark else light) { theme(night) }
            Rule(50)
            Option("自定义配置", Glyph.Tools, toggle = custom) { toggle(night) }
            if (custom) {
                Rule(50)
                Option("编辑自定义配置", Glyph.File) { edit(night) }
            }
        }
    }
    GroupTitle("Ghostty 终端")
    Section {
        Option("字体", Glyph.File, font, action = pickFont)
        Rule()
        PairLine("字号", size.toString(), pickSize)
    }
}

@Composable
internal fun OverrideRows(
    redirect: Boolean,
    enabled: Boolean,
    managed: Boolean,
    scanning: Boolean,
    canManage: Boolean,
    exclude: Boolean,
    count: Int,
    mode: String,
    packages: Set<String>,
    toggleRedirect: () -> Unit,
    toggleEnabled: () -> Unit,
    toggleManaged: () -> Unit,
    proxyMode: () -> Unit,
    manage: () -> Unit,
    query: () -> Unit,
) {
    GroupTitle("路由", initial = true)
    Section { Option("自动重定向", Glyph.Chain, toggle = redirect, action = toggleRedirect) }
    GroupTitle("应用")
    Section {
        Option("分应用代理", Glyph.Grid, toggle = enabled) { if (!scanning) toggleEnabled() }
        if (enabled && canManage) {
            Rule(50)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).tap { if (!scanning) toggleManaged() },
                Arrangement.spacedBy(12.dp),
                androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Mark(Glyph.Shield, 25, scene.blue)
                Column(Modifier.weight(1f)) {
                    Label("托管模式", 16, weight = 600)
                    Label(if (scanning) "正在扫描应用…" else "自动排除中国应用", 13, scene.sub)
                }
                Toggle(managed)
            }
            if (!managed) {
                Rule()
                PairLine("代理模式", if (exclude) "绕过所选应用" else "仅代理所选应用", proxyMode)
                Rule()
                Option("管理应用", Glyph.Grid, "$count 个应用", action = manage)
            }
        }
        Rule()
        PairLine("应用查询方式", mode, query)
    }
    if (enabled && managed && canManage && !scanning) {
        GroupTitle("已自动绕过 · ${packages.size} 个应用")
        packages.sorted().chunked(12).forEach { batch ->
            Section {
                batch.forEachIndexed { i, pkg ->
                    if (i > 0) Rule()
                    PairLine(pkg, "直连")
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
    Caption("覆写只作用于运行时。托管名单与手动选择的应用分别保存。")
}

internal enum class ModuleAction { Status, Logs, Export, Restart, Enable, Manage, Rename, Prefix, Test, Permissions, More }

@Composable
internal fun ModuleRows(
    status: String,
    active: Boolean,
    pending: Boolean,
    enabled: Boolean,
    rename: Boolean,
    prefix: String,
    count: Int,
    action: (ModuleAction) -> Unit,
) {
    Summary(Glyph.Shield, "LSPosed 模块", status)
    GroupTitle("模块")
    Section {
        Option("启用模块", Glyph.Power, toggle = active) { action(ModuleAction.Status) }
        Rule(50)
        PairLine("版本状态", status)
        Rule()
        Option("模块日志", Glyph.File, if (!active || pending) "不可用" else "") { action(ModuleAction.Logs) }
        Rule(50)
        Option("导出调试信息", Glyph.Up, if (!active || pending) "不可用" else "") { action(ModuleAction.Export) }
        Rule(50)
        Option("重新启动", Glyph.Refresh, if (pending) "" else "无需重启") { action(ModuleAction.Restart) }
    }
    GroupTitle("隐藏设置")
    Section {
        Option("抵抗 VPN 检测", Glyph.Shield, toggle = enabled) { action(ModuleAction.Enable) }
        Rule(50)
        Option("应用管理", Glyph.Grid, "$count 个应用") { action(ModuleAction.Manage) }
        Rule(50)
        Option("接口重命名", Glyph.Chain, toggle = rename) { action(ModuleAction.Rename) }
        if (rename) {
            Rule()
            PairLine("接口前缀", prefix) { action(ModuleAction.Prefix) }
        }
        Rule()
        Option("运行检测测试", Glyph.Activity) { action(ModuleAction.Test) }
    }
    GroupTitle("授权")
    Section {
        Option("Root 与 Shizuku", Glyph.Tools) { action(ModuleAction.Permissions) }
        Rule(50)
        Option("获取 Shizuku", Glyph.External) { action(ModuleAction.More) }
    }
}

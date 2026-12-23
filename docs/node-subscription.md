# KinRoute 节点订阅

当前开发基线：上游 Android main 1.14.10，core 1.14.10。独立应用 ID：`com.jeasonkin.kinroute`。不覆盖官方客户端；原有应用登录状态不会自动迁移。

## 使用方式

### 新增普通节点订阅
配置 → 新增 → 远程 → 打开「普通节点订阅（SS / VLESS）」→ 粘贴 HTTPS 订阅地址 → 保存。
必要时按订阅提供方文档设置 User-Agent；默认使用应用的正常 User-Agent。默认自动更新 60 分钟。
客户端会生成包含手动选择组和自动测速组的本地配置，不使用订阅转换网站或服务器。

### 保留 Tailscale / 自定义分流
先将原有合法 JSON 配置导入为本地配置，再进入「编辑配置」→「普通节点订阅」。
填入 HTTPS 地址，选择关联的现有代理 selector，保存。订阅直接替换该选择组中的旧代理节点，直接在原选择组切换；也可选择 `Subscription · Auto`。旧版嵌套的 `Subscription · Nodes` 组在下一次成功刷新时迁移。
不覆盖 DNS、路由、Tailscale endpoint、直连及其他无关组。若其他配置引用了被替换的节点而导致无法通过配置校验，则保留原配置并报错。
若首次使用新安装的独立客户端，Tailscale 可能需要重新登录。
在配置页面点击刷新或启用自动更新。清空订阅链接并保存会停止后续更新，但保留现有节点；重新填写即可恢复。
导出普通 JSON 会保留运行配置和节点，但不会导出订阅 URL 或登录状态。导入后需要重新填写订阅地址。

### 范围和限制
- 普通文本和 Base64 节点列表，Shadowsocks 常见 AEAD/2022 方法、VLESS TCP/REALITY、TLS、WS、gRPC 的支持子集。
- 流量、到期、重置及导航等订阅提示原文展示在配置卡片和编辑配置中；不参与代理切换或自动测速。重复节点及不兼容节点条目跳过。不会把空结果或失败页面替换成运行配置；若仅返回流量或到期提示，更新展示内容但仍保留上次节点。
- 目前每个本地配置一个独立订阅源；原有远程 JSON 配置不变。
- 不保证任意机场协议扩展兼容；不自动关闭证书检查。
- Android WorkManager 调度受系统省电和网络状态制约，周期不是实时保证。
- 本地 JSON 修改与订阅刷新互斥；如果打开编辑器后发生刷新，拒绝用旧副本覆盖并要求重新打开。

## 测速
沿用 sing-box 核心的 URLTest（真连接延迟测试），默认通过每个节点访问 https://www.gstatic.com/generate_204，发起 HTTPS HEAD 请求并测量响应时间，单位毫秒；超时 15 秒。不是 ICMP Ping，也不是下载带宽测试。信息行不会作为节点参加测速。

## 构建
- Android 客户端源码基线与 `version.properties` 一致。
- JDK 17 用于构建与官方配套的 libbox；Gradle/Android 插件使用仓库锁定版本。
- 从 SagerNet/sing-box 官方 v1.14.10 源码按其 `cmd/internal/build_libbox` 构建带 Tailscale 的 Android AAR，放置在 `app/libs/libbox.aar`（legacy flavor 另需 `libbox-legacy.aar`）。
- 安装该工程指定的 SDK 37.1 / NDK 28.0.13004108 后执行 `./gradlew :app:testOtherDebugUnitTest :app:assembleOtherDebug`。
- 调试 APK 可安装到 arm64 手机测试，正式 APK 应另行使用自己的私有签名密钥，绝不能把密钥或订阅写入公开仓库。
- 验收：先验证全量编译，再在手机进行真实订阅导入、手动刷新、自动刷新、同时访问正常代理目标与家庭服务，以及 Wi-Fi/移动网络切换，不应仅凭代码或 VPN 图标宣称通过。

## License
Inherited upstream GPL license and attribution are kept in LICENSE and README.

## 验证状态
- Kotlin/JVM：9 项解析、配置替换、旧版迁移及错误保护测试通过。
- 官方 Linux sing-box 1.14.10：独立配置与含 Tailscale 的合成配置均通过 `check`；35 节点的合成测试保留所有非 outbound 字段。
- kin.1 已通过完整 Android 构建并由用户安装；kin.2 修改需重新通过 Android CI 和手机验证。

# WebView 原型接入与验收记录 v0.3.0

## 交付物

- APK：`app/build/outputs/apk/debug/app-debug.apk`
- applicationId：`com.family.tutor`
- versionCode / versionName：`3 / 0.3.0`
- 构建类型：debug（debug 签名，可安装测试）
- HTML 资源：APK 内 `assets/ui-redesign/`
- 文件大小：11,995,481 bytes
- SHA-256：`662FE13F3EA1AA6222D4A74F7BF0DF766D086BDF10BA4B1DBB6C11DC25FEB0FD`

## 实施内容

- MainActivity 改为加载项目内同一套 HTML 原型，APK 与浏览器原型共用 `index.html`、CSS 和 JS。
- Gradle 在 `preBuild` 阶段自动把 `docs/ui-redesign/index.html`、`app.css`、`tokens.css`、`app.js` 和 `native-adapter.js` 同步进 APK。
- 新增 `WebBridge.kt`，以白名单 JSON 动作把 WebView 与 Kotlin/Room、DeepSeek、TTS、PIN、复习和词库能力连接起来。
- `native-adapter.js` 只在 APK 中启用；浏览器原型没有桥接对象时继续使用 mock 数据和原有回归流程。
- 已接通设置、首页快照、拍照/相册图片保存、识题、解题提示/解析/诊断、题目和证据保存、错题集、周场复习、词库导入、三种听写模式、TTS 重听、家长 PIN、报告和 AI 点评。

## 验证

- `node --check docs/ui-redesign/app.js`：通过。
- `node --check docs/ui-redesign/native-adapter.js`：通过。
- `node docs/ui-redesign/verify-prototype.mjs`：**20/20 通过**。
- Android 单元测试（ASCII 盘符映射后运行）：**21/21 通过**。
- `:app:assembleDebug`：成功。
- APK 中已检查 `assets/ui-redesign/` 五个资源均存在。
- `apksigner verify --verbose`：APK v2 签名通过。

## 限制

- 当前主机仍没有可用的 Android ADB 设备；既有 AVD 因缺少 hypervisor driver 无法进入系统，因此未把安装后模拟器冒烟测试记为通过。
- WebView 的相机/相册入口使用本地文件选择器；真实设备上仍应验证厂商相机权限、文件选择器和横竖屏切换。
- 浏览器模式和 APK 模式的数据源不同：浏览器用于视觉/交互回归，APK 使用本地 Room 和 Kotlin 业务。

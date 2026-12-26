# Compose 手机适配与构建验收 v0.4.0

## 交付物

- APK：`app/build/outputs/apk/debug/app-debug.apk`
- 交付副本：`dist/学习辅导-Compose-v0.4.0-debug.apk`
- applicationId：`com.family.tutor`
- versionCode / versionName：`4 / 0.4.0`
- 构建类型：debug，可安装到真机测试
- minSdk / targetSdk：`26 / 35`
- APK 大小：`11,537,805` bytes
- SHA-256：`96DDA614354E01AD4EA352E705909601C199502A6F9F15FAA0B4D55C70012E09`

## 实施内容

- `MainActivity` 直接启动 `TutorApp()`，界面改为 Jetpack Compose 原生实现。
- 首页、拍题、解题引导、错题集、本周复习、英语词库、听写、设置和家长模式均由 Compose 页面提供，并复用 Room、DeepSeek、相机/相册、TTS、PIN 和学习证据逻辑。
- 手机宽度使用底部导航；屏幕宽度达到 840dp 时使用侧边导航。大屏内容限制最大 1200dp；设置页学段按钮在窄屏按每行 3 个排列。
- 根页面启用 edge-to-edge，并应用安全区内边距；启动数据库异常时显示错误和重试按钮。
- 移除 WebView 原型资源同步和未使用的 `WebBridge.kt`。HTML 原型保留在 `docs/ui-redesign/`，用于视觉评审和浏览器交互回归，不嵌入当前 APK。

## 验证

- `:app:assembleDebug`：通过。
- `:app:testDebugUnitTest`：**21/21 通过**。中文路径下 Gradle 测试类发现有环境问题，使用临时 `X:` ASCII 盘符映射重跑通过。
- APK 包内容：不包含 `assets/ui-redesign/`、`index.html` 或 `native-adapter.js` 原型资源。
- APK 签名：debug 签名校验通过；`apksigner verify --verbose` 报告 APK v2 为 `true`，v1/v3 未启用。
- 未启动 Android 模拟器；按用户要求，安装、相机权限、屏幕旋转、真机触控和厂商文件选择器由用户在实际设备上验证。

## 真机验收建议

1. 安装 APK，首次打开确认自动进入设置并选择学段。
2. 在浅色模式确认暖白背景；切换夜间模式确认深色背景和系统栏图标可读。
3. 在手机竖屏走通：拍题/相册选图、分析、引导、记录、错题、复习、英语听写和家长 PIN。
4. 旋转屏幕或在平板上打开，确认导航从底部切换为侧栏，内容不被状态栏或导航栏遮挡。
5. 需要 AI 识别时在设置页配置 API Key；无网络时确认本地错题、已缓存数据和听写页面仍可打开。

## 限制

- 当前手机和平板分别使用本机数据，未实现跨设备同步。
- Debug APK 使用 debug 证书；正式发布前应配置 release 签名和版本策略。
- 真机端到端验证尚未由本机执行，需以实际 Android 设备结果为准。

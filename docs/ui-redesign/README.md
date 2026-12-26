# 学习辅导 UI 重设计与原型说明

> 更新日期：2026-12-26。当前 Android APK 为 v0.4.0 原生 Jetpack Compose 版；HTML 仅作为可交互设计原型，不再嵌入 APK。

## 文件说明

| 文件 | 用途 |
|---|---|
| `index.html` | 浏览器中的可交互 UI 原型入口，无需构建 |
| `tokens.css` | 语义色、分类色、7 套强调色主题、夜间模式和尺寸 token |
| `app.css`、`app.js` | HTML 原型样式、路由、状态和交互 |
| `DesignTokens.kt` | 由 `tokens.css` 生成的 Compose 颜色、圆角、间距和字号常量 |
| `gen-tokens.js` | token 生成器；编辑 CSS token 后运行 `node gen-tokens.js` |
| `verify-prototype.mjs` | HTML 原型交互回归脚本，依赖 Node.js 22+ 和本机 Microsoft Edge |
| `native-adapter.js` | v0.3 WebView 版遗留适配脚本；v0.4 APK 不加载它 |

## 当前 APK：v0.4.0 Compose

Android 启动入口为 `app/src/main/java/com/family/tutor/MainActivity.kt`，界面由 `TutorApp()` 和 `UiCore.kt`、`UiStudy.kt`、`UiEnglish.kt` 中的 Compose 页面提供。学习数据使用本机 Room 数据库；HTML 原型文件不打包进 APK，旧 `WebBridge.kt` 已移除。

手机和窄屏使用底部导航；宽度达到 840dp 时切换为侧边导航。内容区会在大屏居中并限制最大宽度，系统状态栏和显示缺口通过安全区处理。设置中的学段选项在手机上按每行 3 个排列。手机和平板可分别使用，各自数据保存在本机，当前不做跨设备同步。

APK 版本、验证结果、文件校验值与真机测试说明见 [Compose v0.4.0 构建与验收](../../dist/Compose手机适配与构建验收-v0.4.0.md)。

## 在浏览器打开原型

双击 `index.html` 即可查看。顶部原型控制台可以选择页面、页面状态、7 套主题、浅色/夜间外观，以及横屏/竖屏预览。示例深链：

```text
index.html#page=guide&state=hint&accent=plum&mode=dark&orient=portrait
```

原型包含拍题引导、英语听写和周复习等演示流程。浏览器模式使用本地示例数据；真实 Android 业务由 Compose 页面实现。

运行原型回归：

```text
node verify-prototype.mjs
```

脚本会启动仅监听本机回环地址的临时静态服务器，并通过 Edge 无头模式操作页面，不访问外网，也不需要 npm 依赖。

## 设计决策

| 范围 | 决策 |
|---|---|
| 优先级 | 易用优先，美观服务于易用 |
| 浅色主题 | 7 套强调色主题统一使用暖白主背景 `#F7F5F4` |
| 夜间主题 | 保留深色背景和对应强调色 |
| 主题入口 | 跟随系统，设置页可切换浅色或夜间 |
| 家长入口 | 只放设置页，符合需求文档和开发文档 |
| 日期 | 首页显示设备本地日期 |
| 导航 | 手机底部导航；宽屏侧边导航 |
| 无障碍 | 原型有语义标题、键盘单选、模态焦点管理和状态播报；Compose 使用原生控件语义 |
| 离线边界 | 错题、已有本地数据和听写可在本机使用；AI 题目识别与讲解需要网络和 API Key |

## 原型与产品的范围

HTML 原型保留用于评审视觉、检查交互概念和运行浏览器回归。它使用的模拟数据和 WebView 适配代码不代表当前 APK 的运行方式。现行 APK 使用 Compose 原生页面，真机安装和相机、键盘、屏幕旋转等设备相关验证由用户在实际 Android 设备上完成。

历史 WebView 构建记录保留在 `dist/WebView原型接入与验收-v0.3.0.md`，仅供版本追溯。

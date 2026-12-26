# 答题助手（QuizHelper）

> 一个基于 **Android 无障碍服务 + 大模型（OpenAI 兼容接口）** 的答题辅助演示项目：读取屏幕上的题目与选项，调用多模态模型给出答案，并在无障碍服务能力范围内自动点选。

> [!WARNING]
> 本项目仅供 **学习、技术研究与个人演示** 使用。请勿将其用于任何考试作弊、违反所在平台规则或法律法规的场景。项目不包含、也不应被用于绕过验证码、付费墙或风控机制。

## 📢 公告

> 最新公告与讨论：[Discussions · Announcements](https://github.com/QingSe216/quizhelper/discussions/1) ｜ 最新下载：[v0.2.0 Release](https://github.com/QingSe216/quizhelper/releases/tag/v0.2.0)

- **2026-12-27 · v0.2.0 发布**
  - 三套界面风格：Apple（iOS 分组卡片）/ Miuix（澎湃大圆角）/ MD3（Material You 动态取色），支持平滑切换，顶部悬浮窗随风格实时换肤。
  - 首页重排：启动悬浮窗 → 做题速度 → 运行状态。
  - 做题速度三档滑块（low 1200ms / high 800ms / max 300ms）。
  - 整页交叉淡入淡出 + 悬浮窗 220ms 颜色渐变，消除切换风格时的闪动。
  - ML Kit 中文 OCR 兜底（整屏 + 选项行裁剪识别），无节点树页面也能作答。
  - 大模型调用 HTTP keep-alive 长连接 + 选择题本地直选快路径，整卷平均约 6–7 秒/题。
  - 安装包精简：仅打包 arm64-v8a，Release 包启用 R8 压缩与资源裁剪，体积约 **16.1 MB**。

## ✨ 功能特性

- **无障碍读屏**：优先解析当前窗口节点树（题目、选项、输入框）；节点树不可用时自动降级为截图 + ML Kit 中文 OCR。
- **大模型决策**：兼容 OpenAI Chat Completions 协议，可自定义 Base URL / 文本模型 / 视觉模型 / API Key（仅保存在本机应用私有存储）。
- **自动作答**：单选 / 多选 / 填空，带置信度阈值，低于阈值自动暂停交还用户；不会自动提交试卷。
- **悬浮窗**：顶部小胶囊显示状态与开关，可拖动、点按展开详情卡片（步骤 / 答案 / 最近动作 / 暂停原因），随界面风格换肤。
- **三套界面风格**：Apple / Miuix / MD3，支持系统夜间模式与 MD3 动态取色。
- **做题速度**：三档滑块（慢速 / 快速 / 极速），即改即存。

## 📱 截图

| 首页（Miuix） | 设置 · 界面风格 |
| --- | --- |
| ![首页](docs/images/home.png) | ![风格](docs/images/settings_style.png) |

## 📦 下载安装

前往 [Releases](../../releases) 页面下载最新 `app-release.apk`（仅支持 **arm64-v8a**，Android 11+ / minSdk 30，需要授予「无障碍服务」与「悬浮窗权限」）。

> Release 包沿用 debug 签名，方便直接从旧调试包覆盖升级；如需上架请自行替换为正式签名。

## 🛠 构建

环境要求：JDK 17、Android SDK（compileSdk 36）。

```bash
./gradlew :app:assembleDebug        # 调试包
./gradlew :app:assembleRelease      # 精简发布包（R8 + 资源裁剪）
```

`:demoquiz` 模块是一个本地答题演示 App（包名 `com.example.quizdemo`），用于配合测试无障碍读屏与自动作答流程。

## 🧩 项目结构

```
app/src/main/java/com/example/quizhelper/
├── brain/          # 大模型客户端（OpenAI 兼容、keep-alive）
├── data/           # 设置模型与 DataStore 持久化
├── engine/         # 答题引擎（状态机、决策、点选）
├── overlay/        # 悬浮窗控制器与自绘开关
├── perception/     # 节点树提取与 OCR 兜底
├── service/        # 无障碍服务
└── ui/             # Compose 界面：三风格主题与组件
```

## 📄 许可

[MIT](LICENSE)

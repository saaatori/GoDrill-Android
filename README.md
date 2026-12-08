# GoDrill

GoDrill 是一款专注 **Go 后端面试** 的纯离线原生 Android 刷题应用（Kotlin + Jetpack Compose + Material 3）。

## 核心特性

- **14 大知识领域两级分类题库**：覆盖 Go 语言基础、Go 并发、Go 运行时、Go 工程化、MySQL、PostgreSQL、Redis、消息队列、Nginx/网关、计算机网络、操作系统、分布式与微服务、系统设计/场景题、云原生。
- **6 种题型**：单选、多选（区分少选与错选）、判断、代码阅读（Go 语法高亮 + 显式单/多选）、问答、场景设计。
- **SM-2 间隔重复复习**：首次作答自动进入复习队列，按凌晨 4:00 逻辑日分界调度。
- **错题本 / 收藏 / 个人笔记**：客观题答错自动进错题本，连续答对 3 次自动移出；支持 Markdown 笔记与实时预览。
- **AI 评分（可选）**：兼容 OpenAI 协议，用户自备 API Key（Android Keystore AES-GCM 加密存储，不进备份与日志）。
- **离线数据掌控**：支持题包 JSON 导入导出（含完整 Schema/语义校验）与全量备份恢复（恢复前自动备份近 3 份）。
- **统计与打卡**：掌握度进度条、连续打卡、Canvas 自绘做题热力图、WorkManager 每日复习提醒。

## 技术栈

- **语言与 UI**：Kotlin、Jetpack Compose、Material 3（动态取色）
- **架构**：MVVM + 单向数据流（StateFlow）、Hilt（KSP）
- **导航与持久化**：Navigation 3、Room（KSP）、DataStore Preferences
- **网络与渲染**：OkHttp、`kotlinx.serialization`、`multiplatform-markdown-renderer`

## 构建方式

- 环境要求：Android Studio（支持 AGP 9.5）、JDK 21、Android SDK 37（minSdk 26）
- 运行单元测试与构建 Debug APK：
  ```bash
  ./gradlew testDebugUnitTest assembleDebug
  ```

## 开源许可

- 代码：[Apache-2.0](LICENSE)
- 内置题库内容：CC BY-SA 4.0

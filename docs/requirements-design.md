# GoDrill 需求分析与设计文档

> Go 后端面试刷题 App（原生 Android）

| 项目 | 内容 |
|---|---|
| 应用名称 | GoDrill（副标题：Go 后端面试刷题） |
| 包名 | `com.godrill.app` |
| 平台 | Android 8.0+（minSdk 26，targetSdk / compileSdk 37） |
| 技术栈 | Kotlin + Jetpack Compose + Material 3 |
| 文档版本 | v1.0（2026-12-08） |
| 状态 | 需求已确认，待进入实施计划 |

---

## 目录

1. [背景与目标](#1-背景与目标)
2. [用户与使用场景](#2-用户与使用场景)
3. [范围与分期](#3-范围与分期)
4. [内容体系](#4-内容体系)
5. [功能需求](#5-功能需求)
6. [页面结构与线框图](#6-页面结构与线框图)
7. [数据模型](#7-数据模型)
8. [题库 JSON 格式](#8-题库-json-格式)
9. [核心算法与规则](#9-核心算法与规则)
10. [AI 评分设计](#10-ai-评分设计)
11. [技术架构](#11-技术架构)
12. [非功能需求](#12-非功能需求)
13. [测试策略](#13-测试策略)
14. [开源相关](#14-开源相关)
15. [风险与待定事项](#15-风险与待定事项)
16. [附录 A：文档自行约定的默认值](#附录-a文档自行约定的默认值)
17. [附录 B：需求决策记录](#附录-b需求决策记录)

---

## 1. 背景与目标

### 1.1 背景

Go 后端业务开发岗位的面试覆盖面广：Go 语言本身（语法、并发、运行时）、数据库（MySQL / PostgreSQL）、中间件（Redis、消息队列、Nginx）、网络与操作系统、分布式与微服务、系统设计场景题等。现有刷题 App 多偏向算法题或 Java 技术栈，缺少一个**专注 Go 后端、可离线、可自定义题库、带记忆曲线复习**的工具。

### 1.2 目标

- **G1**：提供覆盖 Go 后端面试主要知识领域的结构化题库，支持多种题型。
- **G2**：通过错题本 + 间隔重复（SM-2）让"刷过的题真正记住"。
- **G3**：完全离线可用，数据掌握在自己手里（本地数据库 + 备份文件）。
- **G4**：题库可扩展——内置种子题库、App 内增删改、JSON 题包导入导出。
- **G5**：借助大模型（用户自备 API Key）对问答题、场景题作答进行评分反馈。
- **G6**：作为开源项目发布到 GitHub，代码与题库内容便于他人贡献。

### 1.3 非目标（v1.0 不做）

- 在线编程与判题（手机写代码体验差、需远程沙箱）。
- 账号体系、服务端、多端云同步。
- AI 模拟面试、AI 出题、AI 解析追问（见分期规划）。
- 求职流程管理（投递记录、面试轮次）。

---

## 2. 用户与使用场景

### 2.1 用户画像

| 角色 | 描述 |
|---|---|
| 主要用户（作者本人） | Go 后端开发者，准备跳槽或巩固知识，利用碎片时间刷题 |
| 次要用户（开源用户） | 从 GitHub 获取 APK 的其他 Go 开发者；可能贡献题目或代码 |

### 2.2 典型场景

1. **通勤碎片时间**：打开 App → 首页"开始复习" → 完成今天到期的 20 道题。
2. **专项突击**：面试前一周 → 题库 → Redis → 顺序刷全部题目。
3. **查漏补缺**：本子 → 错题本 → 错题重练。
4. **八股深练**：问答题输入自己的答案 → 查看参考答案自评 → 点击 AI 评分，查看遗漏要点。
5. **扩充题库**：在电脑上用 AI 按 JSON Schema 批量生成题目 → 传到手机 → App 内导入。
6. **换机**：旧手机导出备份文件 → 新手机导入恢复。

---

## 3. 范围与分期

| 版本 | 内容 |
|---|---|
| **v1.0（MVP）** | 题库浏览；刷题模式：分类顺序 / 随机筛选 / 错题重练 / 收藏练习 / 每日复习 / 搜索；5 类作答形式（单选、多选、判断、代码阅读、问答 / 场景）；错题本、收藏、笔记；SM-2 复习调度；题目增删改与隐藏；题库 JSON 导入导出；全量备份与恢复；统计（掌握度、打卡、热力图）；主题设置；AI 评分（OpenAI 兼容协议）；每日复习提醒 |
| **v1.x** | 模拟考试（组卷、限时、成绩）；AI 解析追问（多轮对话）；AI 出题（进入"待审核"）；AI 生成解析 |
| **v2.0** | AI 模拟面试；WebDAV 同步；Anthropic 原生协议；英文界面（i18n） |

---

## 4. 内容体系

题目由两个正交维度描述：**知识领域（考什么）** 和 **题型（怎么考）**，另有难度与标签。

### 4.1 知识领域（两级分类）

一级分类如下，二级分类为建议值。分类作为**数据**存储（不写死在代码中），可在 App 内增删改。

| # | 一级分类 | 二级分类（建议） |
|---|---|---|
| 1 | Go 语言基础 | 基础语法、切片与数组、map、字符串、接口、反射、泛型、错误处理、defer/panic/recover |
| 2 | Go 并发 | goroutine、channel、select、sync 包、atomic、context、并发模式 |
| 3 | Go 运行时 | GMP 调度、垃圾回收、内存分配、逃逸分析、栈管理 |
| 4 | Go 工程化 | Go Modules、测试与基准、pprof 与性能优化、Gin、gRPC、GORM、项目结构 |
| 5 | MySQL | 索引、事务与隔离级别、MVCC、锁、日志（redo/undo/binlog）、SQL 优化、分库分表、主从复制 |
| 6 | PostgreSQL | 架构与 MVCC、索引类型、VACUUM、与 MySQL 对比 |
| 7 | Redis | 数据结构与底层编码、持久化、主从与哨兵、集群、缓存问题（穿透/击穿/雪崩）、分布式锁、过期与淘汰 |
| 8 | 消息队列 | Kafka、RabbitMQ、RocketMQ、消息可靠性、顺序消息、幂等消费、积压处理 |
| 9 | Nginx / 网关 | 反向代理、负载均衡、限流、配置与性能、API 网关 |
| 10 | 计算机网络 | TCP（握手/挥手/拥塞控制）、UDP、HTTP/HTTPS、HTTP/2、HTTP/3、DNS |
| 11 | 操作系统 | 进程与线程、IO 模型与多路复用、内存管理、文件系统、Linux 常用命令 |
| 12 | 分布式与微服务 | CAP/BASE、一致性协议、分布式事务、分布式 ID、限流熔断降级、服务注册发现、链路追踪 |
| 13 | 系统设计 / 场景题 | 秒杀、短链接、Feed 流、订单系统、支付幂等、排行榜、IM |
| 14 | 云原生 | Docker、Kubernetes、CI/CD、可观测性 |

### 4.2 题型

| 编码 | 题型 | 作答形式 | 判分方式 |
|---|---|---|---|
| `SINGLE_CHOICE` | 单选题 | 选 1 个选项 | 自动判分 |
| `MULTI_CHOICE` | 多选题 | 选 ≥1 个选项 | 自动判分（全对才算对） |
| `TRUE_FALSE` | 判断题 | 正确 / 错误 | 自动判分 |
| `CODE_READING` | 代码阅读题 | 题干包含 Go 代码，以选择题形式作答；单选或多选由 `answerMode` 字段显式指定 | 自动判分 |
| `SHORT_ANSWER` | 问答题 | 可选输入文字作答，查看参考答案后自评 | 自评 + 可选 AI 评分 |
| `SCENARIO` | 场景设计题 | 同问答题 | 自评 + 可选 AI 评分 |

> **客观题**：单选、多选、判断、代码阅读。**主观题**：问答、场景设计。

### 4.3 难度与标签

- **难度**：简单 / 中等 / 困难（存储为 1 / 2 / 3）。
- **标签**：自由文本，多对多关联，例如"高频""大厂真题""易错"。

### 4.4 种子题库规模（v1.0）

- 每个一级分类至少 **20 题**，总计约 **300 题**。
- 题型分布约为：客观题 60%、问答题 30%、场景题 10%。
- 题目内容在本文档之外单独生产（手写整理 + AI 辅助生成 + 人工审核），必须为原创或使用可兼容授权的来源。

---

## 5. 功能需求

需求编号格式为 `FR-模块-序号`。优先级：**P0** = MVP 必须，**P1** = MVP 应有，**P2** = 后续版本。

### 5.1 题库浏览（BANK）

| 编号 | 需求 | 优先级 |
|---|---|---|
| FR-BANK-01 | 以两级分类树展示题库，一级分类可展开/收起 | P0 |
| FR-BANK-02 | 每个分类显示题目总数与进度（未学 / 学习中 / 已掌握） | P0 |
| FR-BANK-03 | 点击二级分类进入题目列表，显示题型、难度、是否做过、是否收藏 | P0 |
| FR-BANK-04 | 题目列表支持按题型、难度、状态（全部 / 未做 / 做错过）筛选 | P1 |
| FR-BANK-05 | 分类的新增、重命名、排序、删除（删除时须分类下没有题目，或先将题目迁移到其他分类）；用户新建的分类可删除，内置分类可删除但升级时会按种子重新导入 | P1 |
| FR-BANK-07 | 修改内置分类的名称或排序后标记为"已修改"，后续种子题库升级**不覆盖**；已修改的内置分类提供"恢复默认"操作（清除标记并写回种子中的名称与排序） | P0 |
| FR-BANK-06 | 已隐藏题目不出现在列表与练习中，可在"我的 → 已隐藏题目"查看与恢复 | P0 |

### 5.2 刷题练习（PRACTICE）

| 编号 | 需求 | 优先级 |
|---|---|---|
| FR-PRAC-01 | **分类顺序刷**：选择一级或二级分类，按题目排序依次出题；可选"只做未做过的题" | P0 |
| FR-PRAC-02 | **随机刷**：可按分类（多选）、难度（多选）、题型（多选）、状态筛选后随机抽题 | P0 |
| FR-PRAC-03 | **错题重练**：从错题本抽题，可按分类筛选 | P0 |
| FR-PRAC-04 | **收藏练习**：从收藏中抽题 | P0 |
| FR-PRAC-05 | **每日复习**：拉取今日到期的题（见 §9.2），受每日上限约束 | P0 |
| FR-PRAC-06 | 每组默认 10 题，可在设置中调为 5 / 10 / 20 / 50 | P0 |
| FR-PRAC-07 | 中途退出时保存进度，首页显示"继续练习"卡片 | P0 |
| FR-PRAC-08 | 一组完成后显示小结：正确率（仅客观题）、自评分布、用时、错题列表（可点进查看） | P0 |
| FR-PRAC-09 | 答题页支持上一题 / 下一题、收藏、写笔记、查看题目信息 | P0 |
| FR-PRAC-10 | 模拟考试：按规则组卷、限时、交卷出成绩 | P2（v1.x） |

### 5.3 作答与判分（ANSWER）

| 编号 | 需求 | 优先级 |
|---|---|---|
| FR-ANS-01 | 客观题选择后点"提交"，**立即**显示对错、正确答案与解析 | P0 |
| FR-ANS-02 | 多选题全部选对才算对；结果页区分标注"少选"（选中项都正确但不全）与"错选"（含错误选项） | P0 |
| FR-ANS-03 | 客观题判分结果自动映射为 SM-2 质量分：答对 = 4，答错 = 1 | P0 |
| FR-ANS-04 | 主观题流程：看题 →（可选）输入作答 → "查看答案"显示参考答案与要点 → 自评 | P0 |
| FR-ANS-05 | 主观题自评四档：忘了 / 模糊 / 记得 / 很熟，对应 SM-2 质量分 1 / 3 / 4 / 5 | P0 |
| FR-ANS-06 | 主观题若已配置 AI 且输入了作答内容，显示"AI 评分"按钮（手动触发） | P0 |
| FR-ANS-07 | 题干、选项、答案、解析均以 Markdown 渲染，Go 代码块语法高亮 | P0 |
| FR-ANS-08 | 每次作答都写入作答记录（用户答案、对错、自评、用时） | P0 |
| FR-ANS-09 | 解析下方显示个人笔记（如有） | P0 |

### 5.4 每日复习（REVIEW）

| 编号 | 需求 | 优先级 |
|---|---|---|
| FR-REV-01 | 题目首次作答后自动进入复习队列；不单独推送"新题" | P0 |
| FR-REV-02 | 使用 SM-2 算法计算下次复习日期（§9.1），所有题型都纳入 | P0 |
| FR-REV-03 | 任何练习模式下的作答都会更新该题的复习状态 | P0 |
| FR-REV-04 | 每日复习上限默认 100，可调；"一天"以凌晨 4:00 为分界 | P0 |
| FR-REV-05 | 首页显示今日待复习数与今日已复习数 | P0 |
| FR-REV-06 | 调度器以接口抽象（`ReviewScheduler`），便于后续替换为 FSRS | P0 |

### 5.5 错题本、收藏、笔记（NOTEBOOK）

| 编号 | 需求 | 优先级 |
|---|---|---|
| FR-NB-01 | 客观题答错时自动加入错题本（已在则错误次数 +1，连续答对计数清零） | P0 |
| FR-NB-02 | 错题本中的题连续答对 3 次后自动移出；支持手动移出 | P0 |
| FR-NB-03 | 错题本列表显示错误次数、最近错误时间，可按分类筛选 | P0 |
| FR-NB-04 | 任意题目可收藏 / 取消收藏；收藏列表可按分类筛选 | P0 |
| FR-NB-05 | 任意题目可写一条个人笔记（Markdown，可预览），在作答解析下方显示 | P0 |
| FR-NB-06 | "我的笔记"列表展示所有有笔记的题目，点击进入题目详情 | P0 |

### 5.6 题目管理（QUESTION）

| 编号 | 需求 | 优先级 |
|---|---|---|
| FR-Q-01 | 题目详情页：查看题目完整内容（含答案解析）、作答历史、复习状态、AI 评分历史 | P0 |
| FR-Q-02 | 新增题目：表单包括题型、分类、难度、标签、题干、选项、答案、解析、要点（主观题） | P0 |
| FR-Q-03 | 编辑页的 Markdown 字段可切换"编辑 / 预览" | P0 |
| FR-Q-04 | 表单校验：保存时调用与导入共用的 `QuestionValidator`（§8.1 S1–S10）；代码阅读题必须显式选择单选 / 多选（`answerMode`）；题干不为空 | P0 |
| FR-Q-05 | 内置题可编辑，编辑后标记为"已修改"，后续种子题库升级时不覆盖 | P0 |
| FR-Q-06 | 删除题目：内置题为**软删除（隐藏）**，保留全部历史数据，可恢复；用户自建题为**真删除**，需二次确认，并在一个事务内级联删除全部关联数据（规则见 §9.8） | P0 |
| FR-Q-07 | 题目来源 `source` 区分 内置 / 用户 / AI（AI 在 v1.x 使用，v1.0 预留） | P0 |

### 5.7 搜索（SEARCH）

| 编号 | 需求 | 优先级 |
|---|---|---|
| FR-SRCH-01 | 关键词搜索题干、答案、解析、标签、个人笔记 | P0 |
| FR-SRCH-02 | 使用 SQL `LIKE` 模糊匹配（不使用 FTS，避免中文分词问题） | P0 |
| FR-SRCH-03 | 结果列表高亮关键词，显示所属分类与题型 | P0 |
| FR-SRCH-04 | 保留最近 10 条搜索历史，可清空 | P1 |
| FR-SRCH-05 | 输入防抖 300ms | P0 |

### 5.8 AI 评分（AI）

| 编号 | 需求 | 优先级 |
|---|---|---|
| FR-AI-01 | 设置页配置 Base URL、API Key、模型名；提供"测试连接"按钮 | P0 |
| FR-AI-02 | 仅支持 OpenAI 兼容协议（`POST {baseUrl}/chat/completions`） | P0 |
| FR-AI-03 | API Key 经 Android Keystore AES-GCM 加密后存储，界面只显示掩码 | P0 |
| FR-AI-04 | 评分结果结构化展示：总分、命中要点、遗漏要点、错误表述、改进建议、参考表述 | P0 |
| FR-AI-05 | 保存评分历史，题目详情页可查看同一题多次作答的得分变化 | P0 |
| FR-AI-06 | AI 分数仅作参考，**不影响** SM-2 调度 | P0 |
| FR-AI-07 | 非流式请求，超时 60s；错误分类提示（见 §10.5） | P0 |
| FR-AI-08 | 提示词模板内置在代码中，不开放用户编辑 | P0 |
| FR-AI-09 | 解析追问、AI 出题、AI 生成解析 | P2（v1.x） |

### 5.9 统计（STATS）

| 编号 | 需求 | 优先级 |
|---|---|---|
| FR-STAT-01 | 总作答次数、已做题数 / 题库总数、客观题正确率 | P0 |
| FR-STAT-02 | 各一级分类的掌握度（进度条，分三段：未学 / 学习中 / 已掌握），定义见 §9.6 | P0 |
| FR-STAT-03 | 连续打卡天数（当日至少作答 1 题即算打卡）与历史最长连续天数 | P0 |
| FR-STAT-04 | 做题热力图（类似 GitHub 贡献图），默认显示近 6 个月，可横向滚动查看近一年 | P0 |
| FR-STAT-05 | 今日待复习数、今日已作答数 | P0 |
| FR-STAT-06 | 图表用 Compose Canvas 自绘，不引入第三方图表库 | P0 |

### 5.10 导入导出与备份（DATA）

| 编号 | 需求 | 优先级 |
|---|---|---|
| FR-DATA-01 | 首次启动时从 `assets/seed/` 导入种子题库到 Room | P0 |
| FR-DATA-02 | App 升级后，若种子题库版本更高，执行增量合并（§9.4） | P0 |
| FR-DATA-03 | 导入题包 JSON（通过 SAF 选择文件）：先校验格式，再预览（新增 N 题、冲突 M 题），然后确认 | P0 |
| FR-DATA-04 | 导入时如有 ID 冲突，弹窗选择"全部跳过"或"全部覆盖"（覆盖只更新题目内容，不动做题记录） | P0 |
| FR-DATA-05 | 导出题包：全部 / 按分类 / 仅用户自建题，格式符合 §8 的 Schema | P0 |
| FR-DATA-06 | 全量备份：导出单个 JSON 文件 `godrill-backup-yyyyMMdd-HHmm.json`，包含所有题目、分类、标签、作答记录、复习状态、错题、收藏、笔记、AI 评分历史、非敏感设置；**不包含 API Key** | P0 |
| FR-DATA-07 | 恢复备份：**整体覆盖**当前数据。恢复前自动把当前数据备份到 App 私有目录（保留最近 3 份），可在"备份与恢复"页找回 | P0 |
| FR-DATA-08 | 备份文件包含 `backupFormatVersion`；导入时校验版本，若版本不兼容则拒绝导入并给出提示 | P0 |

### 5.11 设置（SETTINGS）

| 编号 | 需求 | 优先级 |
|---|---|---|
| FR-SET-01 | 主题：跟随系统 / 浅色 / 深色 | P0 |
| FR-SET-02 | Material You 动态取色开关（仅 Android 12+ 显示） | P0 |
| FR-SET-03 | 题目字号：小 / 中 / 大 | P0 |
| FR-SET-04 | 每组题量、每日复习上限 | P0 |
| FR-SET-05 | AI 配置（§5.8） | P0 |
| FR-SET-06 | 每日复习提醒开关与提醒时间 | P0 |
| FR-SET-07 | 关于页：版本号、GitHub 地址、开源许可证（代码与题库）、第三方库许可证列表 | P0 |

### 5.12 复习提醒（REMIND）

| 编号 | 需求 | 优先级 |
|---|---|---|
| FR-REM-01 | 默认关闭；打开时在 Android 13+ 申请 `POST_NOTIFICATIONS` 权限，若被拒绝则开关回退为关闭，并说明原因 | P0 |
| FR-REM-02 | 用 WorkManager 每天在设定时间（默认 20:00）附近检查待复习数，大于 0 时发通知"今天有 N 道题待复习" | P0 |
| FR-REM-03 | 点击通知直接进入每日复习 | P0 |
| FR-REM-04 | 当天已完成全部复习则不发通知 | P1 |

### 5.13 首次启动

- 不做引导页，直接进入首页（同时在后台完成种子题库导入，导入期间显示加载状态）。
- 各列表的空状态给出引导文案和跳转按钮，例如："还没开始刷题，去题库看看 →"。

---

## 6. 页面结构与线框图

### 6.1 导航结构

```
底部导航（4 个 Tab）
├── 首页 Home
├── 题库 Bank
│   ├── 分类题目列表
│   ├── 随机刷筛选
│   └── 搜索
├── 本子 Notebook
│   ├── 错题本
│   ├── 收藏
│   └── 我的笔记
└── 我的 Me
    ├── 统计详情
    ├── AI 配置
    ├── 备份与恢复
    ├── 题库导入导出
    ├── 已隐藏题目
    ├── 设置
    └── 关于与开源许可

全局二级页面
├── 答题页 Practice
├── 练习小结 Summary
├── 题目详情 QuestionDetail
├── 题目编辑 QuestionEditor
├── 笔记编辑 NoteEditor
└── AI 评分结果 AiGrading
```

### 6.2 首页

```
┌──────────────────────────────┐
│ GoDrill                      │
├──────────────────────────────┤
│ ┌──────────────────────────┐ │
│ │ 今日待复习  23 题          │ │
│ │ 已复习 12 / 上限 100       │ │
│ │        [ 开始复习 ]        │ │
│ └──────────────────────────┘ │
│ ┌──────────────────────────┐ │
│ │ 继续练习：Redis · 随机     │ │
│ │ 进度 4 / 10      [继续]   │ │
│ └──────────────────────────┘ │
│ 🔥 连续打卡 7 天               │
│ ┌──────────────────────────┐ │
│ │ ▢▢▣▣▢▣▣▣▢▣▣▣▣▣ ...       │ │  ← 热力图
│ └──────────────────────────┘ │
│ 快捷入口                       │
│ [随机刷] [错题重练] [收藏练习]  │
├──────────────────────────────┤
│  首页    题库    本子    我的   │
└──────────────────────────────┘
```

### 6.3 题库

```
┌──────────────────────────────┐
│ 题库              🔍   ＋      │
├──────────────────────────────┤
│ [ 随机刷（筛选） ]              │
│ ▼ Go 语言基础        48/120   │
│   ├ 切片与数组  ████░░  12/20 │
│   ├ map         ██░░░░   6/18 │
│   └ ...                      │
│ ▶ Go 并发            20/80    │
│ ▶ MySQL              35/90    │
│ ▶ Redis              10/60    │
│ ...                          │
└──────────────────────────────┘
```

### 6.4 答题页（客观题，提交后）

```
┌──────────────────────────────┐
│ ←  Go 语言基础 · 3/10   ☆  📝 │
├──────────────────────────────┤
│ [代码阅读] [中等]              │
│ 以下代码（Go 1.22+）输出什么？  │
│ ┌──────────────────────────┐ │
│ │ for i := 0; i < 3; i++ { │ │
│ │   defer func() {         │ │
│ │     fmt.Print(i) }()     │ │
│ │ }                        │ │
│ └──────────────────────────┘ │
│  ○ A. 012                    │
│  ✔ B. 210        ← 正确答案   │
│  ✘ C. 333        ← 你的选择   │
│  ○ D. 222                    │
├──────────────────────────────┤
│ 解析：Go 1.22 起循环变量每次... │
│ 我的笔记：……                   │
├──────────────────────────────┤
│   [上一题]           [下一题]  │
└──────────────────────────────┘
```

### 6.5 答题页（主观题，查看答案后）

```
┌──────────────────────────────┐
│ ←  Redis · 5/10        ☆  📝  │
├──────────────────────────────┤
│ [问答] [中等]                  │
│ 缓存穿透、击穿、雪崩分别是什么？ │
│ 如何解决？                      │
│ ┌ 我的作答 ─────────────────┐ │
│ │ 穿透是查询不存在的数据……    │ │
│ └──────────────────────────┘ │
│ ── 参考答案 ──                 │
│ ……                            │
│ ── 要点 ──                     │
│ • 布隆过滤器 / 缓存空值         │
│ • 互斥锁 / 逻辑过期             │
│ • 过期时间加随机值 / 多级缓存    │
├──────────────────────────────┤
│ 自评：[忘了][模糊][记得][很熟]  │
│           [ ✨ AI 评分 ]        │
└──────────────────────────────┘
```

### 6.6 AI 评分结果

```
┌──────────────────────────────┐
│ ←  AI 评分                     │
├──────────────────────────────┤
│        72 / 100               │
│ ✔ 命中要点                      │
│   • 布隆过滤器                  │
│   • 过期时间加随机值             │
│ ✘ 遗漏要点                      │
│   • 热点 key 互斥锁重建          │
│ ⚠ 错误表述                      │
│   • "击穿是大量 key 同时过期"…   │
│ 💡 改进建议                      │
│   ……                          │
│ 📄 参考表述                      │
│   ……                          │
│ 模型：deepseek-chat · 12-08 21:30│
└──────────────────────────────┘
```

### 6.7 我的

```
┌──────────────────────────────┐
│ 我的                           │
├──────────────────────────────┤
│ 已做 186 / 312 · 正确率 78%    │
│ 分类掌握度                      │
│ Go 基础  ███████░░░            │
│ Go 并发  ████░░░░░░            │
│ ...           [查看详情 >]      │
├──────────────────────────────┤
│ AI 配置                    >   │
│ 备份与恢复                 >   │
│ 题库导入导出               >   │
│ 已隐藏题目                 >   │
│ 设置                       >   │
│ 关于与开源许可             >   │
└──────────────────────────────┘
```

---

## 7. 数据模型

### 7.1 ER 图

```mermaid
erDiagram
    CATEGORY ||--o{ CATEGORY : "父子"
    CATEGORY ||--o{ QUESTION : "包含"
    QUESTION ||--o{ QUESTION_TAG : "标记"
    TAG ||--o{ QUESTION_TAG : "标记"
    QUESTION ||--o{ ATTEMPT : "作答记录"
    PRACTICE_SESSION ||--o{ ATTEMPT : "产生"
    QUESTION ||--o| REVIEW_STATE : "复习状态"
    QUESTION ||--o| WRONG_BOOK : "错题"
    QUESTION ||--o| FAVORITE : "收藏"
    QUESTION ||--o| NOTE : "笔记"
    QUESTION ||--o{ AI_GRADING : "AI 评分"
```

### 7.2 表结构（Room Entity）

> 时间统一存储为 epoch 毫秒（`Long`）；"逻辑日"存储为 epoch day（`Long`，按 §9.5 计算）。JSON 列通过 kotlinx.serialization 的 TypeConverter 转换。

**category**

| 字段 | 类型 | 说明 |
|---|---|---|
| id | TEXT PK | 内置如 `redis`、`redis-cache`；用户新建用 UUID |
| parent_id | TEXT NULL | 为空表示一级分类 |
| name | TEXT | 名称 |
| sort_order | INTEGER | 排序 |
| source | TEXT | `BUILTIN` / `USER` |
| is_modified | INTEGER | 用户是否修改过内置分类（改名或调整排序后置 1），种子升级时跳过 |

**question**

| 字段 | 类型 | 说明 |
|---|---|---|
| id | TEXT PK | 内置如 `redis-0012`；用户新建用 UUID |
| type | TEXT | §4.2 题型编码 |
| category_id | TEXT FK | 二级分类（或一级分类） |
| difficulty | INTEGER | 1 / 2 / 3 |
| stem | TEXT | 题干（Markdown） |
| options | TEXT NULL | JSON：`[{"key":"A","text":"..."}]`，客观题使用 |
| answer | TEXT NULL | JSON：选择题为 `["A","C"]`，判断题为 `true/false` |
| reference_answer | TEXT NULL | 主观题参考答案（Markdown） |
| key_points | TEXT NULL | JSON 字符串数组，主观题评分要点 |
| explanation | TEXT NULL | 解析（Markdown） |
| sort_order | INTEGER | 分类内排序 |
| source | TEXT | `BUILTIN` / `USER` / `AI` |
| content_version | INTEGER | 内置题的内容版本号，用于增量合并 |
| is_modified | INTEGER | 用户是否编辑过内置题 |
| is_hidden | INTEGER | 软删除标记 |
| created_at / updated_at | INTEGER | 时间戳 |

索引：`category_id`、`type`、`is_hidden`。

**tag** / **question_tag**

| 表 | 字段 |
|---|---|
| tag | id INTEGER PK AUTOINCREMENT, name TEXT UNIQUE |
| question_tag | question_id TEXT, tag_id INTEGER，联合主键 |

**attempt**（作答记录）

| 字段 | 类型 | 说明 |
|---|---|---|
| id | INTEGER PK AUTOINCREMENT | |
| question_id | TEXT FK | |
| session_id | TEXT NULL | 所属练习会话 |
| user_answer | TEXT NULL | JSON（选择）或文本（主观） |
| is_correct | INTEGER NULL | 客观题 0/1，主观题为空 |
| choice_result | TEXT NULL | 多选题：`CORRECT` / `MISSED`（少选）/ `WRONG`（错选） |
| self_rating | INTEGER | SM-2 质量分 1 / 3 / 4 / 5 |
| duration_ms | INTEGER | 作答用时 |
| logical_day | INTEGER | 逻辑日（用于打卡与热力图） |
| answered_at | INTEGER | |

索引：`question_id`、`logical_day`。

**review_state**

| 字段 | 类型 | 说明 |
|---|---|---|
| question_id | TEXT PK FK | |
| repetitions | INTEGER | 连续成功次数 n |
| ease_factor | REAL | EF，初始 2.5，下限 1.3 |
| interval_days | INTEGER | 当前间隔 I |
| due_day | INTEGER | 下次到期的逻辑日 |
| lapses | INTEGER | 遗忘次数 |
| last_reviewed_at | INTEGER | |

索引：`due_day`。

**wrong_book**

| 字段 | 类型 | 说明 |
|---|---|---|
| question_id | TEXT PK FK | |
| wrong_count | INTEGER | 累计错误次数 |
| consecutive_correct | INTEGER | 连续答对次数（≥3 时移出） |
| last_wrong_at | INTEGER | |
| added_at | INTEGER | |

**favorite**：question_id TEXT PK、created_at INTEGER。

**note**：question_id TEXT PK、content TEXT（Markdown）、updated_at INTEGER。

**practice_session**

| 字段 | 类型 | 说明 |
|---|---|---|
| id | TEXT PK | UUID |
| mode | TEXT | `SEQUENTIAL` / `RANDOM` / `WRONG_BOOK` / `FAVORITE` / `DAILY_REVIEW` / `SINGLE` |
| filter | TEXT | JSON：筛选条件 |
| question_ids | TEXT | JSON：本组题目 ID 列表（开始时固定） |
| current_index | INTEGER | 当前进度 |
| status | TEXT | `IN_PROGRESS` / `FINISHED` / `ABANDONED` |
| started_at / finished_at | INTEGER | |

**ai_grading**

| 字段 | 类型 | 说明 |
|---|---|---|
| id | INTEGER PK AUTOINCREMENT | |
| question_id | TEXT FK | |
| attempt_id | INTEGER NULL FK | 对应的作答记录 |
| user_answer | TEXT | 提交评分的作答内容 |
| score | INTEGER | 0–100 |
| result | TEXT | JSON：完整结构化结果（§10.3） |
| model | TEXT | 使用的模型名 |
| created_at | INTEGER | |

### 7.3 DataStore（Preferences）

| Key | 说明 | 默认值 |
|---|---|---|
| `theme_mode` | SYSTEM / LIGHT / DARK | SYSTEM |
| `dynamic_color` | 动态取色 | true |
| `font_scale` | SMALL / MEDIUM / LARGE | MEDIUM |
| `session_size` | 每组题量 | 10 |
| `daily_review_limit` | 每日复习上限 | 100 |
| `reminder_enabled` / `reminder_time` | 复习提醒 | false / 20:00 |
| `seed_version` | 已导入的种子题库版本 | 0 |
| `search_history` | 最近搜索 | 空 |
| `ai_base_url` / `ai_model` | AI 配置 | 空 |
| `ai_api_key_encrypted` | Keystore 加密后的 Key（Base64，含 IV） | 空 |

> AI 配置单独存放在 `ai_prefs` DataStore 文件中，并在 `data_extraction_rules.xml` / `backup_rules.xml` 中排除。原因：Keystore 密钥无法跨设备恢复，备份过去的密文没有意义。

---

## 8. 题库 JSON 格式

用于：种子题库（`assets/seed/bank.json`）、题包导入导出、外部 AI 批量生成题目。

### 8.1 JSON Schema

```json
{
  "$schema": "https://json-schema.org/draft/2020-12/schema",
  "$id": "https://github.com/yourname/GoDrill/schema/question-bank.schema.json",
  "title": "GoDrill Question Bank",
  "type": "object",
  "required": ["schemaVersion", "questions"],
  "properties": {
    "schemaVersion": { "const": 1 },
    "bankVersion": { "type": "integer", "minimum": 1, "description": "仅种子题库使用，用于触发增量合并" },
    "name": { "type": "string" },
    "description": { "type": "string" },
    "categories": {
      "type": "array",
      "items": {
        "type": "object",
        "required": ["id", "name"],
        "properties": {
          "id": { "type": "string", "pattern": "^[a-z0-9][a-z0-9-]*$" },
          "parentId": { "type": ["string", "null"] },
          "name": { "type": "string", "minLength": 1 },
          "sortOrder": { "type": "integer" }
        }
      }
    },
    "questions": {
      "type": "array",
      "items": { "$ref": "#/$defs/question" }
    }
  },
  "$defs": {
    "option": {
      "type": "object",
      "required": ["key", "text"],
      "properties": {
        "key": { "type": "string", "pattern": "^[A-H]$" },
        "text": { "type": "string", "minLength": 1 }
      }
    },
    "question": {
      "type": "object",
      "required": ["id", "type", "categoryId", "difficulty", "stem"],
      "properties": {
        "id": { "type": "string", "minLength": 1 },
        "type": { "enum": ["SINGLE_CHOICE", "MULTI_CHOICE", "TRUE_FALSE", "CODE_READING", "SHORT_ANSWER", "SCENARIO"] },
        "categoryId": { "type": "string" },
        "difficulty": { "enum": [1, 2, 3] },
        "tags": { "type": "array", "items": { "type": "string" } },
        "stem": { "type": "string", "minLength": 1, "description": "Markdown" },
        "options": { "type": "array", "items": { "$ref": "#/$defs/option" }, "minItems": 2 },
        "answerMode": {
          "enum": ["SINGLE", "MULTI"],
          "description": "仅 CODE_READING 使用，决定作答控件与判分方式；其他题型忽略此字段"
        },
        "answer": {
          "oneOf": [
            { "type": "array", "items": { "type": "string" }, "minItems": 1 },
            { "type": "boolean" }
          ]
        },
        "referenceAnswer": { "type": "string", "description": "Markdown，主观题必填" },
        "keyPoints": { "type": "array", "items": { "type": "string" } },
        "explanation": { "type": "string", "description": "Markdown" },
        "sortOrder": { "type": "integer" },
        "contentVersion": { "type": "integer", "minimum": 1, "default": 1 }
      },
      "allOf": [
        {
          "if": { "properties": { "type": { "enum": ["SINGLE_CHOICE", "MULTI_CHOICE", "CODE_READING"] } } },
          "then": { "required": ["options", "answer"], "properties": { "answer": { "type": "array" } } }
        },
        {
          "if": { "properties": { "type": { "const": "SINGLE_CHOICE" } } },
          "then": { "properties": { "answer": { "maxItems": 1 } } }
        },
        {
          "if": { "properties": { "type": { "const": "TRUE_FALSE" } } },
          "then": { "required": ["answer"], "properties": { "answer": { "type": "boolean" } } }
        },
        {
          "if": { "properties": { "type": { "enum": ["SHORT_ANSWER", "SCENARIO"] } } },
          "then": { "required": ["referenceAnswer", "keyPoints"] }
        },
        {
          "if": { "properties": { "type": { "const": "CODE_READING" } } },
          "then": {
            "required": ["answerMode"],
            "properties": { "answerMode": { "enum": ["SINGLE", "MULTI"] } }
          }
        },
        {
          "if": { "properties": { "type": { "const": "CODE_READING" }, "answerMode": { "const": "SINGLE" } } },
          "then": { "properties": { "answer": { "maxItems": 1 } } }
        }
      ]
    }
  }
}
```

JSON Schema 只能表达"结构"约束，**语义约束**在导入器、题目编辑器保存、判分三处共用同一份 `QuestionValidator` 实现，不能各写一套：

| # | 校验规则 | 适用题型 |
|---|---|---|
| S1 | `options` 至少 2 项，`key` 不得重复，`text` 不为空 | 选择题类 |
| S2 | `answer` 中的每个 key 都必须在 `options` 中存在 | 选择题类 |
| S3 | `answer` 不得为空，且不得有重复项 | 选择题类 |
| S4 | `answerMode = SINGLE` 时 `answer` 恰好 1 项；`answerMode = MULTI` 时允许多项（**只有 1 项也合法**） | CODE_READING |
| S5 | `answer` 恰好 1 项（单选的语义由题型决定，无需 answerMode） | SINGLE_CHOICE |
| S6 | `answer` 为布尔值，且不携带 `options` / `answerMode` | TRUE_FALSE |
| S7 | `referenceAnswer` 非空；`keyPoints` 至少 1 项且每项非空 | SHORT_ANSWER / SCENARIO |
| S8 | 不得携带与题型无关的字段（如主观题带 `options`、判断题带 `answerMode`） | 全部 |
| S9 | `categoryId` 必须存在（在本文件的 `categories` 中，或已在数据库中） | 全部 |
| S10 | 同一文件内题目 ID、分类 ID 不重复 | 全部 |

校验失败时，列出具体题目 ID、违反的规则编号与原因；**整个文件一条都不导入**（不做部分导入，避免用户不清楚哪些进了库）。

> **代码阅读题的作答方式以 `answerMode` 为准，不从 `answer` 的长度推断。** 推理长度的做法会把"多选形式的题恰好只有 1 个正确答案"误判为单选；反之，作者写错答案数量也无法被发现。编辑器在新增 REQUIRED 代码阅读题时**强制选择**"单选 / 多选"。
>
> Schema 中的 `if/then` 只能约束 `answerMode` 与答案数量的组合，S2/S3/S6/S8 这类"跨字段引用"必须在代码中校验（JSON Schema Draft 2020-12 无法表达"每个 key 都在另一个数组里"）。

### 8.2 示例

````json
{
  "schemaVersion": 1,
  "bankVersion": 1,
  "name": "GoDrill 内置题库",
  "categories": [
    { "id": "go-basic", "parentId": null, "name": "Go 语言基础", "sortOrder": 1 },
    { "id": "go-basic-defer", "parentId": "go-basic", "name": "defer/panic/recover", "sortOrder": 9 },
    { "id": "go-runtime", "parentId": null, "name": "Go 运行时", "sortOrder": 3 },
    { "id": "go-runtime-gmp", "parentId": "go-runtime", "name": "GMP 调度", "sortOrder": 1 },
    { "id": "redis", "parentId": null, "name": "Redis", "sortOrder": 7 },
    { "id": "redis-cache", "parentId": "redis", "name": "缓存问题", "sortOrder": 5 },
    { "id": "design", "parentId": null, "name": "系统设计 / 场景题", "sortOrder": 13 },
    { "id": "design-seckill", "parentId": "design", "name": "秒杀", "sortOrder": 1 }
  ],
  "questions": [
    {
      "id": "go-basic-0101",
      "type": "CODE_READING",
      "categoryId": "go-basic-defer",
      "difficulty": 2,
      "tags": ["高频", "易错"],
      "stem": "以下代码在 **Go 1.22+** 中输出什么？\n\n```go\nfunc main() {\n    for i := 0; i < 3; i++ {\n        defer func() { fmt.Print(i) }()\n    }\n}\n```",
      "options": [
        { "key": "A", "text": "012" },
        { "key": "B", "text": "210" },
        { "key": "C", "text": "333" },
        { "key": "D", "text": "222" }
      ],
      "answerMode": "SINGLE",
      "answer": ["B"],
      "explanation": "Go 1.22 起，`for` 循环变量每次迭代都是新变量，闭包分别捕获 0、1、2；defer 按 LIFO 执行，所以输出 `210`。Go 1.21 及之前所有闭包共享同一个 `i`，输出 `333`。",
      "contentVersion": 1
    },
    {
      "id": "go-runtime-0001",
      "type": "SINGLE_CHOICE",
      "categoryId": "go-runtime-gmp",
      "difficulty": 1,
      "tags": ["高频"],
      "stem": "GMP 模型中，P 的数量默认由什么决定？",
      "options": [
        { "key": "A", "text": "当前 goroutine 数量" },
        { "key": "B", "text": "GOMAXPROCS，默认等于可用 CPU 核数" },
        { "key": "C", "text": "固定为 256" },
        { "key": "D", "text": "当前操作系统线程数" }
      ],
      "answer": ["B"],
      "explanation": "P 的数量由 `GOMAXPROCS` 决定，默认值为可用逻辑 CPU 数（Go 1.25 起在容器中还会考虑 cgroup CPU 限制）。"
    },
    {
      "id": "redis-0012",
      "type": "SHORT_ANSWER",
      "categoryId": "redis-cache",
      "difficulty": 2,
      "tags": ["高频"],
      "stem": "缓存穿透、缓存击穿、缓存雪崩分别是什么？各自如何解决？",
      "referenceAnswer": "- **穿透**：查询数据库中也不存在的数据，请求每次都打到 DB。解决：布隆过滤器、缓存空值（短 TTL）、参数校验。\n- **击穿**：某个热点 key 过期瞬间，大量并发请求打到 DB。解决：互斥锁重建缓存（如 singleflight）、逻辑过期、热点 key 不过期。\n- **雪崩**：大量 key 同时过期或 Redis 宕机。解决：过期时间加随机值、多级缓存、Redis 高可用、限流降级。",
      "keyPoints": [
        "穿透：不存在的数据；布隆过滤器或缓存空值",
        "击穿：单个热点 key 过期；互斥锁 / singleflight 或逻辑过期",
        "雪崩：大量 key 同时失效或缓存宕机；随机 TTL、高可用、限流降级"
      ]
    },
    {
      "id": "design-0001",
      "type": "SCENARIO",
      "categoryId": "design-seckill",
      "difficulty": 3,
      "tags": ["系统设计"],
      "stem": "设计一个电商秒杀系统，要求防止超卖、抗住瞬时高并发。请说明整体架构与关键设计点。",
      "referenceAnswer": "……（Markdown 长文）",
      "keyPoints": [
        "流量削峰：前端限流、验证码、MQ 异步下单",
        "库存扣减：Redis 预扣（Lua 原子操作），DB 最终扣减用乐观锁",
        "防重复下单：用户 + 商品维度幂等",
        "热点隔离与降级、限流熔断",
        "订单超时未支付回补库存"
      ]
    }
  ]
}
````

---

## 9. 核心算法与规则

### 9.1 SM-2 调度

输入：质量分 `q ∈ {1, 3, 4, 5}`（客观题答对 4、答错 1；主观题自评 忘了 1 / 模糊 3 / 记得 4 / 很熟 5）。

```
若 q < 3（失败）:
    n = 0
    I = 1
    lapses += 1
否则（成功）:
    n += 1
    若 n == 1:  I = 1
    若 n == 2:  I = 6
    若 n >= 3:  I = round(I × EF)
EF = max(1.3, EF + (0.1 − (5 − q) × (0.08 + (5 − q) × 0.02)))
due_day = today_logical_day + I
```

- 新进入复习队列的题：`n = 0, EF = 2.5, I = 0`，然后立即应用本次作答的 q。
- 同一逻辑日内同一题多次作答：**只有当天第一次作答更新 SM-2 状态**，之后的作答只写入 attempt 记录（防止同一天刷多遍把间隔拉得过长）。错题本计数不受此限制。
- 实现为纯函数 `Sm2Scheduler.schedule(state, quality, today): ReviewState`，通过 `ReviewScheduler` 接口注入，便于将来换成 FSRS。

### 9.2 每日复习队列

```
remaining = daily_review_limit − 今日已在"每日复习"模式下复习的题数
队列 = review_state 中 due_day <= today 且题目未隐藏的题
       按 due_day 升序，再按 ease_factor 升序（越难越靠前）
       取前 remaining 条
```

每日复习按"组"进行（每组大小 = `session_size`），一组结束后可以继续下一组，直到队列为空。

### 9.3 判分与错题本规则

| 题型 | 判分 |
|---|---|
| 单选 / 判断 / `answerMode = SINGLE` 的代码阅读 | 用户答案 == 标准答案 |
| 多选 / `answerMode = MULTI` 的代码阅读 | 集合相等 → `CORRECT`；用户答案是标准答案的真子集 → `MISSED`（少选，判错）；含错误选项 → `WRONG`（错选，判错） |

错题本（仅客观题）：
- 答错：不在错题本则加入（`wrong_count = 1`）；已在则 `wrong_count += 1`，并将 `consecutive_correct` 归零。
- 答对且在错题本中：`consecutive_correct += 1`，达到 3 时移出。
- 判分器实现为纯函数 `AnswerJudge.judge(question, userAnswer): JudgeResult`。

### 9.4 种子题库增量合并

触发条件：`assets` 中种子题库的 `bankVersion` > DataStore 中的 `seed_version`。在单个 Room 事务中执行：

```
对种子中的每个分类 c:
    不存在                              → 插入（source = BUILTIN）
    存在且 source == USER              → 跳过（不改用户新建的分类）
    存在且 source == BUILTIN 且 is_modified → 跳过（保留用户改名与排序）
    存在且 source == BUILTIN            → 更新名称与排序

对种子中的每道题 s:
    本地不存在            → 插入（source = BUILTIN）
    本地 is_modified      → 跳过（保留用户修改）
    s.contentVersion > 本地 content_version → 更新内容字段（保留 is_hidden）
    其他                  → 跳过

本地存在、但种子中已不存在的内置题 → 保留，不删除
完成后 seed_version = bankVersion
```

> 合并时**永远不修改**作答记录、复习状态、错题本、收藏、笔记、AI 评分。

### 9.5 逻辑日

"一天"以本地时间凌晨 4:00 为分界：4:00 之前的时刻归入前一个自然日。

```
logicalDay(instant, zone):
    ldt = instant.atZone(zone).toLocalDateTime()
    若 ldt.toLocalTime() < 04:00 → ldt.toLocalDate().minusDays(1)
    否则                          → ldt.toLocalDate()
    返回 toEpochDay()
```

注意不要写成"`instant − 4h` 再取本地日期"：那在有夏令时的时区会把换算建立在错误的本地上时刻上，而且可读性差。先转本地时间、再判断是否早于 4 点，语义与实现一致，测试也只需要固定 `zone` 参数。

时区规则：

1. `attempt.logical_day` 在**作答时**用当时的系统时区计算并**持久化**，之后不因用户更换时区而重算（历史数据保持不变）。
2. "今天"（用于到期判断、打卡、今日已复习）每次都用**当前系统时区**的 `logicalDay(now)` 计算。用户跨时区后，今天可能"回退"到前一天，此时当天到期的题会按新的今天重新判定，属于可接受的取舍。
3. 计算函数接收 `ZoneId` 参数，测试中固定传入不同时区（含使用夏令时的时区）验证。

用于：到期判断、打卡、热力图、"今日已复习"计数。

### 9.6 掌握度定义

| 状态 | 条件 |
|---|---|
| 未学 | 没有 `review_state` 记录 |
| 学习中 | 有 `review_state`，且 `interval_days < 21` |
| 已掌握 | `interval_days >= 21` |

分类进度 = 各状态题数 / 分类下未隐藏题目总数。

### 9.7 打卡

- 当日（逻辑日）有至少 1 条 attempt 即为打卡。
- 连续打卡天数：从今天（今天未打卡则从昨天）往前数，直到遇到第一个没有作答记录的日子。
- 热力图颜色按当日作答数分 5 档：0、1–5、6–15、16–30、>30。

### 9.8 题目删除与级联规则

| 删除类型 | 行为 |
|---|---|
| 内置题（`source = BUILTIN`） | `is_hidden = 1`。保留 attempt、review_state、wrong_book、favorite、note、ai_grading 全部历史记录，只从列表与练习中排除。可在"已隐藏题目"中恢复。种子升级时若该题仍存在，保持隐藏状态 |
| 用户自建题（`source = USER`） | 真删除。在一个 Room 事务内依次删除：`question_tag`、`attempt`、`review_state`、`wrong_book`、`favorite`、`note`、`ai_grading`，最后删除 `question` 本身 |

`attempt` 没有设置外键级联，因此删除必须在 UseCase 中显式执行，以保证事务原子性，并避免误伤内置题的软删除路径。

**练习会话中的残留引用**：`practice_session.question_ids` 是 JSON 数组，不是数据库外键，删除题目后无法自动清理。规则：

1. 会话在**加载和推进时**按 ID 查询题目，**此时即过滤掉已删除或已隐藏的题目**（加载层兜底，不依赖清理时序）。
2. 用户自建题被删除时，同时把所有 `IN_PROGRESS` 会话的 `question_ids` 中的该 ID 移除，并修正 `current_index`。
3. 若删除的是当前正在作答的题：该题从会话中移除，界面自动跳到下一个仍在的题；若已无题可答，会话标记为 `FINISHED`，小结页显示"题目已删除，本次练习提前结束"。
4. 若当前没有进行中的会话，则无需处理。

---

## 10. AI 评分设计

### 10.1 请求

```
POST {baseUrl}/chat/completions
Authorization: Bearer {apiKey}
Content-Type: application/json

{
  "model": "{model}",
  "temperature": 0.2,
  "response_format": { "type": "json_object" },
  "messages": [
    { "role": "system", "content": "<系统提示词>" },
    { "role": "user",   "content": "<用户提示词>" }
  ]
}
```

- 部分服务商不支持 `response_format`：如果返回 400 且错误信息涉及该字段，自动去掉该字段重试一次，并在本地记住该 Base URL 不支持此参数。
- 超时：连接 15s，整体 60s。
- Base URL 规范化：去掉末尾的 `/`；用户填写时给出示例，如 `https://api.deepseek.com/v1`。

### 10.2 提示词模板

**系统提示词：**

```
你是一名资深的 Go 后端技术面试官，负责评估候选人对面试题的回答。
评分原则：
1. 以"参考答案"和"评分要点"为主要依据，候选人用不同表述说出同样的意思也算命中。
2. 候选人说出的正确内容即使超出参考答案，也不扣分；技术上错误的表述需要指出。
3. 分数 0-100：要点覆盖度占 70%，表述准确性占 20%，条理与深度占 10%。
4. 只输出一个 JSON 对象，不要输出任何其他内容。JSON 格式如下：
{
  "score": 整数 0-100,
  "hitPoints": ["命中的要点", ...],
  "missedPoints": ["遗漏的要点", ...],
  "mistakes": ["错误或不准确的表述，以及正确说法", ...],
  "suggestions": "改进建议，一段话",
  "modelAnswer": "一段简洁的、适合面试时口述的参考表述"
}
```

**用户提示词：**

```
【题型】{问答题|场景设计题}
【题目】
{stem}
【参考答案】
{referenceAnswer}
【评分要点】
{keyPoints 逐行列出}
【候选人回答】
{userAnswer}
```

### 10.3 响应解析

1. 取 `choices[0].message.content`。
2. 尝试直接解析为 JSON；失败时提取第一个 `{` 到最后一个 `}` 之间的内容再解析（兼容模型包裹了 ```json 代码块的情况）。
3. 校验字段：`score` 不在 0–100 范围内时截断；缺失的数组字段按空数组处理；`score` 缺失则视为解析失败。
4. 用 kotlinx.serialization 解析，`ignoreUnknownKeys = true`。

### 10.4 前置条件与交互

- "AI 评分"按钮只在**已配置 AI** 且**作答内容非空**时显示。
- 点击后显示加载状态（可取消）；成功后跳转到评分结果页，并写入 `ai_grading`。
- 作答内容超过 4000 字时提示截断。

### 10.5 错误处理

| 情况 | 提示 |
|---|---|
| 未配置 | "请先在 我的 → AI 配置 中填写接口信息" |
| 401 / 403 | "API Key 无效或没有权限" |
| 402 | "账户余额不足" |
| 404 | "接口地址或模型名错误，请检查 Base URL 和模型名" |
| 429 | "请求过于频繁或额度用尽，请稍后再试" |
| 5xx | "AI 服务暂时不可用（HTTP xxx）" |
| 超时 / 无网络 | "网络超时或不可用，请检查网络" |
| 响应解析失败 | "AI 返回的格式无法解析，可重试或更换模型"（附"查看原始响应"） |

### 10.6 "测试连接"

发送一条最小请求（`max_tokens: 5`，内容为 "ping"），按 §10.5 规则展示结果，成功时显示"连接成功（用时 xxx ms）"。

---

## 11. 技术架构

### 11.1 技术选型

| 方面 | 选型 | 备注 |
|---|---|---|
| 语言 | Kotlin | AGP 9 内置 Kotlin 支持 |
| UI | Jetpack Compose + Material 3 | 动态取色 |
| 架构 | MVVM + 单向数据流（UiState + Event） | ViewModel 通过 `StateFlow` 暴露状态 |
| 模块化 | 单 Gradle 模块，按功能分包，内部分 data / domain / ui 三层 | |
| 依赖注入 | Hilt（KSP） | |
| 导航 | Navigation 3 | 底部导航，每个 Tab 有独立的返回栈 |
| 数据库 | Room（KSP） | 使用 schema 导出与 AutoMigration |
| 设置存储 | DataStore Preferences | |
| 加密 | Android Keystore（AES/GCM/NoPadding） | 用于加密 API Key |
| 网络 | OkHttp + kotlinx.serialization | 只调用一个 AI 接口 |
| 序列化 | kotlinx.serialization | 题库 JSON、备份、TypeConverter |
| Markdown | mikepenz/multiplatform-markdown-renderer（m3 + 代码高亮模块） | |
| 后台任务 | WorkManager | 复习提醒 |
| 异步 | Coroutines + Flow | |
| 图表 | Compose Canvas 自绘 | |
| 测试 | JUnit4、kotlinx-coroutines-test、Turbine、Room testing、Compose UI Test | |

> 依赖版本以实施时的最新稳定版为准。模板中 `core-ktx 1.10.1`、`lifecycle 2.6.1`、`activity-compose 1.8.0` 偏旧，需要升级。

### 11.2 分层架构

```mermaid
flowchart TB
    subgraph UI["UI 层（Compose）"]
        Screen["Screen 组件"] --> VM["ViewModel<br/>StateFlow&lt;UiState&gt;"]
    end
    subgraph Domain["Domain 层（纯 Kotlin）"]
        UC["UseCase<br/>SubmitAnswer / BuildReviewQueue ..."]
        Algo["Sm2Scheduler / AnswerJudge<br/>LogicalDay / SeedMerger"]
    end
    subgraph Data["Data 层"]
        Repo["Repository"]
        Room[("Room")]
        DS[("DataStore")]
        AI["OpenAiCompatClient<br/>(OkHttp)"]
        Assets["assets/seed"]
        KS["KeystoreCipher"]
    end
    VM --> UC
    UC --> Algo
    UC --> Repo
    Repo --> Room
    Repo --> DS
    Repo --> AI
    Repo --> Assets
    DS --> KS
```

### 11.3 包结构

```
com.godrill.app
├── GoDrillApplication.kt        # @HiltAndroidApp，触发种子题库检查
├── MainActivity.kt
├── navigation/                  # Navigation 3 路由定义、底部导航
├── core/
│   ├── database/                # GoDrillDatabase、entity/、dao/、converter/
│   ├── datastore/               # SettingsDataSource、AiConfigDataSource
│   ├── security/                # KeystoreCipher
│   ├── network/                 # OpenAiCompatClient、DTO、错误映射
│   ├── designsystem/            # 主题、通用组件、MarkdownText、Heatmap
│   ├── time/                    # LogicalDayProvider（可注入 Clock，方便测试）
│   └── di/                      # Hilt Module
├── domain/
│   ├── model/                   # Question、QuestionType、ReviewState、JudgeResult ...
│   ├── review/                  # ReviewScheduler 接口、Sm2Scheduler
│   ├── judge/                   # AnswerJudge
│   └── usecase/                 # SubmitAnswerUseCase 等
├── data/
│   ├── repository/              # QuestionRepository、PracticeRepository、StatsRepository ...
│   ├── seed/                    # SeedLoader、SeedMerger
│   ├── bank/                    # BankImporter、BankExporter、BankValidator
│   └── backup/                  # BackupManager
└── feature/
    ├── home/
    ├── bank/
    ├── practice/                # 答题页、小结页
    ├── notebook/                # 错题、收藏、笔记
    ├── question/                # 详情、编辑
    ├── search/
    ├── aigrading/
    ├── stats/
    ├── settings/                # 设置、AI 配置、备份、导入导出、关于
    └── reminder/                # ReminderWorker、通知
```

每个 feature 包含 `XxxScreen.kt`、`XxxViewModel.kt`、`XxxUiState.kt`。

### 11.4 关键流程：提交答案

```mermaid
sequenceDiagram
    participant UI as PracticeScreen
    participant VM as PracticeViewModel
    participant UC as SubmitAnswerUseCase
    participant J as AnswerJudge
    participant S as ReviewScheduler
    participant DB as Room（事务）
    UI->>VM: onSubmit(answer)
    VM->>UC: invoke(question, answer, selfRating?)
    UC->>J: judge()（仅客观题）
    UC->>S: schedule(state, quality, today)（当天首次作答才执行）
    UC->>DB: 插入 attempt + 更新 review_state + 更新 wrong_book + 更新 session 进度
    DB-->>UC: ok
    UC-->>VM: SubmitResult
    VM-->>UI: UiState（显示对错 / 解析）
```

### 11.5 权限

| 权限 | 用途 |
|---|---|
| `INTERNET` | AI 评分（唯一联网场景） |
| `POST_NOTIFICATIONS` | Android 13+ 复习提醒（运行时申请） |

文件读写全部通过 SAF（`ActivityResultContracts.OpenDocument` / `CreateDocument`），无需存储权限。

---

## 12. 非功能需求

| 编号 | 类别 | 要求 |
|---|---|---|
| NFR-01 | 性能 | 冷启动到首页可交互 ≤ 1.5s（中端机，非首次启动） |
| NFR-02 | 性能 | 首次启动导入 300 题 ≤ 2s，期间显示加载状态 |
| NFR-03 | 性能 | 题目列表、搜索结果滚动流畅，无明显掉帧；搜索响应 ≤ 300ms（2000 题规模） |
| NFR-04 | 性能 | 长代码块的 Markdown 渲染不卡顿；必要时在后台线程预解析 |
| NFR-05 | 离线 | 除 AI 评分外，所有功能完全离线可用 |
| NFR-06 | 安全 | API Key 仅以 Keystore 加密形式存储，不写日志，不进备份文件，不进系统云备份 |
| NFR-07 | 隐私 | 不接入任何统计、广告、崩溃上报 SDK；除用户配置的 AI 接口外不发起任何网络请求 |
| NFR-08 | 可靠性 | 作答提交、合并、恢复都在数据库事务中完成；恢复失败时回滚并保留原数据 |
| NFR-09 | 兼容性 | Android 8.0（API 26）到最新版本；适配手势导航与 edge-to-edge |
| NFR-10 | 可访问性 | 图标按钮提供 contentDescription；支持系统字体缩放；对错状态除颜色外还有图标区分 |
| NFR-11 | 包体积 | Release APK ≤ 15MB（开启 R8） |
| NFR-12 | 可维护性 | Room schema 导出到 `app/schemas/` 并纳入版本控制；数据库升级必须提供 Migration |
| NFR-13 | 语言 | v1.0 仅中文，所有文案放在 `strings.xml`，为 i18n 预留 |

---

## 13. 测试策略

| 层级 | 范围 | 工具 |
|---|---|---|
| 单元测试（必须） | `Sm2Scheduler`（各质量分、EF 下限、间隔增长）、`AnswerJudge`（单选 / 多选的少选与错选 / 判断 / CODE_READING 两种 answerMode）、错题本规则、`LogicalDay`（3:59 / 4:00 边界、跨时区、夏令时地区）、`SeedMerger`（新增、新题目更新、用户改过的题目跳过、用户改过的分类跳过、已隐藏题目保持隐藏样本）、`QuestionValidator`（S1–S10 每条规则的正反例）、`BankValidator`（各类非法输入）、`BackupManager`（导出再导入后数据一致）、AI 响应解析（正常 JSON、代码块包裹、缺字段、越界分数）、错误码映射 | JUnit4、coroutines-test、Turbine |
| 数据库测试 | DAO 查询（复习队列、搜索 LIKE、统计聚合）、Migration 测试 | Room testing（instrumented） |
| UI 测试 | 答题主流程：开始练习 → 客观题提交 → 主观题自评 → 小结 | Compose UI Test |
| 网络测试 | `OpenAiCompatClient` 的请求格式与错误映射 | OkHttp MockWebServer |

时间相关逻辑通过注入 `Clock` 实现可测试性。

---

## 14. 开源相关

| 项目 | 约定 |
|---|---|
| 代码许可证 | Apache-2.0（`LICENSE`） |
| 题库内容许可证 | CC BY-SA 4.0（`assets/seed/LICENSE` 及 README 中说明） |
| 仓库必备文件 | `README.md`（功能介绍、截图、下载、构建方式）、`CONTRIBUTING.md`（代码贡献规范 + 题目贡献规范）、`docs/`（本文档、题库 JSON Schema） |
| 题目贡献规范 | 必须原创或来源授权兼容；按 §8 Schema 编写；PR 中通过 CI 脚本校验 Schema 与 ID 唯一性 |
| 敏感信息 | 仓库中不得出现任何 API Key；`local.properties`、签名文件已在 `.gitignore` 中 |
| 发布 | GitHub Releases 发布签名 APK；后续可考虑 F-Droid（不含专有依赖，满足其要求） |
| CI（建议） | GitHub Actions：构建、单元测试、lint、题库 Schema 校验 |

> 当前工程目录还不是 git 仓库，开源前需要 `git init` 并补齐上述文件。

---

## 15. 风险与待定事项

| # | 风险 / 事项 | 影响 | 应对 |
|---|---|---|---|
| R1 | 题库内容生产工作量大，质量参差 | 核心价值 | 先保证每个分类 20 道高质量题；AI 辅助生成 + 人工逐题审核；鼓励社区贡献 |
| R2 | 不同服务商对 OpenAI 协议兼容度不一，JSON 输出不稳定 | AI 评分可用性 | `response_format` 降级重试；宽松解析；提供"查看原始响应" |
| R3 | AGP 9 内置 Kotlin 与 KSP / Hilt / Room 插件的兼容性 | 工程搭建 | 实施第一步先搭建依赖并跑通空工程；如有问题锁定兼容的版本组合 |
| R4 | Markdown 渲染库在长代码块、表格场景下的性能与样式 | 阅读体验 | 早期用真实题目做原型验证；必要时自定义代码块组件 |
| R5 | 题目版权（网络整理的题目） | 开源合规 | 只收录原创或兼容授权的内容；在贡献规范中明确要求 |
| R6 | Go 版本差异导致题目答案过时（如 1.22 循环变量语义） | 内容准确性 | 题干中注明 Go 版本；通过 `contentVersion` 机制更新 |
| R7 | WorkManager 提醒时间不精确（Doze 模式） | 提醒体验 | 可接受 ±15 分钟误差，不申请精确闹钟权限 |

---

## 附录 A：文档自行约定的默认值

以下细节在需求讨论中没有单独确认，由本文档按常见做法设定，实施前可以调整：

| 项 | 约定 | 所在章节 |
|---|---|---|
| 代码阅读题的作答形式 | 以选择题形式作答，单选 / 多选由必填字段 `answerMode` 显式指定 | §4.2、§8.1 |
| 未完成练习 | 同一时间只保留**一个**进行中的会话；开始新练习时提示放弃旧会话 | §5.2 |
| 顺序刷的进度 | 不单独记录顺序进度，靠"只做未做过的题"实现续刷 | §5.2 |
| 同一天重复作答 | 只有当天第一次作答更新 SM-2 状态 | §9.1 |
| 复习队列排序 | 按到期日升序，再按 EF 升序 | §9.2 |
| 掌握度阈值 | 复习间隔 ≥ 21 天算"已掌握" | §9.6 |
| 热力图范围与分档 | 近 6 个月，5 档 | §5.9、§9.7 |
| 提醒默认时间 | 20:00 | §5.12 |
| 备份格式 | 单个 JSON 文件，保留最近 3 份自动备份 | §5.10 |
| AI 请求参数 | temperature 0.2，超时 60s，作答长度上限 4000 字 | §10 |
| 分类删除 | 分类下有题目时不能删除 | §5.1 |
| 用户自建题删除 | 真删除，一个事务内容级联删除全部关联记录，并清理进行中会话的题目引用 | §5.6、§9.8 |
| 内置分类被用户改名或排序 | 标记为已修改，种子升级不覆盖；提供"恢复默认" | §5.1、§7.2、§9.4 |

---

## 附录 B：需求决策记录

| # | 问题 | 决策 |
|---|---|---|
| Q1 | 目标用户 | 主要自用，开源发布到 GitHub |
| Q2 | "面试"的形态 | 面试题库（看题、回忆、看答案）；AI 模拟面试后续再考虑 |
| Q3 | 题型 | 单选、多选、判断、问答、代码阅读、场景设计；不做在线编程题。知识领域覆盖数据库与中间件 |
| Q4 | 题目来源 | 内置种子题库 + AI 辅助生成后审核 + App 内增删改 |
| Q5 | 后端 | 纯离线，不需要服务端 |
| Q6 | AI | 接入，用户自备 Key，模型可配置 |
| Q7 | 技术栈 | Kotlin + Compose + Material 3，minSdk 26 |
| Q8 | 知识领域 | 14 个一级分类 + 二级分类；难度三档；自由标签；分类以数据形式存储 |
| Q9 | 刷题模式 | 分类顺序、随机筛选、错题重练、收藏练习、每日复习、搜索；模拟考试放到后续版本 |
| Q10 | 错题 / 收藏 / 笔记 | 客观题答错自动进错题本，连续答对 3 次移出；任意题可收藏、写笔记 |
| Q11 | 间隔重复 | 先用 SM-2，所有题型纳入，自评四档 |
| Q12 | 主观题流程 | 看题 → 可选作答 → 看答案 → 自评 → 可选 AI 评分 |
| Q13 | AI 范围 | v1.0 只做 AI 评分；仅 OpenAI 兼容协议 |
| Q14 | 题目数据格式 | Markdown + 代码高亮；种子 JSON 增量合并；题包导入导出 |
| Q15 | 统计 | 正确率、掌握度、打卡、热力图，轻量实现 |
| Q16 | 备份 | 通过 SAF 导出 / 导入完整备份文件 |
| Q17 | 开源 | 代码 Apache-2.0，题库 CC BY-SA 4.0，Keystore 存 Key，仅中文 |
| Q18 | 名称与包名 | GoDrill，`com.godrill.app` |
| Q19 | 导航 | 首页 / 题库 / 本子 / 我的 四个 Tab |
| Q20 | 练习规则 | 即时反馈，每组默认 10 题，保存进度，组后小结 |
| Q21 | 多选判分 | 全对才算对，区分少选与错选 |
| Q22 | SM-2 细节 | 首次作答后进队列，每日上限 100，4 点为日界，质量分 1/3/4/5 |
| Q23 | 题目编辑 | 表单 + Markdown 预览；内置题可改，不被升级覆盖；内置题软删除 |
| Q24 | AI 评分细节 | JSON 输出、非流式、60s 超时、保存历史、不影响 SM-2、提示词内置 |
| Q25 | 主题 | 深浅色、动态取色、代码高亮随主题、字号三档 |
| Q26 | 技术选型 | 单模块、Hilt、Navigation 3、Room、DataStore、Keystore、OkHttp、mikepenz Markdown 渲染库、Canvas 自绘图表 |
| Q27 | 测试 | 核心逻辑单元测试 + DAO 测试 + 主流程 UI 测试 |
| Q28 | 分期 | v1.0 / v1.x / v2.0，见 §3 |
| Q29 | 种子题库 | 每个分类 ≥ 20 题，共约 300 题，客观 / 问答 / 场景 = 6 / 3 / 1 |
| Q30 | 文档 | `docs/requirements-design.md`，正文中文 |
| Q31 | 复习提醒 | 做，默认关闭 |
| Q32 | 恢复策略 | 整体覆盖，恢复前自动备份当前数据 |
| Q33 | 搜索 | SQL LIKE |
| Q34 | ID 与导入冲突 | 内置题用稳定字符串 ID，用户题用 UUID；冲突时选择全部跳过或全部覆盖 |
| Q35 | 首次启动 | 不做引导页，空状态给出引导 |
| Q36 | 外部评审修订（2026-12-08） | 分类增加 `is_modified` 防覆盖并支持"恢复默认"；明确自建题级联删除与进行中会话的清理规则（§9.8）；逻辑日改为先转本地时间再判断 4 点分界并明确时区规则（§9.5）；代码阅读题改用显式 `answerMode` 字段（§8.1） |

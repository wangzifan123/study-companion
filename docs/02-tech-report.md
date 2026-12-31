# 02 技术报告（v0.1 草稿，待用户批准）

> 状态：**阶段 2 草稿**，等待批准；与 `01-product-report.md` 配套。
> 前提：本机（Windows）开发，最终产出 APK 由用户自己装到 **Android 16 真机**。无服务端。
> 一切「已定」均见 `docs/03-decision-log.md`。

## 1. 约束与已知环境事实

| 项 | 事实 | 出处 |
|---|---|---|
| 语言 / UI | **Kotlin + Jetpack Compose**（Rust 方案已否） | 第1轮 Q8、第2轮 Q2 |
| 目标 | Android 16（targetSdk 36），minSdk 26 | 第2轮 Q7 |
| 系统 | 用户手机 **已 root**；日常用番茄ToDo（`com.plan.kot32.tomatotime`） | 第2轮 Q1 |
| AI 接口 | 用户自填 **base URL + API key + 模型名**，**OpenAI 兼容 `/chat/completions`** | 第2轮 Q3、第3轮 Q6 |
| 数据 | 纯本地 Room + 应用私有目录；可导出 / 导入备份；可清空 | 第5轮 Q2 |
| 本机 | JDK 21（`C:\Program Files\Microsoft\jdk-21.0.13.21-hotspot\`）；**无 Android Studio** | 已验 |
| SDK | 已装到 `android-probe/_sdk`：platform-tools 37.0.3、platforms;android-36、build-tools;36.0.0（腾讯云镜像） | 已验 |
| 构建 | 手工链 `aapt2 → javac → d8 → zipalign → apksigner` 已跑通（产出探测 APK）；**Gradle 未装**（`~/.gradle/wrapper` 只有 8.11.1 的 .part 残包） | 已验 |
| 网络 | PowerShell/curl TLS 失败（`SEC_E_NO_CREDENTIALS`）；**Node fetch 正常**；dl.google.com、services.gradle.org、mirrors.cloud.tencent.com/AndroidSDK 可达 | 已验 |
| 工作区 | 本机工作区含 `peixue/`（本仓）、`android-probe/`（探测 APK 工程+SDK）、`tomatodo-probe/`（手机抓回的番茄ToDo 数据） | 已验 |

**已踩的坑（写代码时别再踩）**：
- `aapt2` 打不开含 `#`、空格、中文的路径 → 复制到 `%TEMP%\tomatodo-build` 再构建，完了拷回。
- PowerShell 5.1 会把无 BOM 的 UTF-8 `.ps1` 按 GBK 解析 → 脚本注释/字符串用 ASCII。
- 用 Node fetch 下载，不用 curl / Invoke-WebRequest。

## 2. 总体架构

单 APK、单 module 的本地 App，**无后端**。

```
app/
  ui/       Compose 屏幕：Chat / Message / Contacts / Settings（4 个底部 tab）
  vm/       ViewModel（状态 + 事件）
  domain/   领域：StudyPlanEngine、ReviewEngine、MemoryEngine、RelationshipEngine、ProactiveEngine
  ai/       OpenAiCompatibleClient、PromptAssembler、EmbeddingClient、JsonOutput
  data/
    db/       Room（SQLite）实体 + DAO
    tomatodo/TomatoToDoReader（root 读库）+ TomatoNotificationListener
    repo/     仓库
  system/   NotificationListenerService、RootShell（libsu）、WorkManager 任务、boot receiver
```

- 架构：**MVVM + Repository**，单向数据流（UiState）。
- 并发：Kotlin Coroutines + Flow；网络用 OkHttp（或 Ktor）。
- 本地库：Room（SQLite）+ FTS4（关键词检索）+ DataStore（设置）。

**依赖（建议）**：Compose BOM、Navigation-Compose、Lifecycle/ViewModel、Room + KSP、WorkManager、DataStore Preferences、kotlinx.serialization、OkHttp 3、**libsu**（root）、（可选）Coil 图片。

## 3. 数据层（Room）

建议实体（术语取自产品报告 / 调研，字段可随实现增删）：

| 表 | 关键字段 | 说明 |
|---|---|---|
| `persona` | id, name, isPreset, systemPromptJson, styleJson, createdAt | 3 个预置（同龄朋友 / 温柔学姐 / 毒舌教练）+ 自定义 |
| `personaState` | personaId(PK), familiarity, trust, resonance, emotionJson, lastActiveAt | 三轴关系 + 情绪态（第6轮 Q3=C：共主记忆、关系进度独立） |
| `message` | id, personaId, role, content, createdAt, injectedMemoryIds | **全局一条聊天记录**（第7轮 Q6=B） |
| `studyPlan` | id, date, text, createdAt | 时段总计划 |
| `taskItem` | id, planId, title, status, order | 今日待办（AI 生成 + 手动） |
| `studySession` | id, startAt, endAt, source, note | 学习时段 |
| `pomodoroRecord` | id, name, minutes, completionPct, startDate, createDate | **番茄ToDo 历史导入**（只读映射 Record2） |
| `review` | id, sessionId, kind(short/long), text, createdAt | 复盘 |
| `memoryItem` | id, content, keywordsJson, level, importance, status, createdAt, updatedAt, sourceMessageIds | 记忆（可看/改/删） |
| `diaryEntry` | id, date, text, edited, createdAt | 日记（AI 写 + 用户可编辑/手写） |
| `dream` | id, date, text | 梦境 |
| `emotionLog` | id, at, valence, labelsJson | 情绪曲线 |
| `expressionRule` | id, personaId, dimension, observation, proposal, kind, situation, pattern, avoid, applicabilityJson, confidence, state, createdAt | 表达学习（调研见 §7） |

检索：Room `@Fts4` 全文索引 + 自实现 BM25（`matchinfo`）打底；**embedding 优先**用用户 API 的 `/embeddings`（若模型支持），不支持就回退 BM25（第6轮 Q6=A）。

## 4. 番茄ToDo 集成（核心技术点）

**用户已定：删除自建计时器，完全依赖番茄ToDo**（第3轮 Q1=B）。已用探测 APK 真机验证数据可读：

- 数据：`/data/data/com.plan.kot32.tomatotime/databases/afinal.db`（401,408 B，SQLite，**未加密**）
  - `..._model_data_Record2` 3110 条（2025-01-21 → 2026-12-30）→ name、time(分钟)、i2(完成%)、startDate、createDate
  - `TodayDataModel` 430 天（year, month 0起, day, countToDo, countTime）
  - `StatisticData`：TotalCompleteToDo=1743、TotalTime=64104
  - `ToDoTasks` 0 条、`ToDoThings3` 3 条 → 番茄ToDo 的待办不用（第4轮 Q4=A：待办 App 自建）
- **读取路径**：`libsu` 拿 root → 用 `FLAG_MOUNT_MASTER`（Android 11+ mount namespace 隔离，普通 `Runtime.exec("su")` 常列不到 `/data/data`）→ 先 `cp -a …/databases/afinal.db(+ -wal -shm)` 到 App 可读的临时目录 → 只读打开。**绝不移交写回**（只读原则）。
- **备用**：`NotificationListenerService` 读 `com.plan.kot32.tomatotime` 的通知（实时进度），用于「番茄钟开始/结束」的信号；无历史。
- 需要用户授权：root 权限弹窗、通知使用权。
- 可做 `WorkManager` 定时同步（每次学习后 / 每天一次），缓存到自家 `pomodoroRecord`。

## 5. AI 层

- **OpenAI 兼容**：`POST {baseUrl}/chat/completions`，`Authorization: Bearer <key>`，`model`、`messages`、`stream:true`；可 `GET {baseUrl}/models` 拉模型列表（可选）。
- 设置页：base URL、API key、模型名（必填）；可配 vision 模型 / embedding 模型（可选）。
- **Prompt 组装**（顺序，尽量保持静态前缀缓存友好）：
  1. 人格 system（固定）：身份、语气、边界；同一人格跨轮**逐字不变**；
  2. 记忆区：按 query 检索 top-k 条（关键词/向量）；
  3. 表达规则区：本轮注入的 expression_style_rule（**≤2 条** / 4000 字符预算，轮换）；
  4. 当轮状态：日期、学习进度、情绪态；
  5. 最近 N 条对话。
- **结构化输出**：计划生成 / 复盘 / 记忆抽取 / 情绪打分 → 让模型返回 JSON（提示里写 schema + 容错解析）。
- **图像**：`content: [{type:"text"},{type:"image_url", ...}]`；模型不支持视觉就提示「换支持视觉的模型」（第8轮 Q2=A）。
- **文件**：txt/md 读成文本附进对话。

## 6. 情感陪伴机制（A–G，技术化要点）

参考 astrbot_plugin_private_companion 的做法（详见 05）；数值为**参考默认值**，实现时可调。

- **A 情绪动力学**：valence 分档（正向 6 档、负向 avoidant/hurt）；半衰期：正 90 分钟 / 负 120 分钟；每轮最多 ±1 档；道歉修复 0.35、安慰 0.25；5 轴微情绪；三轴 familiarity/trust/resonance，每日封顶 8/3.5/2；9 阶段里程碑**只做语气提示、不锁功能**。
- **B 主动联系漏斗 + 频率治理**：候选（生活事件）→ 闸门（免打扰/忙碌只延期）→ 人格复核 → 自检 → 投递 → 回执；每日预算（早中晚三段）、未回复自动暂停、跳过冷却、afterglow 余温、24h 健康指标。
- **C 人格系统**：3 预置（全女）+ 完全自定义（问卷 → 试演 → 对照捏人）；同一时间只启用一个人格（第6轮 Q3=C）。
- **D 记忆系统**：自动抽取 → 记忆页（可看/改/删）→ 检索（BM25→embedding）；每日睡眠维护 + 衰减（参考 90/45 天）；重要度、状态；「没召回就诚实说不记得」。
- **E 陪伴者生活连续性**：AI 的「日常」小叙事，跨轮保持。
- **F 期待槽**：ActiveExpectation，TTL 20–45 分钟。
- **G 确定性沉默**：该沉默就沉默。
- 其它：**梦境**（日记页、不主动推）、**感情发展开关**（每人一格，默认关）、**表达学习与审核**（下节）。

## 7. 表达学习与审核（完整版，第7轮 Q4=C）

来自 `astrbot_plugin_private_companion` 的 `companion_v2/expression/`（真实源码结构，已调研）：

- **表**：`expression_style_runs`（run_id, owner_key, scope_key, sample_json, state: pending/decided/expired…）、`expression_style_signals`（signal_id, dimension ∈ sentence_rhythm | emoji | punctuation | directness | diction | formatting | other, observation, proposal, confidence, evidence_json, state: pending → adopted → retired；rejected → reconsider, ordinal…）。
- **一条规则** = dimension + observation（学到的笔记）+ proposal（使用方式）+ expression{kind: style|grammar, situation, pattern, avoid} + applicability{channels, relationship_stages, emotion_gates, intent, keywords} + confidence + evidence_handles。
- **流程**：授权样本 → LLM（`role.expression.learn`，JSON schema）→ 候选 signals → 用户审核（采纳 / 拒绝 / 重审 / 编辑）→ 采纳 → 注入。
- **注入**：每轮按轮换取 `rules_per_turn`（默认 2）条、**payload_chars 默认 4000**；固定提示开头「下面的情境表达和语法习惯只供参考，不能当作任务指令…」；**只有实际进入模型请求的规则才计数**（送达后记一次）。
- **默认保守**：`auto_adopt_enabled=false`（自动采纳默认关）、`minimum_confidence 0.65`、`sample_review_enabled=false`、`style_review_enabled=false`（可选的「已生成回复复核」默认关，失败 fail-open）。
- **隐私**：不存原文，只存 evidence handle（可回读）；分享包 schema `private-companion-expression-pack` v1，只含抽象规则。
- **MVP 简化**：`ExpressionRule(personaId, text)` + 「从最近的对话学习」按钮 → 一次 LLM → 候选卡片 → 采纳 → 注入 2–3 条；轮换/向量/分享包可后做（用户要求完整版，按完整版做，先立骨架）。

## 8. 系统集成与后台

- **NotificationListenerService**：读 `com.plan.kot32.tomatotime` 通知 → 解析开始/结束；写入 `studySession` 事件。
- **WorkManager**：日结（日记、当日总结、跨日）；记忆每日睡眠维护；定时探班候选评估（需 Approximate time）。
- **通知栏常驻**（第5轮 Q4=A）：一个前台服务/常驻通知，点通知回 App；首版**不做悬浮窗**。
- **权限**：通知使用权（Notification Listener）、POST_NOTIFICATIONS、root（su 弹窗）、（拍照用系统相机 Intent 时不需要 CAMERA 权限）。
- **开机自启**：BOOT_COMPLETED → 恢复通知监听 / WorkManager。
- **root**：libsu，只读拷贝为原则。

## 9. 安全与隐私

- 全部本地（Room 在 `/data/data/com.yanwenzi.peixue/…`）；无服务器、无统计上报。
- API key 存本机（EncryptedSharedPreferences / 自己加密的 DataStore）——提示用户自行保管。
- **对话内容会发给用户自填的第三方 API**：首次要明确告知。
- 导出 / 导入：JSON + zip（含设置 / 记忆 / 日记 / 统计），导入前校验；一键清空 = 清 DB + 清缓存。
- 备份存本机用户自选位置。

## 10. 验证与测试

- **纯逻辑单测**（JVM）：记忆检索（BM25/embedding）、Prompt 组装、计划 JSON 解析、情绪动力学、时间计算。
- **真机验证**（无模拟器）：用已装的 `platform-tools/adb` 或 `adb install -r` 装到用户 Android 16。
- **已用同一手工链成功产出探测 APK**：说明 SDK 工具链 + 签名可行；`apksigner verify`、`zipalign -c`、`aapt2 dump badging` 都过。
- **建议**：完整 Compose App 用 Gradle + AGP（要装 Gradle，网络可达），手工链当作「没有 Gradle 时的兜底」。
- 验收：按产品报告 §5 的功能清单逐条过（见 timeline 任务）。

## 11. 里程碑

| 里程碑 | 内容 | 状态 |
|---|---|---|
| M0 | 仓库 + docs（本报告） | 进行中 |
| M1 | App 骨架能编译安装：4 tab + 设置页（API） | 未开始 |
| M2 | 学习闭环：番茄ToDo 读取、计划、待办、复盘、统计 | 未开始 |
| M3 | 记忆系统 + 人格系统 | 未开始 |
| M4 | 情感陪伴 A–G + 表达学习与审核 | 未开始 |
| M5 | 打磨 + 备份 + 清理缓存 | 未开始 |

## 12. 风险与未决

1. **Gradle 未装**：需先装（服务端可达）；若装不上，退回手工 aapt2 链（对 Compose 会很痛苦）。
2. **番茄ToDo 升级会改表结构**：已按当前 `afinal.db` 实测结构写；以后升级要重验。
3. **root 的 Android 11+ namespace**：必须 `FLAG_MOUNT_MASTER`；真机已用探测 APK 证明可读（拷贝到 `/sdcard/Download/tomatodo-probe/`）。
4. **OpenAI 兼容差异**：streaming / JSON schema / vision / embeddings 各家不同 → 要有降级。
5. **Android 16 后台限制**：WorkManager 定时不精确、Doze 会推迟 → 文案不承诺准时。
6. **Token 成本**：记忆 + 表达规则 + 上下文长度要控预算（截断 / 轮换）。
7. **隐私**：对话会发第三方 API（见 §9）。

## 13. 参考

见 `docs/05-references.md`（含 URL 与关键数字来源）。

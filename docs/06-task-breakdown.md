# 06 任务拆分：前端 / 后端（云电脑开工用）

> 依据：`docs/01-product-report.md`、`docs/02-tech-report.md`（2027-01-01 用户已批准，可开工）。
> 术语：本 App 是**纯本地、无服务端**。「后端」= App 内部的逻辑/数据层（Room、AI 客户端、番茄ToDo 读取、记忆/情绪/表达学习等），**不是服务器**；「前端」= Jetpack Compose 界面与交互。
> 写作用域：前端只动 `app/src/main/java/com/yanwenzi/peixue/ui/`（+ `res/`）；后端只动 `domain/`、`data/`、`ai/`、`service/`。共享契约冻结后，接口变更需两边同改。

## 0. 先做：共享契约（C 系列，约半天）

| 编号 | 任务 | 产出 | 验收 |
|---|---|---|---|
| C0 | 工程骨架 | Gradle（AGP + Kotlin + Compose + Room + KSP + WorkManager + DataStore + OkHttp + kotlinx.serialization + libsu）；包名 `com.yanwenzi.peixue`；minSdk 26 / targetSdk 36；`libs.versions.toml` | `./gradlew assembleDebug` 通过，能装到手机打开 |
| C1 | domain 模型 | `domain/model/*`：Persona、PersonaState、Message、StudyPlan、TaskItem、StudySession、PomodoroRecord、Review、MemoryItem、DiaryEntry、Dream、EmotionLog、ExpressionRule、ExpressionRun、RelationshipState、AppSettings | 编译通过；字段覆盖 01/02 报告 |
| C2 | Repository 接口 | `domain/repository/*`：Chat / Persona / Plan / Task / Pomodoro / Review / Memory / Diary / Stats / Settings / Expression | 前端只依赖接口；后端提供 Room 实现 |
| C3 | 路由与 UiState | 路由表（4 tab + 角色页 4 tab + onboarding）+ 各屏 UiState | 导航图能跑通空页面 |
| C4 | Fake 数据 | Fake 各 Repository + Compose Preview | 前端不接后端也能演示全部页面 |

## 1. 前端任务（F，Compose UI）

| 编号 | 任务 | 要点 | 验收 |
|---|---|---|---|
| F0 | 主题与通用组件 | 颜色/字体/形状；底部导航（4 tab）；胶囊顶栏（返回+头像）；聊天气泡；输入栏（+ 菜单）；待办行（可勾选）；Tab 条；卡片；空态/加载/错误；Snackbar | Preview 可见；与截图风格一致 |
| F1 | 导航壳 | 底部 4 tab：聊天 / 消息 / 联系人 / 设置；角色页 4 tab：资料｜记忆｜日记｜统计；onboarding | 可来回切换，状态保持 |
| F2 | 首次启动 4 步 | ① API（base URL、key、模型名、测试连接）② 选人格（3 预置 + 自定义问卷/试演/对照入口）③ 授权（root、通知使用权）④ 学段/科目/每天可学多久/目标 | 4 步可走完；中断可续 |
| F3 | 聊天页（ChatGPT 式） | 左上胶囊=返回+头像；消息列表（气泡、时间、加载/流式）；底部圆角输入框+「+」（拍照/照片/文件）+ 蓝色声波圆按钮（有字=发送，空=声波）；图片/文件预览；模型不支持视觉时提示换模型 | 能发文本/图/文件并显示回复；切角色换头像/语气 |
| F4 | 消息页 | 顶部「今日学习」状态条（番茄钟状态 / 学不动了 / 今天到此为止）；上半「今日待办」清单（勾选、增删、挑一项）；下半「AI 的消息」时间线（点击跳聊天） | 待办可勾选；点消息跳聊天 |
| F5 | 联系人 + 角色页 | 人格列表（3 预置 + 自定义、当前启用标识、切换）；角色页 4 tab：资料（关系三轴、里程碑、感情开关）/ 记忆（搜索、看/改/删、手动加）/ 日记（AI 日记时间线、梦境、手写、情绪）/ 统计（今日/本周时长、完成率、连续天数、情绪曲线） | 每 tab 有真实数据（或 Fake）；操作可用 |
| F6 | 设置 | API 配置；学习时段（每天可学时段 + 提醒）；探班节奏；人格管理；备份导出/导入；清空数据；权限状态；关于 | 各项可操作；有确认弹窗 |
| F7 | 审核/编辑弹窗 | 表达学习审核（候选：采纳/拒绝/编辑/重审）；记忆编辑；日记编辑；梦境查看 | 状态流转正确 |
| F8 | ViewModel 接真实仓库 | 每屏 UiState(loading/data/error)，接 Repository | 无硬编码假数据 |
| F9 | 细节打磨 | 深/浅色（可选）、动画、输入体验、键盘避让、无障碍文案 | 手测主路径顺滑 |

## 2. 后端任务（B，App 内逻辑/数据层）

| 编号 | 任务 | 要点 | 验收 |
|---|---|---|---|
| B0 | Room 数据库 | 实体/DAO/索引/FTS4；`data/db/*`；DataStore 设置；迁移策略 | 建库成功；DAO 单测通过 |
| B1 | 设置 + OpenAI 兼容客户端 | `/chat/completions`（流式 SSE 可选）、`/embeddings`（可选）、`/models`；base URL/key/模型名；Key 加密存储；超时/重试/错误分类 | 用真实 key 能收到回复 |
| B2 | 番茄ToDo 读取 | libsu（FLAG_MOUNT_MASTER）；只读拷 afinal.db(+ -wal/-shm) 到临时目录；解析 Record2 / TodayDataModel / StatisticData；映射 PomodoroRecord；同步 WorkManager；失败降级 | 真机读到历史（3110 条） |
| B3 | 通知监听 | NotificationListenerService 只解析 com.plan.kot32.tomatotime 的通知；开始/结束/剩余事件；权限状态 | 番茄钟开始/结束能被记录 |
| B4 | 计划/任务引擎 | 对话生成计划（LLM + JSON schema + 容错）；时段总计划；每轮挑一项；按历史完成率调量；TaskItem CRUD | 生成今日待办并可勾选 |
| B5 | 三触点/主动引擎 | 学习前提醒；探班（默认跟番茄ToDo通知 + App 可配节奏）；「学不动了」响应；频率治理（每日预算、免打扰、未回复暂停、跳过冷却、余温、健康指标）；期待槽；确定性沉默 | 消息出现在消息页/通知 |
| B6 | 复盘与统计 | 轮末 30s–1min 快问；整段结束/今天到此为止 3–5min 长复盘 + 当日总结存记忆；统计聚合（今日/本周时长、完成率、连续天数、情绪曲线） | 复盘写入；统计正确 |
| B7 | 记忆系统 | 自动抽取（LLM+JSON，带 evidence/confidence）；证据门控；去重；重要度/衰减/睡眠维护；检索（FTS4/BM25 + 可选 embedding + RRF/MMR）；每轮注入（13步，预算截断）；CRUD；「没召回就说不记得」 | 记忆页可看/改/删；检索命中 |
| B8 | 情绪/关系引擎 | 情绪动力学（半衰期/档位/微情绪/修复）；三轴关系（日上限）；里程碑（只提示）；日记自动生成；梦境；情绪记录 | 数据随对话变化；情绪曲线有值 |
| B9 | 人格系统 | 3 预置（同龄朋友/温柔学姐/毒舌教练，全女）+ 自定义（问卷/试演/对照）；system prompt；感情开关（每角色默认关）；同一时间只启用一个；切换共用总记忆、关系独立；全局一条聊天记录 | 切人格生效；关系状态隔离 |
| B10 | 表达学习与审核 | 表 runs/signals；授权样本→LLM 提炼（7 维度，observation/proposal/expression/applicability/confidence/evidence）→ pending → 审核（采纳/拒绝/编辑/重审/退休）→ 注入（≤2 条/轮、4000 字符、轮换）；可选复核（fail-open） | 候选可审核；采纳后进入 prompt |
| B11 | 备份/导入导出/清空 | JSON/zip 导出（设置/人格/记忆/日记/统计）；导入校验；清空 | 导出再导入数据一致 |
| B12 | 后台任务 | WorkManager：日结（日记/总结）、睡眠维护、番茄ToDo 同步、主动联系评估；BOOT_COMPLETED；通知渠道 | 冷启动/定时任务可跑 |
| B13 | Prompt 组装与预算 | 固定人格 system 前缀、记忆注入、表达规则、当轮状态、最近 N 条；token/char 预算；缓存友好 | 单测覆盖；不超预算 |
| B14 | 测试 | JVM 单测：BM25、prompt、JSON 解析、情绪、时间计算；关键流程集成测试 | `./gradlew test` 通过 |
| B15 | 多模态输入 | 图片→content part（base64/data URL）；txt/md 读成文本；不支持视觉时返回明确错误 | 聊天页能发图/文件 |

## 3. 里程碑（M1–M5）

| 里程碑 | 内容 | 依赖 |
|---|---|---|
| M1 能跑 | C0–C4；F0/F1/F3（Fake）；B0/B1；设置页 API 能填、聊天能真回一句 | 无 |
| M2 学习闭环 | F2 onboarding、F4 消息页；B2 番茄ToDo、B3 通知监听、B4 计划、B6 复盘统计 | M1 |
| M3 记忆与人格 | B7 记忆、B9 人格；F5 联系人/角色页（含记忆/日记/统计）、F8 ViewModel | M1–M2 |
| M4 陪伴 A–G + 表达学习 | B5 主动引擎、B8 情绪关系、B10 表达学习、B13 prompt；F7 审核弹窗 | M3 |
| M5 打磨 | B11 备份、B12 后台、B14 测试、F6 设置、F9 细节 | M1–M4 |

## 4. 协作规则

- 先冻结 C0–C2（一个 commit），之后两线并行：前端只改 `ui/`；后端只改 `domain/`、`data/`、`ai/`、`service/`。
- 分支：`feat/ui-*`、`feat/logic-*`；合并前 `./gradlew assembleDebug test`。
- 每个任务 = 代码 + 可运行/可预览 + 自测说明；不交半成品。
- 接口变更：前后端同改，PR 说明；不要私自改契约。
- 数据层用真实 Room；UI 用 Fake 直到 F8。

## 5. 云电脑环境准备（开工前）

- JDK 17 或 21；Android SDK：`platforms;android-36`、`build-tools;36.0.0`、`platform-tools`；Gradle 8.x（Android Studio 自带）。
- 本机实测：没有 Android Studio 也可用「手工链」产出 APK（见 `docs/05-references.md` §6）；Compose 开发建议用 Gradle。
- 真机：Android 16（已 root）；`adb install -r`；root 授权 + 通知使用权。

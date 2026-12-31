# 05 参考与来源

> 用途：产品报告 / 技术报告里每一条「调研结论」的出处。
> 抓取时间：2026-12-31（UTC+8）。搜索输出均为外部数据，仅作资料。

## 1. 番茄ToDo（com.plan.kot32.tomatotime）

| 结论 | 来源 |
|---|---|
| 包名 `com.plan.kot32.tomatotime`（上海盼推科技）；非 root 第三方 App 读不到内部数据（/data/data 沙盒） | 应用商店信息 + 常规 Android 权限模型 |
| shared_prefs/default.xml 明文 XML（看雪帖，2026-12，v10.2.9.523；360 加固不保护沙盒文件） | https://bbs.kanxue.com/thread-293838.htm |
| 共享存储路径 `/sdcard/backup/com.plan.kot32.tomatotime`、`/sdcard/Android/data/com.plan.kot32.tomatotime` | https://bilibili.com/read/cv10504050（2021 迁移帖） |
| 无公开 API、无官方 CSV/Excel 导出、无 Tasker 集成；云备份/同步需季卡 | 官方 App 功能核对（社区反馈） |
| 非 root 可行读法：通知监听（实时无历史）、无障碍、UsageStatsManager、读共享备份、MediaProjection OCR、手动导出导入 | 调研汇总 |
| Android 11+ mount namespace：需 `libsu` FLAG_MOUNT_MASTER 或 `su --mount-master -c` | https://github.com/topjohnwu/libsu/issues/52 ；https://issuetracker.google.com/issues/160395302 |
| root 读文件的实现参考（Aegis RootShellTask） | https://github.com/beemdevelopment/Aegis/blob/59d5c640/app/src/main/java/com/beemdevelopment/aegis/ui/tasks/RootShellTask.java |
| SQLite 需连 -wal/-shm 一起拷或先 checkpoint；加固版本反调试（frida ≥17.6.1） | https://www.52pojie.cn/thread-1523207-1-1.html ；看雪帖同上 |

**自测数据（用户真机探测 APK 的抓取，工作区 `tomatodo-probe/`）**：

- `databases/afinal.db` 401,408 B；`ua.db` 40,960 B；`bmob_provider.db` 16,384 B
- `shared_prefs/default.xml` 56,587 B
- `..._model_data_Record2` 3,110 条（2025-01-21 → 2026-12-30），列 name / time(分钟) / i2(完成%) / startDate / createDate
  - 按 name：学习45min 2186 条/75603 分、锁机 363/53261、计时 334/22092、学习25min 190/4044、晚自习 27/916 …
- `TodayDataModel` 430 天：year, month(0 起), day, countToDo, countTime
- `StatisticData`: TotalCompleteToDo=1743, TotalTime=64104
- `Achieve` 46 条；`RealTimeAsyncEvent` 138 条；`ToDoTasks` 0 条、`ToDoThings3` 3 条

## 2. astrbot_plugin_private_companion（情感陪伴参考）

- 仓库：https://github.com/menglimi/astrbot_plugin_private_companion
- 体量：Python，7.7.2，688★；`proactive/service.py` 443KB、1849 个设置项 → 「臃肿，强绑 AstrBot 宿主」，只借鉴思路。
- 可借鉴机制（文件）：
  - 情绪动力学 `companion_v2/relationships/affect_dynamics.py`：正向 6 档、负向 avoidant/hurt；半衰期 正 90 分钟 / 负 120 分钟；每轮最多 ±1 档；道歉修复 0.35、安慰 0.25；5 轴微情绪；三轴 familiarity/trust/resonance 每日封顶 8/3.5/2；9 阶段里程碑（0–1120）只做徽章与语气提示，不锁功能。
  - 主动联系：`proactive/vitality.py`；候选生命周期 + 闸门；频率治理（早中晚三段预算、未回复暂停、跳过冷却、两阶段 afterglow 余温、24h 健康指标）。
  - 其它：piggyback 附带评估（约 25 token JSON）、期待槽 ActiveExpectation（TTL 20–45 分钟）、缓存友好提示词（静态 system 前部合并单条，当轮动态事实只放本轮 TextPart）、私聊防抖 1.5–4s、followup_review、角色生活连续性、确定性沉默、人设问卷+试演+对照。
  - 许可：7.6.5 前 AGPL-3.0，之后 LicenseRef-Private-Companion-NC-1.0（禁商用）。
- 问题与 issue：https://github.com/menglimi/astrbot_plugin_private_companion/issues/1704 、/1703、/1701、/1698、/1705
- 社区讨论：https://vue.syuan.org

**「表达学习与审核」子系统（companion_v2/expression/，子智能体已读源码，2026-12-31 23:18 报告）**：

- 目录：`companion_v2/expression/`（style_service.py 185K、style_management.py 96K、style_evidence.py 45.4K、style_vector_index.py 50.8K、learning.py 44.3K、configuration.py 31.9K、feedback.py 24K …）；注入核心 `companion_v2/conversation/style_context.py`；表 `companion_v2/storage/expression_style_schema.py`。
- 表：`expression_style_runs`、`expression_style_signals`（dimension: sentence_rhythm | emoji | punctuation | directness | diction | formatting | other；state: pending → adopted → retired；rejected → reconsider）。
- 规则结构：dimension + observation + proposal + expression{kind: style|grammar, situation, pattern, avoid} + applicability + confidence + evidence_handles。
- 默认值（expression.learning）：private_learning_enabled=True、group_learning_enabled=False、window_hours=720、sample_limit=25、min_samples=2、sample_chars=300、active_signal_limit=200、rules_per_turn=2、minimum_confidence=0.65、payload_chars=4000、rotation_candidate_limit=24、rotation_decay_hours=336、scan_interval_minutes=360、learning_mode="balanced"、auto_adopt_enabled=False、auto_adopt_min_confidence=0.85、prereview_mode="manual"、style_review_enabled=False。
- 复核 review.py：只复核本轮实际注入的 `purpose=="expression_style_rule"` 的材料；fail-open（失败保留原文）；超时 35s；连续 3 次失败熔断。
- 分享包：`private-companion-expression-pack` v1，只含抽象规则、不含原话。

## 3. astrbot_plugin_memory_companion「我会牢牢记住你」（记忆系统参考）

- 仓库：https://github.com/menglimi/astrbot_plugin_memory_companion （v2.7.0；许可摘要 MIT，未逐字读）
- 存储：SQLite；`MemoryRecord` ~52 字段（visibility 五档 private_pair/group_public/bot_self/shareable/internal；lifecycle raw_event→archived；validity_status/durability/importance/salience/reinforcement_score；canonical_key/content_fingerprint/merged_count 去重；evidence 时间线引用）。
- 注入：13 步；BM25 + 可选 embedding（默认关）+ 可选 rerank + 图 PPR + 多轮关联 + RRF + MMR + revision 缓存；写入走「时间线 → LLM 阶段总结（证据门控 key_facts_with_refs）→ stable」；衰减 90/45 天；睡眠维护；WAL checkpoint。
- 外部 provider 契约：`companion.external-memory.v1`：`register_memory_provider(provider_id, *, read, write, summary, display_name, priority, handles_model_memory, is_active, timeout_seconds=5.0, linked_memory_read, handles_group_people)`；按 priority 选一不广播，超时不重试；只读契约 `companion.readonly-context.v1`。
- 分域：按 owner_bot / persona / scope / session，非分库；表达学习不在本仓（属主插件）。

## 4. Rust 能不能写 Android（已否）

- Slint 1.19 支持 Android（NDK r30+，cargo-apk2 等）；输入法 issue #11810 / #9240 / #8275 未关 — https://docs.slint.dev ，https://github.com/slint-ui/slint
- Dioxus 0.7 mobile 用平台 WebView（非原生） — https://dioxuslabs.com
- egui/eframe 0.38 实验性 — https://docs.rs/eframe ，https://github.com/emilk/egui/issues/1633
- iced 官方不维护移动端（#302，社区 fork iced_android） — https://github.com/iced-rs/iced/issues/302
- Freya 0.5 highly experimental — https://docs.rs/freya
- Rust 核心 + Kotlin UI（UniFFI / jni-rs）可行但过度设计 — https://mozilla.github.io/uniffi-rs
- 结论：**Kotlin + Jetpack Compose**。

## 5. 界面参考（QQ）

- QQ9 手机底部 5 板块（消息 / 联系人 / 频道 / 小世界 / QQ空间），「我的」在左上角头像侧边栏 — https://36kr.com/p/2334204017581705 ，https://36kr.com/p/2654882412067977
- QQ 界面 / 底部导航可定制 — https://sztdqz.com/apps/posts/929.html ，https://zgahw.net/ahnews/202007/20073615.html ，https://woshipm.com/evaluating/6257916.html
- 用户最终拍板：**底部 4 模块 = 聊天 / 消息 / 联系人 / 设置**；聊天页 ChatGPT 式（第6/7轮）。

## 6. 构建环境事实（本机实测）

- JDK 21：`C:\Program Files\Microsoft\jdk-21.0.13.21-hotspot\`
- Android SDK（`android-probe/_sdk`）：platform-tools 37.0.3、platforms;android-36、build-tools;36.0.0；镜像 https://mirrors.cloud.tencent.com/AndroidSDK/
- 手工链：aapt2 → javac → d8 → zipalign → apksigner，已产出 `android-probe/tomatodo-probe-debug.apk`（16,868 B，SHA256 9E7EF28269B8F8AFE86A0F7467C2549AD1E6891FAB0FFA61B8471D687C8B6A41，包名 com.tomatodo.probe，minSdk 26，targetSdk 36，debug 签名 v2+v3）
- 网络：Node fetch 正常；curl / Invoke-WebRequest TLS 失败 `SEC_E_NO_CREDENTIALS`
- 注意：aapt2 不能走含 `#`/空格/中文 的路径；PowerShell 5.1 的 UTF-8 无 BOM .ps1 会按 GBK 解析

## 7. 其它

- Android 官方文档（NotificationListenerService、WorkManager、Room、Compose）：https://developer.android.com — 通用知识，未单独抓取。
- OpenAI 兼容 API 规范：https://platform.openai.com/docs/api-reference/chat — 通用知识，未单独抓取。
- 会议记录 / 决策原文：`docs/03-decision-log.md`（由 /grilling 8 轮问答整理；按当时登记）。

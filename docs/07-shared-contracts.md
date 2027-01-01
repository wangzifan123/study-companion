# 07 共享契约（C0–C4）

本文件对应 `06-task-breakdown.md` 的共享契约任务。前端只依赖 `domain/model` 与 `domain/repository`，不直接引用 Room、DataStore、OkHttp 或 Fake 实现。

## 冻结范围

- **C0**：单 module Android 工程；包名 `com.yanwenzi.peixue`；minSdk 26、target/compileSdk 36；版本集中在 `gradle/libs.versions.toml`。
- **C1**：领域模型使用 Kotlin 值类型。时间戳使用 `Instant`，自然日使用 `LocalDate`；跨人格共用 `MemoryItem`，关系与情绪状态按 `personaId` 隔离；聊天记录不按人格分表。
- **C2**：11 个 Repository 均以 `Flow` 提供可观察数据，写操作使用 `suspend`；`ChatRepository.sendMessage` 以冷 `Flow<ChatEvent>` 表达流式回复。实现可抛领域异常，由 ViewModel 映射到 UiState。
- **C3**：路由包括首次启动、四个主 tab、角色页四个 tab。各屏 UiState 统一包含 `isLoading` 与 `errorMessage`。
- **C4**：`data/fake` 提供内存实现，App 默认使用 Fake 以便独立演示 UI；Room 实现接入时替换依赖注入入口即可。

## 约定

1. ID 为字符串，由具体仓库实现生成；领域模型不依赖 Android 类型。
2. 番茄ToDo 数据只读，`PomodoroRecord.externalId` 用于导入去重。
3. 表达学习只保存 evidence handle，不保存授权样本原文；每轮最多注入 2 条、总计 4000 字符，且只有实际注入后才调用 `markInjected`。
4. 自动采纳与生成回复复核默认关闭；感情发展按角色开启，默认关闭。
5. 图片以 content URI 引用，txt/md 在输入边界读取成文本；视觉能力由 AI 层检测并返回明确错误。
6. 契约变更必须在 PR 中说明，并同步修改真实仓库、Fake、UiState 与预览。

## 本地验证

```bash
./gradlew assembleDebug testDebugUnitTest
```

预览入口位于 `ui/preview/SharedContractPreviews.kt`；无需 API key、root 或真实数据库。

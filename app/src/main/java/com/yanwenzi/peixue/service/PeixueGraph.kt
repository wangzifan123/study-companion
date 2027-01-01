package com.yanwenzi.peixue.service

import android.content.Context
import com.yanwenzi.peixue.ai.AndroidAttachmentLoader
import com.yanwenzi.peixue.ai.OpenAiCompatibleClient
import com.yanwenzi.peixue.ai.PromptAssembler
import com.yanwenzi.peixue.data.backup.BackupManager
import com.yanwenzi.peixue.data.datastore.AndroidKeystoreCipher
import com.yanwenzi.peixue.data.datastore.SettingsStore
import com.yanwenzi.peixue.data.db.PeixueDatabase
import com.yanwenzi.peixue.data.db.toEntity
import com.yanwenzi.peixue.data.repo.RemoteEmbeddingProvider
import com.yanwenzi.peixue.data.repo.RoomChatRepository
import com.yanwenzi.peixue.data.repo.RoomDiaryRepository
import com.yanwenzi.peixue.data.repo.RoomExpressionRepository
import com.yanwenzi.peixue.data.repo.RoomMemoryRepository
import com.yanwenzi.peixue.data.repo.RoomPersonaRepository
import com.yanwenzi.peixue.data.repo.RoomPlanRepository
import com.yanwenzi.peixue.data.repo.RoomPomodoroRepository
import com.yanwenzi.peixue.data.repo.RoomReviewRepository
import com.yanwenzi.peixue.data.repo.RoomSettingsRepository
import com.yanwenzi.peixue.data.repo.RoomStatsRepository
import com.yanwenzi.peixue.data.repo.RoomTaskRepository
import com.yanwenzi.peixue.data.tomatodo.TomatoToDoReader
import com.yanwenzi.peixue.domain.model.PersonaState
import com.yanwenzi.peixue.domain.persona.PresetPersonas
import com.yanwenzi.peixue.domain.repository.AppRepositories
import java.time.LocalDate

/**
 * Dependency graph for the real backend (replaces FakeAppContainer when the UI is wired to real
 * data). Holds Room, DataStore, AI client, repositories and services.
 */
class PeixueGraph private constructor(private val context: Context) {
    val db: PeixueDatabase = PeixueDatabase.build(context)
    val client: OpenAiCompatibleClient = OpenAiCompatibleClient()
    private val cipher = AndroidKeystoreCipher()
    val settingsStore = SettingsStore(context, cipher)
    val settingsRepository = RoomSettingsRepository(settingsStore, db) { seedPresets() }

    val personaRepository = RoomPersonaRepository(db.personaDao(), settingsRepository)
    val planRepository = RoomPlanRepository(db, db.planDao(), db.taskDao())
    val taskRepository = RoomTaskRepository(db.taskDao())
    val tomatoReader = TomatoToDoReader(context)
    val pomodoroRepository = RoomPomodoroRepository(
        db = db,
        sessionDao = db.sessionDao(),
        pomodoroDao = db.pomodoroDao(),
        tomatoSyncSource = { tomatoReader.readSnapshot().records },
    )
    val reviewRepository = RoomReviewRepository(db.reviewDao())
    val memoryRepository = RoomMemoryRepository(
        db = db,
        memoryDao = db.memoryDao(),
        ftsDao = db.memoryFtsDao(),
        embeddingDao = db.memoryEmbeddingDao(),
        embedder = RemoteEmbeddingProvider(settingsRepository, client),
    )
    val diaryRepository = RoomDiaryRepository(db.diaryDao())
    val statsRepository = RoomStatsRepository(db.pomodoroDao(), db.taskDao(), db.diaryDao())
    val expressionRepository = RoomExpressionRepository(db, db.expressionDao())

    val memoryService = MemoryService(client, settingsRepository, db.messageDao(), memoryRepository)
    val companionService = CompanionService(db.personaDao(), db.diaryDao(), db.proactiveDao(), memoryService)
    val chatRepository = RoomChatRepository(
        messages = db.messageDao(),
        settingsRepository = settingsRepository,
        personaRepository = personaRepository,
        memoryRepository = memoryRepository,
        expressionRepository = expressionRepository,
        client = client,
        attachmentLoader = AndroidAttachmentLoader(context),
        hooks = companionService,
        promptAssembler = PromptAssembler(),
        onMemoriesInjected = { ids -> memoryRepository.markAccessed(ids) },
    )
    val planService = StudyPlanService(
        planRepository = planRepository,
        taskRepository = taskRepository,
        planDao = db.planDao(),
        taskDao = db.taskDao(),
        settingsRepository = settingsRepository,
        client = client,
    )
    val reviewService = ReviewService(
        reviewRepository = reviewRepository,
        reviewDao = db.reviewDao(),
        taskDao = db.taskDao(),
        planDao = db.planDao(),
        messageDao = db.messageDao(),
        pomodoroDao = db.pomodoroDao(),
        memoryRepository = memoryRepository,
        personaRepository = personaRepository,
        settingsRepository = settingsRepository,
        client = client,
    )
    val diaryService = DiaryService(
        diaryDao = db.diaryDao(),
        messageDao = db.messageDao(),
        pomodoroDao = db.pomodoroDao(),
        personaRepository = personaRepository,
        settingsRepository = settingsRepository,
        client = client,
    )
    val expressionService = ExpressionService(
        repository = expressionRepository,
        messageDao = db.messageDao(),
        settingsRepository = settingsRepository,
        client = client,
    )
    val proactiveService = ProactiveService(
        proactiveDao = db.proactiveDao(),
        messageDao = db.messageDao(),
        personaDao = db.personaDao(),
        personaRepository = personaRepository,
        sessionDao = db.sessionDao(),
        pomodoroDao = db.pomodoroDao(),
        planDao = db.planDao(),
        taskDao = db.taskDao(),
        settingsRepository = settingsRepository,
        client = client,
        notifier = AndroidProactiveNotifier(context),
    )
    val backupManager = BackupManager(db, settingsStore, memoryRepository) { ensureSeeded() }

    val repositories = AppRepositories(
        chat = chatRepository,
        persona = personaRepository,
        plan = planRepository,
        task = taskRepository,
        pomodoro = pomodoroRepository,
        review = reviewRepository,
        memory = memoryRepository,
        diary = diaryRepository,
        stats = statsRepository,
        settings = settingsRepository,
        expression = expressionRepository,
    )

    suspend fun ensureSeeded() {
        seedPresets()
        val settings = settingsRepository.getSettings()
        val activeExists = settings.activePersonaId?.let { db.personaDao().getById(it) != null } == true
        if (!activeExists) {
            settingsRepository.updateSettings(settings.copy(activePersonaId = PresetPersonas.FRIEND_ID))
        }
    }

    private suspend fun seedPresets() {
        val today = LocalDate.now().toEpochDay()
        for (persona in PresetPersonas.all) {
            if (db.personaDao().getById(persona.id) == null) {
                db.personaDao().upsert(persona.toEntity())
            }
            if (db.personaDao().getState(persona.id) == null) {
                db.personaDao().upsertState(PersonaState(personaId = persona.id).toEntity(today))
            }
        }
    }

    companion object {
        @Volatile
        private var instance: PeixueGraph? = null

        fun get(context: Context): PeixueGraph =
            instance ?: synchronized(this) {
                instance ?: PeixueGraph(context.applicationContext).also { instance = it }
            }
    }
}

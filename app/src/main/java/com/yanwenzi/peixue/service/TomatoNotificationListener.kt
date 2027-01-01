package com.yanwenzi.peixue.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.yanwenzi.peixue.data.db.StudySessionEntity
import com.yanwenzi.peixue.data.db.toDomain
import com.yanwenzi.peixue.data.db.toEntity
import com.yanwenzi.peixue.data.tomatodo.TomatoNotificationParser
import com.yanwenzi.peixue.data.tomatodo.TomatoNotificationSignal
import com.yanwenzi.peixue.data.tomatodo.TomatoSignalKind
import com.yanwenzi.peixue.data.tomatodo.TomatoToDoReader
import com.yanwenzi.peixue.domain.model.StudySession
import com.yanwenzi.peixue.domain.model.StudySessionSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID

/**
 * B3 notification listener: only reads notifications posted by package com.plan.kot32.tomatotime.
 * Start/finish signals are written to `study_session`; ticks update remaining seconds. Other apps'
 * notifications are ignored.
 */
class TomatoNotificationListener : NotificationListenerService() {
    private val scope: CoroutineScope by lazy { (application as? PeixueApplication)?.applicationScope ?: CoroutineScope(SupervisorJob() + Dispatchers.IO) }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName != TomatoToDoReader.PACKAGE) return
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
        val progressMax = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val progress = extras.getInt(Notification.EXTRA_PROGRESS, 0)
        val signal = TomatoNotificationParser.parse(title, text, subText, progressMax, progress) ?: return
        scope.launch {
            runCatching { handleSignal(applicationContext, signal, sbn.postTime.takeIf { it > 0 } ?: System.currentTimeMillis()) }
        }
    }

    companion object {
        suspend fun handleSignal(context: android.content.Context, signal: TomatoNotificationSignal, postedAtMillis: Long) {
            val graph = PeixueGraph.get(context)
            graph.ensureSeeded()
            val dao = graph.db.sessionDao()
            val nowMillis = System.currentTimeMillis()
            val open = dao.getOpenSession()
            when (signal.kind) {
                TomatoSignalKind.RUNNING -> {
                    if (open == null) {
                        dao.upsert(
                            StudySession(
                                id = UUID.randomUUID().toString(),
                                startAt = Instant.ofEpochMilli(nowMillis),
                                endAt = null,
                                source = StudySessionSource.TOMATO_NOTIFICATION,
                                note = signal.rawText.take(100),
                                remainingSeconds = signal.remainingSeconds,
                            ).toEntity(),
                        )
                    } else {
                        dao.upsert(open.copy(remainingSeconds = signal.remainingSeconds ?: open.remainingSeconds))
                    }
                }
                TomatoSignalKind.PAUSED -> {
                    if (open != null) {
                        dao.upsert(open.copy(remainingSeconds = signal.remainingSeconds ?: open.remainingSeconds))
                    }
                }
                TomatoSignalKind.FINISHED -> {
                    if (open != null) {
                        dao.upsert(open.copy(endAt = nowMillis, remainingSeconds = 0))
                    } else if (signal.completedMinutes != null) {
                        val end = Instant.ofEpochMilli(nowMillis)
                        val minutes = signal.completedMinutes.coerceIn(1, 240)
                        dao.upsert(
                            StudySession(
                                id = UUID.randomUUID().toString(),
                                startAt = end.minusSeconds(minutes * 60L),
                                endAt = end,
                                source = StudySessionSource.TOMATO_NOTIFICATION,
                                note = signal.rawText.take(100),
                                remainingSeconds = 0,
                            ).toEntity(),
                        )
                    }
                }
            }
            // Touch the persona state's lastActiveAt lazily on tomato events? Not needed for B3.
        }

        suspend fun recordManualSession(context: android.content.Context, session: StudySession) {
            val graph = PeixueGraph.get(context)
            graph.db.sessionDao().upsert(session.toEntity())
        }
    }
}

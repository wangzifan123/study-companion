package com.yanwenzi.peixue.data.datastore

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.yanwenzi.peixue.domain.model.ApiSettings
import com.yanwenzi.peixue.domain.model.AppearanceSettings
import com.yanwenzi.peixue.domain.model.AppearanceThemeIds
import com.yanwenzi.peixue.domain.model.AppSettings
import com.yanwenzi.peixue.domain.model.CheckInMode
import com.yanwenzi.peixue.domain.model.CheckInSettings
import com.yanwenzi.peixue.domain.model.ExpressionSettings
import com.yanwenzi.peixue.domain.model.OnboardingProgress
import com.yanwenzi.peixue.domain.model.StudyProfile
import com.yanwenzi.peixue.domain.model.StudySchedule
import com.yanwenzi.peixue.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import java.util.Base64
import java.time.LocalTime
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface SecretCipher {
    fun encrypt(plain: String): String
    fun decrypt(cipherText: String): String
}

/** AES-256-GCM key stored in Android Keystore; the API key never lands in DataStore in plaintext. */
class AndroidKeystoreCipher(
    private val alias: String = "peixue_api_key",
) : SecretCipher {
    override fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + encrypted.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
        return Base64.getEncoder().encodeToString(combined)
    }

    override fun decrypt(cipherText: String): String {
        if (cipherText.isEmpty()) return ""
        return runCatching {
            val combined = Base64.getDecoder().decode(cipherText)
            val ivLength = combined[0].toInt()
            val iv = combined.copyOfRange(1, 1 + ivLength)
            val payload = combined.copyOfRange(1 + ivLength, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(payload), Charsets.UTF_8)
        }.getOrDefault("")
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}

/** Plain fallback used only in JVM tests; never used on device. */
class InMemoryCipher : SecretCipher {
    override fun encrypt(plain: String): String = "plain:" + plain
    override fun decrypt(cipherText: String): String = cipherText.removePrefix("plain:")
}

@Serializable
internal data class ApiSettingsDto(
    val baseUrl: String = "",
    val model: String = "",
    val visionModel: String? = null,
    val embeddingModel: String? = null,
)

@Serializable
internal data class OnboardingDto(val currentStep: Int = 0, val completed: Boolean = false)

@Serializable
internal data class StudyProfileDto(
    val educationLevel: String = "",
    val subjects: List<String> = emptyList(),
    val dailyAvailableMinutes: Int = 120,
    val goal: String = "",
)

@Serializable
internal data class StudyScheduleDto(
    val id: String,
    val start: String,
    val end: String,
    val enabled: Boolean = true,
    val reminderEnabled: Boolean = true,
)

@Serializable
internal data class CheckInDto(
    val mode: String = CheckInMode.FOLLOW_TOMATO.name,
    val intervalMinutes: Int = 45,
    val quietHoursStart: String = "23:00",
    val quietHoursEnd: String = "07:00",
    val dailyBudget: Int = 6,
)

@Serializable
internal data class ExpressionDto(
    val learningEnabled: Boolean = true,
    val autoAdoptEnabled: Boolean = false,
    val minimumConfidence: Float = 0.65f,
    val rulesPerTurn: Int = 2,
    val payloadChars: Int = 4000,
    val styleReviewEnabled: Boolean = false,
)

@Serializable
internal data class AppearanceDto(
    val themeMode: String = ThemeMode.SYSTEM.name,
    val themeId: String = AppearanceThemeIds.BLUE,
    val dynamicColor: Boolean = true,
)

@Serializable
internal data class AppSettingsDto(
    val api: ApiSettingsDto = ApiSettingsDto(),
    val activePersonaId: String? = null,
    val onboarding: OnboardingDto = OnboardingDto(),
    val studyProfile: StudyProfileDto = StudyProfileDto(),
    val studySchedules: List<StudyScheduleDto> = emptyList(),
    val checkIn: CheckInDto = CheckInDto(),
    val expression: ExpressionDto = ExpressionDto(),
    val appearance: AppearanceDto = AppearanceDto(),
    val recentContextCount: Int = 20,
    val lastSyncAt: Long? = null,
    val lastSyncImportedCount: Int? = null,
    val lastSyncSkippedCount: Int? = null,
    val lastSyncError: String? = null,
)

/** Pure JSON codec for settings (API key is kept separately, encrypted). */
object SettingsCodec {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }

    fun encode(settings: AppSettings): String = json.encodeToString(settings.toDto())

    fun decode(raw: String?, apiKey: String): AppSettings {
        val dto = raw?.let { runCatching { json.decodeFromString<AppSettingsDto>(it) }.getOrNull() } ?: AppSettingsDto()
        return dto.toDomain(apiKey)
    }

    private fun AppSettings.toDto() = AppSettingsDto(
        api = ApiSettingsDto(
            baseUrl = api.baseUrl,
            model = api.model,
            visionModel = api.visionModel,
            embeddingModel = api.embeddingModel,
        ),
        activePersonaId = activePersonaId,
        onboarding = OnboardingDto(onboarding.currentStep, onboarding.completed),
        studyProfile = StudyProfileDto(
            educationLevel = studyProfile.educationLevel,
            subjects = studyProfile.subjects,
            dailyAvailableMinutes = studyProfile.dailyAvailableMinutes,
            goal = studyProfile.goal,
        ),
        studySchedules = studySchedules.map {
            StudyScheduleDto(it.id, it.start.toString(), it.end.toString(), it.enabled, it.reminderEnabled)
        },
        checkIn = CheckInDto(
            mode = checkIn.mode.name,
            intervalMinutes = checkIn.intervalMinutes,
            quietHoursStart = checkIn.quietHoursStart.toString(),
            quietHoursEnd = checkIn.quietHoursEnd.toString(),
            dailyBudget = checkIn.dailyBudget,
        ),
        expression = ExpressionDto(
            learningEnabled = expression.learningEnabled,
            autoAdoptEnabled = expression.autoAdoptEnabled,
            minimumConfidence = expression.minimumConfidence,
            rulesPerTurn = expression.rulesPerTurn,
            payloadChars = expression.payloadChars,
            styleReviewEnabled = expression.styleReviewEnabled,
        ),
        appearance = AppearanceDto(
            themeMode = appearance.themeMode.name,
            themeId = AppearanceThemeIds.normalize(appearance.themeId),
            dynamicColor = appearance.dynamicColor,
        ),
        recentContextCount = recentContextCount,
        lastSyncAt = lastSyncAt,
        lastSyncImportedCount = lastSyncImportedCount,
        lastSyncSkippedCount = lastSyncSkippedCount,
        lastSyncError = lastSyncError,
    )

    private fun AppSettingsDto.toDomain(apiKey: String): AppSettings = AppSettings(
        api = ApiSettings(
            baseUrl = api.baseUrl,
            apiKey = apiKey,
            model = api.model,
            visionModel = api.visionModel,
            embeddingModel = api.embeddingModel,
        ),
        activePersonaId = activePersonaId,
        onboarding = OnboardingProgress(onboarding.currentStep, onboarding.completed),
        studyProfile = StudyProfile(
            educationLevel = studyProfile.educationLevel,
            subjects = studyProfile.subjects,
            dailyAvailableMinutes = studyProfile.dailyAvailableMinutes,
            goal = studyProfile.goal,
        ),
        studySchedules = studySchedules.mapNotNull { dto ->
            val start = runCatching { LocalTime.parse(dto.start) }.getOrNull() ?: return@mapNotNull null
            val end = runCatching { LocalTime.parse(dto.end) }.getOrNull() ?: return@mapNotNull null
            StudySchedule(dto.id, start, end, dto.enabled, dto.reminderEnabled)
        },
        checkIn = CheckInSettings(
            mode = runCatching { CheckInMode.valueOf(checkIn.mode) }.getOrDefault(CheckInMode.FOLLOW_TOMATO),
            intervalMinutes = checkIn.intervalMinutes.coerceAtLeast(5),
            quietHoursStart = parseTime(checkIn.quietHoursStart, LocalTime.of(23, 0)),
            quietHoursEnd = parseTime(checkIn.quietHoursEnd, LocalTime.of(7, 0)),
            dailyBudget = checkIn.dailyBudget.coerceAtLeast(0),
        ),
        expression = ExpressionSettings(
            learningEnabled = expression.learningEnabled,
            autoAdoptEnabled = expression.autoAdoptEnabled,
            minimumConfidence = expression.minimumConfidence.coerceIn(0f, 1f),
            rulesPerTurn = expression.rulesPerTurn.coerceIn(1, 4),
            payloadChars = expression.payloadChars.coerceIn(200, 8000),
            styleReviewEnabled = expression.styleReviewEnabled,
        ),
        appearance = AppearanceSettings(
            themeMode = runCatching { ThemeMode.valueOf(appearance.themeMode) }.getOrDefault(ThemeMode.SYSTEM),
            themeId = AppearanceThemeIds.normalize(appearance.themeId),
            dynamicColor = appearance.dynamicColor,
        ),
        recentContextCount = recentContextCount.coerceIn(4, 60),
        lastSyncAt = lastSyncAt?.takeIf { it > 0L },
        lastSyncImportedCount = lastSyncImportedCount?.coerceAtLeast(0),
        lastSyncSkippedCount = lastSyncSkippedCount?.coerceAtLeast(0),
        lastSyncError = lastSyncError?.trim()?.takeIf { it.isNotEmpty() },
    )

    private fun parseTime(raw: String, default: LocalTime): LocalTime =
        raw.split(":").let { parts ->
            val h = parts.getOrNull(0)?.toIntOrNull()
            val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
            if (h != null && h in 0..23 && m in 0..59) LocalTime.of(h, m) else default
        }
}

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "peixue_settings")

class SettingsStore(private val context: Context, private val cipher: SecretCipher) {
    private val settingsKey = stringPreferencesKey("settings_json")
    private val apiKeyKey = stringPreferencesKey("api_key_encrypted")

    val data: Flow<AppSettings> = context.applicationContext.settingsDataStore.data
        .catch { emit(androidx.datastore.preferences.core.emptyPreferences()) }
        .map { prefs ->
            val apiKey = prefs[apiKeyKey]?.let { runCatching { cipher.decrypt(it) }.getOrDefault("") }.orEmpty()
            SettingsCodec.decode(prefs[settingsKey], apiKey)
        }

    suspend fun read(): AppSettings {
        val prefs = context.applicationContext.settingsDataStore.data
            .catch { emit(emptyPreferences()) }
            .first()
        val apiKey = prefs[apiKeyKey]?.let { runCatching { cipher.decrypt(it) }.getOrDefault("") }.orEmpty()
        return SettingsCodec.decode(prefs[settingsKey], apiKey)
    }

    suspend fun write(settings: AppSettings) {
        val encoded = SettingsCodec.encode(settings)
        val encryptedKey = if (settings.api.apiKey.isBlank()) null else cipher.encrypt(settings.api.apiKey)
        context.applicationContext.settingsDataStore.edit { prefs ->
            prefs[settingsKey] = encoded
            if (encryptedKey == null) prefs.remove(apiKeyKey) else prefs[apiKeyKey] = encryptedKey
        }
    }

    suspend fun clear() {
        context.applicationContext.settingsDataStore.edit { it.clear() }
    }
}

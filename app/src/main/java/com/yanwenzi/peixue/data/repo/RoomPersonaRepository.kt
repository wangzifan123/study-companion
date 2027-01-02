package com.yanwenzi.peixue.data.repo

import com.yanwenzi.peixue.data.db.PersonaDao
import com.yanwenzi.peixue.data.db.toDomain
import com.yanwenzi.peixue.data.db.toEntity
import com.yanwenzi.peixue.domain.model.Persona
import com.yanwenzi.peixue.domain.model.PersonaState
import com.yanwenzi.peixue.domain.repository.PersonaRepository
import com.yanwenzi.peixue.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate

class RoomPersonaRepository(
    private val dao: PersonaDao,
    private val settingsRepository: SettingsRepository,
    private val now: () -> Instant = { Instant.now() },
) : PersonaRepository {
    override fun observePersonas(): Flow<List<Persona>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeActivePersona(): Flow<Persona?> = combine(
        dao.observeAll(),
        settingsRepository.observeSettings(),
    ) { personas, settings ->
        personas.map { it.toDomain() }.firstOrNull { it.id == settings.activePersonaId }
            ?: personas.firstOrNull()?.toDomain()
    }

    override suspend fun reorderPersonas(orderedIds: List<String>) {
        val orderById = orderedIds.withIndex().associate { (index, personaId) -> personaId to index }
        val updated = dao.getAll().map { entity ->
            val newOrder = orderById[entity.id]
            if (newOrder != null) entity.copy(sortOrder = newOrder) else entity
        }
        // 一次性写回全部新顺序，避免逐条 UPDATE 触发多次中间态列表刷新。
        dao.upsertAll(updated)
    }

    override fun observePersonaState(personaId: String): Flow<PersonaState> =
        dao.observeState(personaId).map { it?.toDomain() ?: PersonaState(personaId) }

    override suspend fun getPersona(personaId: String): Persona? = dao.getById(personaId)?.toDomain()

    override suspend fun upsertPersona(persona: Persona) {
        val existing = dao.getById(persona.id)
        // 新建人格排到末尾；编辑已有（含预置）保留原来的排序与 isPreset。
        val toSave = if (existing == null) {
            persona.copy(sortOrder = dao.maxSortOrder() + 1)
        } else {
            persona
        }
        dao.upsert(toSave.toEntity())
        if (dao.getState(persona.id) == null) {
            dao.upsertState(PersonaState(personaId = persona.id).toEntity(todayEpochDay()))
        }
    }

    override suspend fun deletePersona(personaId: String) {
        val persona = dao.getById(personaId) ?: return
        require(dao.getAll().size > 1) { "至少保留一个人格，不能删除" }
        dao.deleteState(personaId)
        dao.deleteById(personaId)
        val settings = settingsRepository.getSettings()
        if (settings.activePersonaId == personaId) {
            val next = dao.getAll().firstOrNull()?.id
            settingsRepository.updateSettings(settings.copy(activePersonaId = next))
        }
    }

    override suspend fun activatePersona(personaId: String) {
        requireNotNull(dao.getById(personaId)) { "未知人格：$personaId" }
        val settings = settingsRepository.getSettings()
        settingsRepository.updateSettings(settings.copy(activePersonaId = personaId))
    }

    override suspend fun updatePersonaState(state: PersonaState) {
        val existing = dao.getState(state.personaId)
        dao.upsertState(state.toEntity(existing?.dailyResetEpochDay ?: todayEpochDay()))
    }

    override suspend fun setRelationshipEnabled(personaId: String, enabled: Boolean) {
        val persona = getPersona(personaId) ?: return
        dao.upsert(persona.copy(relationshipEnabled = enabled).toEntity())
    }

    private fun todayEpochDay(): Long = LocalDate.now().toEpochDay()
}

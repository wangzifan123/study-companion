package com.yanwenzi.peixue.data.fake

import com.yanwenzi.peixue.domain.model.*
import com.yanwenzi.peixue.domain.repository.PersonaRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class FakePersonaRepository(private val store: FakeStore) : PersonaRepository {
    override fun observePersonas(): Flow<List<Persona>> =
        store.personas.map { personas -> personas.sortedWith(compareBy({ it.sortOrder }, { it.createdAt })) }

    override fun observeActivePersona(): Flow<Persona?> =
        combine(store.personas, store.settings) { personas, settings ->
            val sorted = personas.sortedWith(compareBy({ it.sortOrder }, { it.createdAt }))
            sorted.firstOrNull { it.id == settings.activePersonaId } ?: sorted.firstOrNull()
        }

    override suspend fun reorderPersonas(orderedIds: List<String>) {
        val updates = orderedIds.withIndex().associate { it.value to it.index }
        store.personas.value = store.personas.value.map { persona ->
            updates[persona.id]?.let { persona.copy(sortOrder = it) } ?: persona
        }
    }

    override fun observePersonaState(personaId: String): Flow<PersonaState> =
        store.personaStates.map { it[personaId] ?: PersonaState(personaId) }

    override suspend fun getPersona(personaId: String): Persona? = store.personas.value.firstOrNull { it.id == personaId }

    override suspend fun upsertPersona(persona: Persona) {
        val current = store.personas.value
        val existing = current.firstOrNull { it.id == persona.id }
        val toSave = if (existing == null) {
            val nextOrder = (current.maxOfOrNull { it.sortOrder } ?: -1) + 1
            persona.copy(sortOrder = nextOrder)
        } else {
            persona
        }
        store.personas.value = current.filterNot { it.id == persona.id } + toSave
        if (persona.id !in store.personaStates.value) {
            store.personaStates.value += persona.id to PersonaState(persona.id)
        }
    }

    override suspend fun deletePersona(personaId: String) {
        val current = store.personas.value
        require(current.any { it.id == personaId }) { "Unknown persona: $personaId" }
        require(current.size > 1) { "至少保留一个人格，不能删除" }
        store.personas.value = current.filterNot { it.id == personaId }
        store.personaStates.value -= personaId
        if (store.settings.value.activePersonaId == personaId) {
            val next = store.personas.value.sortedWith(compareBy({ it.sortOrder }, { it.createdAt })).firstOrNull()?.id
            store.settings.value = store.settings.value.copy(activePersonaId = next)
        }
    }

    override suspend fun activatePersona(personaId: String) {
        require(getPersona(personaId) != null) { "Unknown persona: $personaId" }
        store.settings.value = store.settings.value.copy(activePersonaId = personaId)
    }

    override suspend fun updatePersonaState(state: PersonaState) {
        store.personaStates.value += state.personaId to state
    }

    override suspend fun setRelationshipEnabled(personaId: String, enabled: Boolean) {
        val persona = getPersona(personaId) ?: return
        upsertPersona(persona.copy(relationshipEnabled = enabled))
    }
}

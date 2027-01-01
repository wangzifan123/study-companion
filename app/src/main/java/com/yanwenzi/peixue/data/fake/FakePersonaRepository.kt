package com.yanwenzi.peixue.data.fake

import com.yanwenzi.peixue.domain.model.*
import com.yanwenzi.peixue.domain.repository.PersonaRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class FakePersonaRepository(private val store: FakeStore) : PersonaRepository {
    override fun observePersonas(): Flow<List<Persona>> = store.personas

    override fun observeActivePersona(): Flow<Persona?> =
        combine(store.personas, store.settings) { personas, settings ->
            personas.firstOrNull { it.id == settings.activePersonaId } ?: personas.firstOrNull()
        }

    override fun observePersonaState(personaId: String): Flow<PersonaState> =
        store.personaStates.map { it[personaId] ?: PersonaState(personaId) }

    override suspend fun getPersona(personaId: String): Persona? = store.personas.value.firstOrNull { it.id == personaId }

    override suspend fun upsertPersona(persona: Persona) {
        store.personas.value = store.personas.value.filterNot { it.id == persona.id } + persona
        if (persona.id !in store.personaStates.value) {
            store.personaStates.value += persona.id to PersonaState(persona.id)
        }
    }

    override suspend fun deletePersona(personaId: String) {
        require(getPersona(personaId)?.isPreset == false) { "Preset personas cannot be deleted" }
        store.personas.value = store.personas.value.filterNot { it.id == personaId }
        store.personaStates.value -= personaId
        if (store.settings.value.activePersonaId == personaId) {
            store.settings.value = store.settings.value.copy(activePersonaId = store.personas.value.firstOrNull()?.id)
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

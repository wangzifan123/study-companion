package com.yanwenzi.peixue.domain.repository

import com.yanwenzi.peixue.domain.model.Persona
import com.yanwenzi.peixue.domain.model.PersonaState
import kotlinx.coroutines.flow.Flow

interface PersonaRepository {
    fun observePersonas(): Flow<List<Persona>>
    fun observeActivePersona(): Flow<Persona?>
    fun observePersonaState(personaId: String): Flow<PersonaState>
    suspend fun getPersona(personaId: String): Persona?
    suspend fun upsertPersona(persona: Persona)
    suspend fun deletePersona(personaId: String)
    suspend fun activatePersona(personaId: String)
    suspend fun updatePersonaState(state: PersonaState)
    suspend fun setRelationshipEnabled(personaId: String, enabled: Boolean)

    /** 按传入 id 顺序持久化联系人排序（sortOrder 依次为 0..n-1）。 */
    suspend fun reorderPersonas(orderedIds: List<String>)
}

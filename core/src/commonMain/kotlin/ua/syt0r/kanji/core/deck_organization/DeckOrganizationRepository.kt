package ua.syt0r.kanji.core.deck_organization

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import ua.syt0r.kanji.core.user_data.preferences.PreferencesContract

interface DeckOrganizationRepository {
    val state: StateFlow<DeckOrganizationSnapshot>

    suspend fun getSnapshot(): DeckOrganizationSnapshot
    suspend fun createGroup(
        scope: String,
        title: String,
        deckIds: List<Long>,
        creator: String = "",
        isShared: Boolean = false
    ): DeckAccordionGroup

    suspend fun ungroup(groupId: String)
    suspend fun renameGroup(groupId: String, newTitle: String)
    suspend fun updateGroupDecks(groupId: String, newTitle: String, deckIds: List<Long>)
    suspend fun addDecksToGroup(groupId: String, deckIds: List<Long>)
    suspend fun setGroupArchived(groupId: String, archived: Boolean)
    suspend fun setDeckArchived(scope: String, deckId: Long, archived: Boolean)
    suspend fun setDeckMetadata(scope: String, deckId: Long, metadata: DeckExtraMetadata)
    suspend fun removeDeckReferences(scope: String, deckId: Long)
    suspend fun removeDeckReferencesAcrossScopes(scopes: List<String>, deckId: Long)
    suspend fun getDeckMetadata(scope: String, deckId: Long): DeckExtraMetadata?
}

class DefaultDeckOrganizationRepository(
    private val appPreferences: PreferencesContract.AppPreferences
) : DeckOrganizationRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val mutex = Mutex()
    private var loaded = false
    private val _state = MutableStateFlow(DeckOrganizationSnapshot())
    override val state: StateFlow<DeckOrganizationSnapshot> = _state.asStateFlow()

    private suspend fun ensureLoadedLocked(): DeckOrganizationSnapshot {
        if (!loaded) {
            val raw = appPreferences.deckOrganizationJson.get()
            val decoded = if (raw.isBlank()) {
                DeckOrganizationSnapshot()
            } else {
                runCatching { json.decodeFromString<DeckOrganizationSnapshot>(raw) }
                    .getOrDefault(DeckOrganizationSnapshot())
            }
            _state.value = decoded
            loaded = true
        }
        return _state.value
    }

    private suspend fun updateLocked(
        transform: (DeckOrganizationSnapshot) -> DeckOrganizationSnapshot
    ): DeckOrganizationSnapshot {
        val current = ensureLoadedLocked()
        val updated = transform(current)
        _state.value = updated
        appPreferences.deckOrganizationJson.set(json.encodeToString(updated))
        return updated
    }

    override suspend fun getSnapshot(): DeckOrganizationSnapshot = mutex.withLock {
        ensureLoadedLocked()
    }

    override suspend fun createGroup(
        scope: String,
        title: String,
        deckIds: List<Long>,
        creator: String,
        isShared: Boolean
    ): DeckAccordionGroup = mutex.withLock {
        val distinctIds = deckIds.distinct()
        val group = DeckAccordionGroup(
            id = "grp-${Clock.System.now().toEpochMilliseconds()}-${distinctIds.hashCode()}",
            scope = scope,
            title = title.trim().ifBlank { "Group" },
            deckIds = distinctIds,
            isArchived = false,
            creator = creator.trim(),
            isShared = isShared,
            createdAtMillis = Clock.System.now().toEpochMilliseconds()
        )
        updateLocked { snap ->
            // Remove selected decks from any existing group in the same scope so each deck belongs to at most 1 accordion
            val cleanedGroups = snap.groups.mapNotNull { existing ->
                if (existing.scope != scope) {
                    existing
                } else {
                    val remaining = existing.deckIds.filterNot { it in distinctIds }
                    if (remaining.isEmpty()) null else existing.copy(deckIds = remaining)
                }
            }
            snap.copy(groups = listOf(group) + cleanedGroups)
        }
        group
    }

    override suspend fun ungroup(groupId: String) {
        mutex.withLock {
            updateLocked { snap ->
                snap.copy(groups = snap.groups.filterNot { it.id == groupId })
            }
        }
    }

    override suspend fun renameGroup(groupId: String, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return
        mutex.withLock {
            updateLocked { snap ->
                snap.copy(
                    groups = snap.groups.map {
                        if (it.id == groupId) it.copy(title = clean) else it
                    }
                )
            }
        }
    }

    override suspend fun updateGroupDecks(groupId: String, newTitle: String, deckIds: List<Long>) {
        val cleanTitle = newTitle.trim()
        val distinctIds = deckIds.distinct()
        mutex.withLock {
            updateLocked { snap ->
                val updatedGroups = snap.groups.mapNotNull { grp ->
                    if (grp.id != groupId) {
                        grp
                    } else if (distinctIds.isEmpty()) {
                        null
                    } else {
                        grp.copy(
                            title = cleanTitle.ifBlank { grp.title },
                            deckIds = distinctIds
                        )
                    }
                }
                snap.copy(groups = updatedGroups)
            }
        }
    }

    override suspend fun addDecksToGroup(groupId: String, deckIds: List<Long>) {
        val distinctIds = deckIds.distinct()
        if (distinctIds.isEmpty()) return
        mutex.withLock {
            updateLocked { snap ->
                val target = snap.groups.firstOrNull { it.id == groupId } ?: return@updateLocked snap
                val targetScope = target.scope
                val updatedGroups = snap.groups.mapNotNull { grp ->
                    when {
                        grp.id == groupId -> {
                            grp.copy(deckIds = (grp.deckIds + distinctIds).distinct())
                        }

                        grp.scope == targetScope -> {
                            val remaining = grp.deckIds.filterNot { it in distinctIds }
                            if (remaining.isEmpty()) null else grp.copy(deckIds = remaining)
                        }

                        else -> grp
                    }
                }
                snap.copy(groups = updatedGroups)
            }
        }
    }

    override suspend fun setGroupArchived(groupId: String, archived: Boolean) {
        mutex.withLock {
            updateLocked { snap ->
                snap.copy(
                    groups = snap.groups.map {
                        if (it.id == groupId) it.copy(isArchived = archived) else it
                    }
                )
            }
        }
    }

    override suspend fun setDeckArchived(scope: String, deckId: Long, archived: Boolean) {
        mutex.withLock {
            updateLocked { snap ->
                val currentList = snap.archivedDecks[scope].orEmpty().toMutableSet()
                if (archived) currentList.add(deckId) else currentList.remove(deckId)
                val updatedMap = snap.archivedDecks.toMutableMap().apply {
                    if (currentList.isEmpty()) remove(scope) else put(scope, currentList.toList())
                }
                snap.copy(archivedDecks = updatedMap)
            }
        }
    }

    override suspend fun setDeckMetadata(
        scope: String,
        deckId: Long,
        metadata: DeckExtraMetadata
    ) {
        mutex.withLock {
            updateLocked { snap ->
                val key = deckMetaKey(scope, deckId)
                val updatedMeta = snap.deckMetadata.toMutableMap().apply {
                    put(key, metadata)
                }
                snap.copy(deckMetadata = updatedMeta)
            }
        }
    }

    override suspend fun removeDeckReferences(scope: String, deckId: Long) {
        removeDeckReferencesAcrossScopes(listOf(scope), deckId)
    }

    override suspend fun removeDeckReferencesAcrossScopes(scopes: List<String>, deckId: Long) {
        val scopeSet = scopes.toSet()
        mutex.withLock {
            updateLocked { snap ->
                val updatedGroups = snap.groups.mapNotNull { group ->
                    if (group.scope !in scopeSet) {
                        group
                    } else {
                        val remaining = group.deckIds.filterNot { it == deckId }
                        if (remaining.isEmpty()) null else group.copy(deckIds = remaining)
                    }
                }
                val updatedArchived = snap.archivedDecks.toMutableMap()
                scopes.forEach { scope ->
                    val list = updatedArchived[scope]?.filterNot { it == deckId }.orEmpty()
                    if (list.isEmpty()) updatedArchived.remove(scope) else updatedArchived[scope] = list
                }
                val updatedMeta = snap.deckMetadata.toMutableMap().apply {
                    scopes.forEach { scope -> remove(deckMetaKey(scope, deckId)) }
                }
                snap.copy(
                    groups = updatedGroups,
                    archivedDecks = updatedArchived,
                    deckMetadata = updatedMeta
                )
            }
        }
    }

    override suspend fun getDeckMetadata(scope: String, deckId: Long): DeckExtraMetadata? {
        return getSnapshot().deckMetadata[deckMetaKey(scope, deckId)]
    }

}

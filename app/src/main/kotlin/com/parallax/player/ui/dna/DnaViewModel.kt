package com.parallax.player.ui.dna

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.parallax.player.data.db.DnaRuleEntity
import com.parallax.player.data.db.ParallaxDatabase
import com.parallax.player.data.db.toRule
import com.parallax.player.data.repo.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DnaRow(val entity: DnaRuleEntity, val matching: Int, val readable: Boolean)
data class DnaUiState(val rows: List<DnaRow>, val folders: List<String>, val loaded: Boolean)

@HiltViewModel
class DnaViewModel @Inject constructor(
    db: ParallaxDatabase,
    library: LibraryRepository,
) : ViewModel() {
    private val dao = db.dnaRuleDao()

    val state: StateFlow<DnaUiState> = combine(dao.observeAll(), library.videos) { rules, videos ->
        val facts = videos.map { it.facts }
        DnaUiState(
            rows = rules.map { e ->
                val rule = e.toRule()
                DnaRow(e, rule?.let { r -> facts.count { r.match.matches(it) } } ?: 0, rule != null)
            },
            folders = facts.mapNotNull { it.folder }.distinct().sortedBy { it.lowercase() },
            loaded = true,
        )
    }.flowOn(kotlinx.coroutines.Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DnaUiState(emptyList(), emptyList(), false))

    fun save(rule: DnaRuleEntity) = viewModelScope.launch {
        val position = if (rule.id == 0L) (state.value.rows.maxOfOrNull { it.entity.position } ?: -1) + 1 else rule.position
        dao.upsert(rule.copy(position = position))
    }

    fun setEnabled(rule: DnaRuleEntity, enabled: Boolean) = viewModelScope.launch { dao.upsert(rule.copy(enabled = enabled)) }
    fun delete(rule: DnaRuleEntity) = viewModelScope.launch { dao.delete(rule.id) }
}

package org.hermestalk.aac.symbols

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class SymbolPacksSnapshot(
    val statesByPackId: Map<String, SymbolPackUiState> = SymbolPackCatalog.ALL_PACKS.associate {
        it.packId to SymbolPackUiState(packId = it.packId)
    },
    val revision: Int = 0
) {
    val arasaacState: SymbolPackUiState
        get() = stateFor(SymbolPackId.ARASAAC_EL)

    val mulberryState: SymbolPackUiState
        get() = stateFor(SymbolPackId.MULBERRY)

    val picomRealisticState: SymbolPackUiState
        get() = stateFor(SymbolPackId.PICOM_REALISTIC)

    val picomCartoonState: SymbolPackUiState
        get() = stateFor(SymbolPackId.PICOM_CARTOON)

    val picomCuteState: SymbolPackUiState
        get() = stateFor(SymbolPackId.PICOM_CUTE)

    val hasAnyInstalledPack: Boolean
        get() = statesByPackId.values.any { it.isInstalled }

    fun stateFor(packId: String): SymbolPackUiState =
        statesByPackId[packId] ?: SymbolPackUiState(packId = packId)

    fun isInstalled(packId: String): Boolean = stateFor(packId).isInstalled

    companion object {
        fun singleInstalled(packId: String): SymbolPacksSnapshot {
            val base = SymbolPackCatalog.ALL_PACKS.associate {
                it.packId to SymbolPackUiState(
                    packId = it.packId,
                    status = if (it.packId == packId) SymbolPackStatus.INSTALLED else SymbolPackStatus.NOT_INSTALLED
                )
            }
            return SymbolPacksSnapshot(statesByPackId = base)
        }
    }
}

interface SymbolLibraryController {
    val packsState: StateFlow<SymbolPacksSnapshot>
    val bitmapLoader: SymbolBitmapLoader?

    fun startPackDownload(packId: String)

    fun cancelPackDownload(packId: String)

    fun deletePack(packId: String)

    fun refreshPacks()

    suspend fun search(
        query: String,
        packFilter: String? = null,
        limit: Int = SymbolRepository.DEFAULT_SEARCH_LIMIT
    ): List<SymbolSearchHit>

    suspend fun loadRawBlob(packId: String, symbolId: String): SymbolBlobPayload? = null

    fun shutdown()
}

/**
 * Coordinates SymbolPackManager, read-only SymbolRepository, and bounded SymbolBitmapLoader,
 * safely closing open SQLite handles and evicting cached bitmaps before pack deletion.
 */
class SymbolLibraryCoordinator(
    context: Context
) : SymbolLibraryController {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val packManager = SymbolPackManager(appContext.filesDir, scope)
    private val repository = SymbolRepository(sqliteFileProvider = packManager::sqliteFileFor)
    override val bitmapLoader: SymbolBitmapLoader = SymbolBitmapLoader(repository)

    private val _revision = MutableStateFlow(0)
    private val _packsState = MutableStateFlow(currentSnapshot(0))
    override val packsState: StateFlow<SymbolPacksSnapshot> = _packsState.asStateFlow()

    init {
        scope.launch {
            val flows = packManager.allStateFlows() + _revision
            combine(flows) { values ->
                val rev = values.last() as Int
                val map = buildMap<String, SymbolPackUiState> {
                    for (i in 0 until values.lastIndex) {
                        val st = values[i] as SymbolPackUiState
                        put(st.packId, st)
                    }
                }
                SymbolPacksSnapshot(statesByPackId = map, revision = rev)
            }.collect { snapshot ->
                _packsState.value = snapshot
            }
        }
    }

    override fun startPackDownload(packId: String) {
        packManager.startDownload(packId = packId) {
            _revision.value += 1
        }
    }

    override fun cancelPackDownload(packId: String) {
        packManager.cancelDownload(packId)
    }

    override fun deletePack(packId: String) {
        scope.launch {
            packManager.deletePack(
                packId = packId,
                onBeforeDelete = {
                    repository.closePack(packId)
                    bitmapLoader.evictPack(packId)
                }
            )
            _revision.value += 1
        }
    }

    override fun refreshPacks() {
        packManager.refreshStates()
    }

    override suspend fun search(
        query: String,
        packFilter: String?,
        limit: Int
    ): List<SymbolSearchHit> = repository.search(query = query, packFilter = packFilter, limit = limit)

    override suspend fun loadRawBlob(packId: String, symbolId: String): SymbolBlobPayload? =
        repository.loadBlob(packId = packId, symbolId = symbolId)

    override fun shutdown() {
        packManager.cancelAllDownloads()
        repository.closeAll()
        bitmapLoader.clear()
        scope.cancel()
    }

    private fun currentSnapshot(rev: Int): SymbolPacksSnapshot = SymbolPacksSnapshot(
        statesByPackId = SymbolPackCatalog.ALL_PACKS.associate { def ->
            def.packId to packManager.stateFlowFor(def.packId).value
        },
        revision = rev
    )
}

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
    val arasaacState: SymbolPackUiState = SymbolPackUiState(packId = SymbolPackId.ARASAAC_EL),
    val mulberryState: SymbolPackUiState = SymbolPackUiState(packId = SymbolPackId.MULBERRY),
    val revision: Int = 0
) {
    val hasAnyInstalledPack: Boolean
        get() = arasaacState.isInstalled || mulberryState.isInstalled

    fun isInstalled(packId: String): Boolean = when (packId) {
        SymbolPackId.ARASAAC_EL -> arasaacState.isInstalled
        SymbolPackId.MULBERRY -> mulberryState.isInstalled
        else -> false
    }
}

interface SymbolLibraryController {
    val packsState: StateFlow<SymbolPacksSnapshot>
    val bitmapLoader: SymbolBitmapLoader?

    fun startPackDownload(packId: String)

    fun cancelPackDownload(packId: String)

    fun deletePack(packId: String)

    fun refreshPacks()

    suspend fun search(query: String, packFilter: String? = null, limit: Int = SymbolRepository.DEFAULT_SEARCH_LIMIT): List<SymbolSearchHit>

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
    private val _packsState = MutableStateFlow(
        SymbolPacksSnapshot(
            arasaacState = packManager.arasaacState.value,
            mulberryState = packManager.mulberryState.value
        )
    )
    override val packsState: StateFlow<SymbolPacksSnapshot> = _packsState.asStateFlow()

    init {
        scope.launch {
            combine(
                packManager.arasaacState,
                packManager.mulberryState,
                _revision
            ) { arasaac, mulberry, rev ->
                SymbolPacksSnapshot(
                    arasaacState = arasaac,
                    mulberryState = mulberry,
                    revision = rev
                )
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

    override fun shutdown() {
        packManager.cancelAllDownloads()
        repository.closeAll()
        bitmapLoader.clear()
        scope.cancel()
    }
}

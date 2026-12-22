package org.hermestalk.aac.symbols

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class SymbolBlobPayload(
    val mimeType: String,
    val data: ByteArray
)

internal object SymbolSearchSql {
    const val FTS5_QUERY: String = """
        SELECT s.id, s.primary_label_el, s.primary_label_en, s.mime_type, s.el_source, s.keywords_el
        FROM symbols_fts f
        JOIN symbols s ON s.id = f.symbol_id
        WHERE symbols_fts MATCH ?
        ORDER BY
            CASE s.el_source
                WHEN 'upstream' THEN 0
                WHEN 'override' THEN 1
                WHEN 'omw' THEN 2
                ELSE 3
            END,
            bm25(symbols_fts)
        LIMIT ?
    """

    const val LIKE_FALLBACK_QUERY: String = """
        SELECT id, primary_label_el, primary_label_en, mime_type, el_source, keywords_el, normalized_search
        FROM symbols
        WHERE normalized_search LIKE ? ESCAPE '\'
        ORDER BY
            CASE el_source
                WHEN 'upstream' THEN 0
                WHEN 'override' THEN 1
                WHEN 'omw' THEN 2
                ELSE 3
            END,
            LENGTH(primary_label_el) ASC
        LIMIT ?
    """

    const val FEATURED_DEFAULTS_QUERY: String = """
        SELECT id, primary_label_el, primary_label_en, mime_type, el_source
        FROM symbols
        WHERE TRIM(primary_label_el) != ''
        ORDER BY
            CASE el_source
                WHEN 'override' THEN 0
                WHEN 'upstream' THEN 1
                WHEN 'omw' THEN 2
                ELSE 3
            END,
            primary_label_el ASC
        LIMIT ?
    """

    fun escapeLikePattern(token: String): String = token
        .replace("\\", "\\\\")
        .replace("%", "\\%")
        .replace("_", "\\_")

    fun buildLikeFallbackSelection(rawQuery: String, limit: Int): Pair<Array<String>, List<String>>? {
        val tokens = GreekQueryNormalizer.tokenize(rawQuery)
        if (tokens.isEmpty()) return null
        val fetchLimit = if (tokens.size > 1) limit * 4 else limit
        val primaryPattern = "%${escapeLikePattern(tokens.first())}%"
        return arrayOf(primaryPattern, fetchLimit.toString()) to tokens
    }
}

/**
 * Offline read-only SQLite + FTS5 symbol search and lazy BLOB reader across installed packs.
 * Opens packs strictly with `SQLiteDatabase.OPEN_READONLY`, uses strictly fixed parameterized SQL
 * statements with all user input bound via `selectionArgs`, and sorts by provenance tier.
 */
class SymbolRepository(
    private val sqliteFileProvider: (packId: String) -> File
) {
    private val dbLock = Any()
    private val openDbs: MutableMap<String, SQLiteDatabase> = mutableMapOf()

    suspend fun search(
        query: String,
        packFilter: String? = null,
        limit: Int = DEFAULT_SEARCH_LIMIT
    ): List<SymbolSearchHit> = withContext(Dispatchers.IO) {
        val candidatePacks = if (packFilter != null) {
            listOf(packFilter)
        } else {
            SymbolPackCatalog.ALL_PACKS.map { it.packId }
        }

        val fetchLimit = maxOf(limit, MIN_RANKING_FETCH_LIMIT)
        val combined = mutableListOf<SymbolSearchHit>()

        for (packId in candidatePacks) {
            val db = openReadOnly(packId) ?: continue
            val hits = querySingleDb(db, packId, query, fetchLimit)
            combined.addAll(hits)
        }

        val normQuery = GreekQueryNormalizer.normalize(query)
        if (normQuery.isEmpty()) {
            combined.take(limit)
        } else {
            val disambiguationRule = GreekSymbolMatcherRules.ruleFor(query)
            combined
                .sortedWith(
                    compareBy<SymbolSearchHit> { hit ->
                        if (GreekSymbolMatcherRules.isRejectedByRule(hit, disambiguationRule)) 1 else 0
                    }.thenBy { hit ->
                        GreekSymbolMatcherRules.matchTier(normQuery, hit)
                    }.thenBy { hit ->
                        GreekQueryNormalizer.provenanceRank(hit.elSource)
                    }.thenBy { hit ->
                        hit.primaryLabelEl.length
                    }
                )
                .take(limit)
        }
    }

    suspend fun loadBlob(packId: String, symbolId: String): SymbolBlobPayload? =
        withContext(Dispatchers.IO) {
            val db = openReadOnly(packId) ?: return@withContext null
            runCatching {
                db.rawQuery(
                    """
                    SELECT s.mime_type, b.data
                    FROM symbols s
                    JOIN symbol_blobs b ON b.symbol_id = s.id
                    WHERE s.id = ?
                    LIMIT 1
                    """.trimIndent(),
                    arrayOf(symbolId)
                ).use { cursor ->
                    if (!cursor.moveToFirst()) return@use null
                    val mime = cursor.getString(0) ?: return@use null
                    val bytes = cursor.getBlob(1) ?: return@use null
                    SymbolBlobPayload(mimeType = mime, data = bytes)
                }
            }.getOrNull()
        }

    fun closePack(packId: String) {
        synchronized(dbLock) {
            openDbs.remove(packId)?.let { db ->
                runCatching { db.close() }
            }
        }
    }

    fun closeAll() {
        synchronized(dbLock) {
            openDbs.values.forEach { db ->
                runCatching { db.close() }
            }
            openDbs.clear()
        }
    }

    private fun openReadOnly(packId: String): SQLiteDatabase? {
        synchronized(dbLock) {
            val existing = openDbs[packId]
            if (existing != null && existing.isOpen) {
                return existing
            }
            val file = sqliteFileProvider(packId)
            if (!file.isFile || file.length() <= 4096L) {
                openDbs.remove(packId)
                return null
            }
            return runCatching {
                val db = SQLiteDatabase.openDatabase(
                    file.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY
                )
                openDbs[packId] = db
                db
            }.getOrNull()
        }
    }

    private fun querySingleDb(
        db: SQLiteDatabase,
        packId: String,
        rawQuery: String,
        limit: Int
    ): List<SymbolSearchHit> {
        val ftsMatch = GreekQueryNormalizer.buildFtsPrefixMatch(rawQuery)
        if (ftsMatch.isEmpty()) {
            return queryFeaturedDefaults(db, packId, limit)
        }

        return try {
            queryWithFts5(db, packId, ftsMatch, limit)
        } catch (_: SQLiteException) {
            queryWithLikeFallback(db, packId, rawQuery, limit)
        }
    }

    private fun queryWithFts5(
        db: SQLiteDatabase,
        packId: String,
        ftsMatch: String,
        limit: Int
    ): List<SymbolSearchHit> {
        val results = mutableListOf<SymbolSearchHit>()
        db.rawQuery(SymbolSearchSql.FTS5_QUERY, arrayOf(ftsMatch, limit.toString())).use { cursor ->
            while (cursor.moveToNext()) {
                results.add(
                    SymbolSearchHit(
                        packId = packId,
                        symbolId = cursor.getString(0),
                        primaryLabelEl = cursor.getString(1) ?: "",
                        primaryLabelEn = cursor.getString(2) ?: "",
                        mimeType = cursor.getString(3) ?: "",
                        elSource = cursor.getString(4) ?: "none",
                        keywordsEl = cursor.getString(5) ?: ""
                    )
                )
            }
        }
        return results
    }

    private fun queryWithLikeFallback(
        db: SQLiteDatabase,
        packId: String,
        rawQuery: String,
        limit: Int
    ): List<SymbolSearchHit> {
        val (selectionArgs, tokens) = SymbolSearchSql.buildLikeFallbackSelection(rawQuery, limit)
            ?: return emptyList()
        val extraTokens = tokens.drop(1)

        val results = mutableListOf<SymbolSearchHit>()
        runCatching {
            db.rawQuery(SymbolSearchSql.LIKE_FALLBACK_QUERY, selectionArgs).use { cursor ->
                while (cursor.moveToNext() && results.size < limit) {
                    val normalizedSearch = cursor.getString(6) ?: ""
                    if (extraTokens.isNotEmpty() && !extraTokens.all { normalizedSearch.contains(it) }) {
                        continue
                    }
                    results.add(
                        SymbolSearchHit(
                            packId = packId,
                            symbolId = cursor.getString(0),
                            primaryLabelEl = cursor.getString(1) ?: "",
                            primaryLabelEn = cursor.getString(2) ?: "",
                            mimeType = cursor.getString(3) ?: "",
                            elSource = cursor.getString(4) ?: "none",
                            keywordsEl = cursor.getString(5) ?: ""
                        )
                    )
                }
            }
        }
        return results
    }

    private fun queryFeaturedDefaults(
        db: SQLiteDatabase,
        packId: String,
        limit: Int
    ): List<SymbolSearchHit> {
        val results = mutableListOf<SymbolSearchHit>()
        runCatching {
            db.rawQuery(SymbolSearchSql.FEATURED_DEFAULTS_QUERY, arrayOf(limit.toString())).use { cursor ->
                while (cursor.moveToNext()) {
                    results.add(
                        SymbolSearchHit(
                            packId = packId,
                            symbolId = cursor.getString(0),
                            primaryLabelEl = cursor.getString(1) ?: "",
                            primaryLabelEn = cursor.getString(2) ?: "",
                            mimeType = cursor.getString(3) ?: "",
                            elSource = cursor.getString(4) ?: "none"
                        )
                    )
                }
            }
        }
        return results
    }

    companion object {
        const val DEFAULT_SEARCH_LIMIT = 60
        private const val MIN_RANKING_FETCH_LIMIT = 96
    }
}

package org.hermestalk.aac.language.el

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Offline read-only SQLite Greek morphology lexicon backed by `assets/greek_morphology.db` (Q06).
 *
 * Extracts the bundled SQLite asset once into app-private storage (atomic `.tmp` swap), opens it
 * strictly with `SQLiteDatabase.OPEN_READONLY`, uses fixed parameterized SQL queries, and caches
 * hot lookups in memory so phrase inflection adds near-zero latency.
 */
class SqliteGreekLexicon(
    context: Context,
    private val assetName: String = DEFAULT_ASSET_NAME
) : GreekLexiconLookup {

    private val appContext = context.applicationContext
    private val dbLock = Any()

    @Volatile
    private var database: SQLiteDatabase? = null

    @Volatile
    private var openAttempted: Boolean = false

    private val nounCache = ConcurrentHashMap<String, CachedOptional<GreekNounEntry>>()
    private val verbCache = ConcurrentHashMap<String, CachedOptional<GreekVerbEntry>>()
    private val adjCache = ConcurrentHashMap<String, CachedOptional<GreekAdjectiveEntry>>()
    private val closedCache = ConcurrentHashMap<String, CachedOptional<GreekClosedWordEntry>>()

    override fun lookupNoun(word: String): GreekNounEntry? {
        val key = GreekMorphologyNormalizer.normalizeKey(word)
        if (key.isEmpty()) return null
        nounCache[key]?.let { return it.value }
        val db = getOrOpenDatabase() ?: return null
        val direct = queryNounByKey(db, key)
            ?: resolveAlias(db, key, "NOUN")?.let { target -> queryNounByKey(db, target) }
        nounCache[key] = CachedOptional(direct)
        return direct
    }

    override fun lookupVerb(word: String): GreekVerbEntry? {
        val key = GreekMorphologyNormalizer.normalizeKey(word)
        if (key.isEmpty()) return null
        verbCache[key]?.let { return it.value }
        val db = getOrOpenDatabase() ?: return null
        val direct = queryVerbByKey(db, key)
            ?: resolveAlias(db, key, "VERB")?.let { target -> queryVerbByKey(db, target) }
        verbCache[key] = CachedOptional(direct)
        return direct
    }

    override fun lookupAdjective(word: String): GreekAdjectiveEntry? {
        val key = GreekMorphologyNormalizer.normalizeKey(word)
        if (key.isEmpty()) return null
        adjCache[key]?.let { return it.value }
        val db = getOrOpenDatabase() ?: return null
        val direct = queryAdjectiveByKey(db, key)
            ?: resolveAlias(db, key, "ADJ")?.let { target -> queryAdjectiveByKey(db, target) }
        adjCache[key] = CachedOptional(direct)
        return direct
    }

    override fun lookupClosedWord(word: String): GreekClosedWordEntry? {
        val key = GreekMorphologyNormalizer.normalizeKey(word)
        if (key.isEmpty()) return null
        closedCache[key]?.let { return it.value }
        val db = getOrOpenDatabase() ?: return null
        val direct = queryClosedWordByKey(db, key)
        closedCache[key] = CachedOptional(direct)
        return direct
    }

    override fun close() {
        synchronized(dbLock) {
            runCatching { database?.close() }
            database = null
            openAttempted = false
        }
    }

    private fun getOrOpenDatabase(): SQLiteDatabase? {
        database?.takeIf { it.isOpen }?.let { return it }
        if (openAttempted) return database
        synchronized(dbLock) {
            database?.takeIf { it.isOpen }?.let { return it }
            if (openAttempted) return database
            openAttempted = true
            val dbFile = ensureExtractedAsset() ?: return null
            database = runCatching {
                SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
                )
            }.getOrNull()
            return database
        }
    }

    private fun ensureExtractedAsset(): File? = runCatching {
        val dir = File(appContext.filesDir, "lexicon").apply { mkdirs() }
        val target = File(dir, EXTRACTED_DB_FILENAME)
        if (target.isFile && target.length() > MIN_VALID_DB_BYTES) {
            return@runCatching target
        }
        val tmp = File(dir, "$EXTRACTED_DB_FILENAME.tmp")
        appContext.assets.open(assetName).use { input ->
            tmp.outputStream().use { output ->
                input.copyTo(output, bufferSize = 32 * 1024)
            }
        }
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
        target
    }.getOrNull()

    private fun resolveAlias(db: SQLiteDatabase, aliasKey: String, expectedPos: String): String? {
        return runCatching {
            db.rawQuery(
                "SELECT target_key FROM alias_map WHERE alias_key = ? AND pos = ? LIMIT 1",
                arrayOf(aliasKey, expectedPos)
            ).use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()
    }

    private fun queryNounByKey(db: SQLiteDatabase, key: String): GreekNounEntry? {
        return runCatching {
            db.rawQuery(
                "SELECT norm_key, lemma, gender, is_animate_person, nom_sg, acc_sg, nom_pl, acc_pl, diminutive " +
                    "FROM nouns WHERE norm_key = ? LIMIT 1",
                arrayOf(key)
            ).use { c ->
                if (!c.moveToFirst()) return@use null
                GreekNounEntry(
                    normKey = c.getString(0),
                    lemma = c.getString(1),
                    gender = parseGender(c.getString(2)),
                    isAnimatePerson = c.getInt(3) != 0,
                    nomSg = c.getString(4),
                    accSg = c.getString(5),
                    nomPl = c.getString(6),
                    accPl = c.getString(7),
                    diminutive = if (c.isNull(8)) null else c.getString(8)
                )
            }
        }.getOrNull()
    }

    private fun queryVerbByKey(db: SQLiteDatabase, key: String): GreekVerbEntry? {
        return runCatching {
            db.rawQuery(
                "SELECT norm_key, lemma, is_control, pres_1s, pres_2s, pres_3s, pres_1p, pres_3p, " +
                    "past_1s, past_2s, past_3s, past_1p, past_3p, dep_1s, dep_2s, dep_3s, dep_1p, dep_3p, imp_2s " +
                    "FROM verbs WHERE norm_key = ? LIMIT 1",
                arrayOf(key)
            ).use { c ->
                if (!c.moveToFirst()) return@use null
                GreekVerbEntry(
                    normKey = c.getString(0),
                    lemma = c.getString(1),
                    isControl = c.getInt(2) != 0,
                    pres1s = c.getString(3),
                    pres2s = c.getString(4),
                    pres3s = c.getString(5),
                    pres1p = c.getString(6),
                    pres3p = c.getString(7),
                    past1s = c.getString(8),
                    past2s = c.getString(9),
                    past3s = c.getString(10),
                    past1p = c.getString(11),
                    past3p = c.getString(12),
                    dep1s = c.getString(13),
                    dep2s = c.getString(14),
                    dep3s = c.getString(15),
                    dep1p = c.getString(16),
                    dep3p = c.getString(17),
                    imp2s = c.getString(18)
                )
            }
        }.getOrNull()
    }

    private fun queryAdjectiveByKey(db: SQLiteDatabase, key: String): GreekAdjectiveEntry? {
        return runCatching {
            db.rawQuery(
                "SELECT norm_key, lemma, m_nom_sg, m_acc_sg, m_nom_pl, m_acc_pl, " +
                    "f_nom_sg, f_acc_sg, f_nom_pl, f_acc_pl, n_nom_sg, n_acc_sg, n_nom_pl, n_acc_pl " +
                    "FROM adjectives WHERE norm_key = ? LIMIT 1",
                arrayOf(key)
            ).use { c ->
                if (!c.moveToFirst()) return@use null
                GreekAdjectiveEntry(
                    normKey = c.getString(0),
                    lemma = c.getString(1),
                    mNomSg = c.getString(2),
                    mAccSg = c.getString(3),
                    mNomPl = c.getString(4),
                    mAccPl = c.getString(5),
                    fNomSg = c.getString(6),
                    fAccSg = c.getString(7),
                    fNomPl = c.getString(8),
                    fAccPl = c.getString(9),
                    nNomSg = c.getString(10),
                    nAccSg = c.getString(11),
                    nNomPl = c.getString(12),
                    nAccPl = c.getString(13)
                )
            }
        }.getOrNull()
    }

    private fun queryClosedWordByKey(db: SQLiteDatabase, key: String): GreekClosedWordEntry? {
        return runCatching {
            db.rawQuery(
                "SELECT norm_key, lemma, pos, person, number, gender, m_form, f_form, n_form " +
                    "FROM closed_words WHERE norm_key = ? LIMIT 1",
                arrayOf(key)
            ).use { c ->
                if (!c.moveToFirst()) return@use null
                GreekClosedWordEntry(
                    normKey = c.getString(0),
                    lemma = c.getString(1),
                    pos = c.getString(2),
                    person = if (c.isNull(3)) null else c.getInt(3),
                    number = if (c.isNull(4)) null else parseNumber(c.getString(4)),
                    gender = if (c.isNull(5)) null else parseGender(c.getString(5)),
                    mForm = if (c.isNull(6)) null else c.getString(6),
                    fForm = if (c.isNull(7)) null else c.getString(7),
                    nForm = if (c.isNull(8)) null else c.getString(8)
                )
            }
        }.getOrNull()
    }

    private fun parseGender(raw: String): GreekGender = when (raw.uppercase()) {
        "M" -> GreekGender.M
        "F" -> GreekGender.F
        else -> GreekGender.N
    }

    private fun parseNumber(raw: String): GreekNumber = when (raw.uppercase()) {
        "PL" -> GreekNumber.PL
        else -> GreekNumber.SG
    }

    private data class CachedOptional<T>(val value: T?)

    companion object {
        const val DEFAULT_ASSET_NAME = "greek_morphology.db"
        private const val EXTRACTED_DB_FILENAME = "greek_morphology_b38_v1.db"
        private const val MIN_VALID_DB_BYTES = 16_384L
    }
}

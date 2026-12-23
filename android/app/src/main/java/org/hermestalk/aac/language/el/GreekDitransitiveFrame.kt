package org.hermestalk.aac.language.el

/**
 * Pure Modern Greek ditransitive transfer-frame matcher and inflector (`G47`).
 *
 * Detects `<transfer_verb> + [explicit_article | numeral] + [adj...] + <inanimate_direct_object> + <animate_recipient>`
 * (e.g. `δίνω + μπάλα + μαμά` -> `δίνω την μπάλα στη μαμά`, `δίνω + δύο + μήλο + μαμά` -> `δίνω δύο μήλα στη μαμά`),
 * preserving tapped tile order and exact per-tile token-to-source-tile indices (`T04`).
 */
internal object GreekDitransitiveFrame {

    data class Match(
        val explicitArticleIdx: Int?,
        val numeralIdx: Int?,
        val adjectiveIndices: List<Int>,
        val objectIdx: Int,
        val recipientIdx: Int
    )

    fun match(
        analyzed: List<AnalyzedPhraseTile>,
        verbIdx: Int,
        explicitArticles: Set<String>,
        hasUpcomingVerb: (Int) -> Boolean
    ): Match? {
        var cursor = verbIdx + 1
        if (cursor + 1 >= analyzed.size) return null

        var explicitArticleIdx: Int? = null
        var numeralIdx: Int? = null
        val first = analyzed[cursor]
        if (!first.isLocked && !first.input.hasCustomAudio) {
            when {
                first.isGreekWord && first.normKey in explicitArticles -> {
                    explicitArticleIdx = cursor
                    cursor++
                }
                first.closedWord?.pos == "NUM" -> {
                    numeralIdx = cursor
                    cursor++
                }
            }
        }

        val adjIndices = mutableListOf<Int>()
        while (cursor < analyzed.size && adjIndices.size < 2) {
            val cand = analyzed[cursor]
            if (!cand.isLocked && !cand.input.hasCustomAudio && cand.adj != null && cand.noun == null) {
                adjIndices.add(cursor)
                cursor++
            } else {
                break
            }
        }

        val objIdx = cursor
        val recIdx = objIdx + 1
        if (recIdx >= analyzed.size) return null

        val obj = analyzed[objIdx]
        val rec = analyzed[recIdx]
        if (obj.isLocked || obj.input.hasCustomAudio || rec.isLocked || rec.input.hasCustomAudio) return null
        val objNoun = obj.noun ?: return null
        val recNoun = rec.noun ?: return null
        if (objNoun.isAnimatePerson) return null
        if (!GreekAgreementHelpers.isAnimateRecipient(recNoun)) return null
        if (hasUpcomingVerb(recIdx + 1)) return null

        return Match(explicitArticleIdx, numeralIdx, adjIndices, objIdx, recIdx)
    }

    fun apply(
        analyzed: List<AnalyzedPhraseTile>,
        match: Match,
        perTileWords: Array<MutableList<String>>
    ) {
        val objTile = analyzed[match.objectIdx]
        val objNoun = objTile.noun!!
        val numClosed = match.numeralIdx?.let { analyzed[it].closedWord }
        val explicitArtKey = match.explicitArticleIdx?.let { analyzed[it].normKey }
        val objPlural = when {
            numClosed != null -> numClosed.number == GreekNumber.PL
            explicitArtKey != null && GreekAgreementHelpers.isPluralDefiniteArticleKey(explicitArtKey) -> true
            else -> objTile.isInputPluralNoun
        }

        val objForm = if (objPlural) objNoun.accPl else objNoun.accSg
        val adjForms = match.adjectiveIndices.map { adjIdx ->
            GreekAgreementHelpers.inflectAdjective(analyzed[adjIdx].adj!!, objNoun.gender, objPlural, isObject = true)
        }
        val firstNpWord = adjForms.firstOrNull() ?: objForm

        if (match.explicitArticleIdx != null) {
            perTileWords[match.explicitArticleIdx].add(
                GreekAgreementHelpers.accusativeArticle(objNoun.gender, objPlural, firstNpWord)
            )
        }
        if (match.numeralIdx != null && numClosed != null) {
            perTileWords[match.numeralIdx].add(
                GreekAgreementHelpers.agreeNumeralWithNoun(numClosed, objNoun.gender, isObject = true)
            )
        }

        val hasExplicitDeterminer = match.explicitArticleIdx != null || match.numeralIdx != null
        if (!hasExplicitDeterminer) {
            val targetTileIdx = match.adjectiveIndices.firstOrNull() ?: match.objectIdx
            perTileWords[targetTileIdx].add(
                GreekAgreementHelpers.accusativeArticle(objNoun.gender, objPlural, firstNpWord)
            )
        }
        match.adjectiveIndices.forEachIndexed { idx, adjTileIdx ->
            perTileWords[adjTileIdx].add(adjForms[idx])
        }
        perTileWords[match.objectIdx].add(objForm)

        val recTile = analyzed[match.recipientIdx]
        val recNoun = recTile.noun!!
        val recPlural = recTile.isInputPluralNoun
        val recForm = if (recPlural) recNoun.accPl else recNoun.accSg
        perTileWords[match.recipientIdx].add(
            GreekAgreementHelpers.contractedSeAccusativeArticle(recNoun.gender, recPlural, recForm)
        )
        perTileWords[match.recipientIdx].add(recForm)
    }
}

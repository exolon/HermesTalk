package org.hermestalk.aac.language.el

/**
 * Silent, non-destructive phrase-level Modern Greek inflector for AAC Message Strips (D03 / Q06).
 *
 * Rules aligned with clinical AAC guidance:
 * 1. Bare singular requests default to bare accusative with NO guessed articles (`θέλω μήλο`, `θέλω σκύλο`).
 * 2. Natural definite articles + case on kinship/animate person roles (`η μαμά παίζει`, `θέλω τη μαμά`,
 *    `βλέπω τον μπαμπά`).
 * 3. Syntactic `να` + subjunctive between modal/control verbs and a second verb (`θέλω να παίξω`,
 *    `θέλω να φάω`, `μπορώ να πιω`, `πάω να κοιμηθώ`). Never inserts missing verbs (`θέλω σπίτι`).
 * 4. Subject person/number agreement (`εμείς πάμε`, `εσύ θέλεις`, `η μαμά έρχεται`) and single-tap
 *    context-word tense shifts (`χθες έπαιξα`, `αύριο θα πάω`, `χθες η μαμά ήρθε`).
 * 5. Number/quantifier plural & gender agreement (`δύο αυτοκίνητα`, `τρία μήλα`, `πολλά παιχνίδια`,
 *    `ένα μήλο`, `μία μπάλα`, `ένας σκύλος`).
 * 6. Preserves tile order, English/foreign pass-through, `F01` custom audio slots, and locked
 *    long-press selections, while emitting an exact `tokenToSourceTileIndex` map for word highlighting.
 */
internal data class AnalyzedPhraseTile(
    val index: Int,
    val input: PhraseTileInput,
    val rawTrimmed: String,
    val normKey: String,
    val isGreekWord: Boolean,
    val isLocked: Boolean,
    val closedWord: GreekClosedWordEntry?,
    val verb: GreekVerbEntry?,
    val noun: GreekNounEntry?,
    val adj: GreekAdjectiveEntry?,
    val isInputPluralNoun: Boolean
)

class GreekPhraseInflector(
    private val lexicon: GreekLexiconLookup
) {

    fun inflect(
        tiles: List<PhraseTileInput>,
        autoInflectEnabled: Boolean = true
    ): InflectedPhraseResult {
        if (tiles.isEmpty()) {
            return InflectedPhraseResult(
                spokenText = "",
                spokenTokens = emptyList(),
                tokenToSourceTileIndex = emptyList(),
                perTileSpokenText = emptyList()
            )
        }
        if (!autoInflectEnabled) {
            return buildLiteralResult(tiles)
        }

        val analyzed = tiles.mapIndexed { idx, tile -> analyzeTile(idx, tile) }

        val perTileWords = Array(tiles.size) { mutableListOf<String>() }
        var activeTense = GreekTense.PRESENT
        var subjectPerson = 1
        var subjectNumber = GreekNumber.SG
        var hasSeenVerb = false
        var lastVerbIsCopula = false
        var expectSubjunctiveVerb = false
        var hasExplicitParticleBeforeNext = false

        var i = 0
        while (i < analyzed.size) {
            val item = analyzed[i]

            // 1. Custom audio tiles & explicitly locked long-press forms pass through untouched
            if (item.input.hasCustomAudio) {
                perTileWords[i].add(item.rawTrimmed)
                expectSubjunctiveVerb = false
                hasExplicitParticleBeforeNext = false
                i++
                continue
            }
            if (item.isLocked) {
                val lockedWords = item.input.lockedInflectedForm!!.trim().split(WHITESPACE_RE).filter { it.isNotEmpty() }
                perTileWords[i].addAll(lockedWords)
                if (item.verb != null) {
                    hasSeenVerb = true
                    lastVerbIsCopula = item.verb.normKey == "ειμαι"
                    expectSubjunctiveVerb = item.verb.isControl
                } else {
                    expectSubjunctiveVerb = false
                }
                hasExplicitParticleBeforeNext = false
                i++
                continue
            }

            // 2. Non-Greek / English / multi-word / empty tiles pass through unchanged
            if (!item.isGreekWord) {
                if (item.rawTrimmed.isNotEmpty()) {
                    perTileWords[i].add(item.rawTrimmed)
                }
                hasExplicitParticleBeforeNext = false
                i++
                continue
            }

            // 3. Explicit Greek particles (`να`, `θα`, articles)
            if (item.normKey == "να") {
                perTileWords[i].add(item.rawTrimmed)
                expectSubjunctiveVerb = true
                hasExplicitParticleBeforeNext = true
                i++
                continue
            }
            if (item.normKey == "θα") {
                perTileWords[i].add(item.rawTrimmed)
                activeTense = GreekTense.FUTURE
                hasExplicitParticleBeforeNext = true
                i++
                continue
            }
            if (item.normKey in EXPLICIT_ARTICLES) {
                val nextTile = analyzed.getOrNull(i + 1)
                // Guard against duplicate consecutive article tiles (`το + το + μήλο`) or locked article forms (`το + "το μήλο"`)
                if (nextTile != null && !nextTile.input.hasCustomAudio) {
                    val nextIsArticle = nextTile.isGreekWord && !nextTile.isLocked && nextTile.normKey in EXPLICIT_ARTICLES
                    val nextLockedHasDet = nextTile.isLocked &&
                        GreekAgreementHelpers.startsWithGreekDeterminer(nextTile.input.lockedInflectedForm.orEmpty())
                    if (nextIsArticle || nextLockedHasDet) {
                        i++
                        continue
                    }
                }
                val nextNounIdx = findFollowingNounIndex(analyzed, i + 1)
                val targetNounTile = nextNounIdx?.let { analyzed[it] }
                val targetNoun = targetNounTile?.noun
                if (nextNounIdx != null && targetNoun != null) {
                    val isPlural = GreekAgreementHelpers.isPluralDefiniteArticleKey(item.normKey) ||
                        targetNounTile.isInputPluralNoun
                    val isObject = hasSeenVerb && !lastVerbIsCopula
                    val adjForms = ((i + 1) until nextNounIdx).map { mid ->
                        val adjEntry = analyzed[mid].adj
                        if (adjEntry != null && !analyzed[mid].isLocked && !analyzed[mid].input.hasCustomAudio) {
                            GreekAgreementHelpers.inflectAdjective(adjEntry, targetNoun.gender, isPlural, isObject)
                        } else {
                            analyzed[mid].rawTrimmed
                        }
                    }
                    val nounWord = when {
                        isPlural && isObject -> targetNoun.accPl
                        isPlural -> targetNoun.nomPl
                        isObject -> targetNoun.accSg
                        else -> targetNoun.nomSg
                    }
                    val firstFollowingWord = adjForms.firstOrNull { it.isNotEmpty() } ?: nounWord
                    val agreedArticle = if (isObject) {
                        GreekAgreementHelpers.accusativeArticle(targetNoun.gender, isPlural, firstFollowingWord)
                    } else {
                        GreekAgreementHelpers.nominativeArticle(targetNoun.gender, isPlural)
                    }
                    perTileWords[i].add(agreedArticle)
                    adjForms.forEachIndexed { offset, form ->
                        if (form.isNotEmpty()) {
                            perTileWords[i + 1 + offset].add(form)
                        }
                    }
                    perTileWords[nextNounIdx].add(nounWord)
                    if (!hasSeenVerb) {
                        subjectPerson = 3
                        subjectNumber = if (isPlural) GreekNumber.PL else GreekNumber.SG
                    }
                    expectSubjunctiveVerb = false
                    hasExplicitParticleBeforeNext = false
                    i = nextNounIdx + 1
                    continue
                }
                perTileWords[i].add(item.rawTrimmed)
                hasExplicitParticleBeforeNext = true
                i++
                continue
            }

            // 4. Temporal context words drive tense on single tap
            if (item.normKey in PAST_MARKERS) {
                activeTense = GreekTense.PAST
                perTileWords[i].add(item.rawTrimmed)
                hasExplicitParticleBeforeNext = false
                i++
                continue
            }
            if (item.normKey in FUTURE_MARKERS) {
                activeTense = GreekTense.FUTURE
                perTileWords[i].add(item.rawTrimmed)
                hasExplicitParticleBeforeNext = false
                i++
                continue
            }

            // 5. Subject pronouns drive verb person & number
            if (item.closedWord?.pos == "PRON") {
                if (!hasSeenVerb) {
                    subjectPerson = item.closedWord.person ?: 1
                    subjectNumber = item.closedWord.number ?: GreekNumber.SG
                }
                perTileWords[i].add(item.rawTrimmed)
                hasExplicitParticleBeforeNext = false
                i++
                continue
            }

            // 6. Numerals & quantifiers (`δύο`, `τρία`, `πολλά`, `ένα`/`μία`/`ένας`) + following noun
            if (item.closedWord?.pos == "NUM") {
                val nextNounIdx = findFollowingNounIndex(analyzed, i + 1)
                val targetNoun = nextNounIdx?.let { analyzed[it].noun }
                val numWord = if (targetNoun != null) {
                    GreekAgreementHelpers.agreeNumeralWithNoun(item.closedWord, targetNoun.gender, isObject = hasSeenVerb && !lastVerbIsCopula)
                } else {
                    item.rawTrimmed
                }
                perTileWords[i].add(numWord)

                if (nextNounIdx != null && targetNoun != null) {
                    val forcePlural = item.closedWord.number == GreekNumber.PL
                    val isObject = hasSeenVerb && !lastVerbIsCopula
                    // Inflect any intervening adjective(s) and the target noun together
                    for (mid in (i + 1) until nextNounIdx) {
                        val adjEntry = analyzed[mid].adj
                        if (adjEntry != null && !analyzed[mid].isLocked && !analyzed[mid].input.hasCustomAudio) {
                            perTileWords[mid].add(
                                GreekAgreementHelpers.inflectAdjective(adjEntry, targetNoun.gender, forcePlural, isObject)
                            )
                        } else if (analyzed[mid].rawTrimmed.isNotEmpty()) {
                            perTileWords[mid].add(analyzed[mid].rawTrimmed)
                        }
                    }
                    val nounWord = when {
                        forcePlural && isObject -> targetNoun.accPl
                        forcePlural -> targetNoun.nomPl
                        isObject -> targetNoun.accSg
                        else -> targetNoun.nomSg
                    }
                    perTileWords[nextNounIdx].add(nounWord)
                    if (!hasSeenVerb) {
                        subjectPerson = 3
                        subjectNumber = if (forcePlural) GreekNumber.PL else GreekNumber.SG
                    }
                    i = nextNounIdx + 1
                    hasExplicitParticleBeforeNext = false
                    continue
                }
                hasExplicitParticleBeforeNext = false
                i++
                continue
            }

            // 7. Verbs (with syntactic `να`, tense shifts, and subject person/number agreement)
            if (item.normKey in COPULA_SURFACE_FORMS && item.verb == null) {
                perTileWords[i].add(item.rawTrimmed)
                hasSeenVerb = true
                lastVerbIsCopula = true
                expectSubjunctiveVerb = false
                hasExplicitParticleBeforeNext = false
                i++
                continue
            }
            val verb = item.verb
            if (verb != null) {
                val hasGrammaticalTrigger = expectSubjunctiveVerb ||
                    activeTense != GreekTense.PRESENT ||
                    subjectPerson != 1 ||
                    subjectNumber != GreekNumber.SG
                val isTileCanonicalLemma = item.normKey == verb.normKey ||
                    item.normKey == GreekMorphologyNormalizer.normalizeKey(verb.pres1s)

                if (!isTileCanonicalLemma && !hasGrammaticalTrigger) {
                    // Preserve standalone starter imperatives/past tiles (e.g. `σταμάτα`, `έλα`, `άνοιξε`, `κουράστηκα`)
                    perTileWords[i].add(item.rawTrimmed)
                } else if (expectSubjunctiveVerb) {
                    if (!hasExplicitParticleBeforeNext) {
                        perTileWords[i].add("να")
                    }
                    perTileWords[i].add(GreekAgreementHelpers.conjugateDependent(verb, subjectPerson, subjectNumber))
                } else if (activeTense == GreekTense.PAST) {
                    perTileWords[i].add(GreekAgreementHelpers.conjugatePast(verb, subjectPerson, subjectNumber))
                } else if (activeTense == GreekTense.FUTURE) {
                    if (!hasExplicitParticleBeforeNext) {
                        perTileWords[i].add("θα")
                    }
                    val futureForm = if (verb.normKey in STATIVE_FUTURE_PRESENT_VERBS) {
                        GreekAgreementHelpers.conjugatePresent(verb, subjectPerson, subjectNumber)
                    } else {
                        GreekAgreementHelpers.conjugateDependent(verb, subjectPerson, subjectNumber)
                    }
                    perTileWords[i].add(futureForm)
                } else {
                    perTileWords[i].add(GreekAgreementHelpers.conjugatePresent(verb, subjectPerson, subjectNumber))
                }

                hasSeenVerb = true
                lastVerbIsCopula = verb.normKey == "ειμαι"
                expectSubjunctiveVerb = verb.isControl && hasUpcomingVerb(analyzed, i + 1)
                hasExplicitParticleBeforeNext = false

                // G47: Ditransitive transfer frame: <transfer_verb> + <inanimate_direct_object> + <animate_recipient>
                if (!expectSubjunctiveVerb && GreekAgreementHelpers.isTransferVerb(verb)) {
                    val ditransitive = GreekDitransitiveFrame.match(
                        analyzed = analyzed,
                        verbIdx = i,
                        explicitArticles = EXPLICIT_ARTICLES,
                        hasUpcomingVerb = { nextIdx -> hasUpcomingVerb(analyzed, nextIdx) }
                    )
                    if (ditransitive != null) {
                        GreekDitransitiveFrame.apply(analyzed, ditransitive, perTileWords)
                        i = ditransitive.recipientIdx + 1
                        continue
                    }
                }
                i++
                continue
            }

            // 8. Adjective immediately preceding a noun -> agree in gender/number/case
            val adj = item.adj
            if (adj != null && item.noun == null) {
                val next = analyzed.getOrNull(i + 1)
                if (next?.noun != null && !next.isLocked && !next.input.hasCustomAudio) {
                    val plural = next.isInputPluralNoun
                    perTileWords[i].add(GreekAgreementHelpers.inflectAdjective(adj, next.noun.gender, plural, isObject = hasSeenVerb && !lastVerbIsCopula))
                    hasExplicitParticleBeforeNext = false
                    i++
                    continue
                }
            }

            // 9. Nouns (animate person roles get natural Greek articles; copula `είμαι`/`είναι` takes nominative;
            //    inanimate objects after transitive verbs stay bare accusative)
            val noun = item.noun
            if (noun != null) {
                val isBeforeVerb = !hasSeenVerb && hasUpcomingVerb(analyzed, i + 1)
                val isPlural = item.isInputPluralNoun
                if (isBeforeVerb) {
                    subjectPerson = 3
                    subjectNumber = if (isPlural) GreekNumber.PL else GreekNumber.SG
                    val form = if (isPlural) noun.nomPl else noun.nomSg
                    if (noun.isAnimatePerson && !hasExplicitParticleBeforeNext) {
                        perTileWords[i].add(GreekAgreementHelpers.nominativeArticle(noun.gender, isPlural))
                    }
                    perTileWords[i].add(form)
                } else if (hasSeenVerb && lastVerbIsCopula) {
                    val form = if (isPlural) noun.nomPl else noun.nomSg
                    if (noun.isAnimatePerson && !hasExplicitParticleBeforeNext) {
                        perTileWords[i].add(GreekAgreementHelpers.nominativeArticle(noun.gender, isPlural))
                    }
                    perTileWords[i].add(form)
                } else if (hasSeenVerb) {
                    val form = if (isPlural) noun.accPl else noun.accSg
                    if (noun.isAnimatePerson && !hasExplicitParticleBeforeNext) {
                        perTileWords[i].add(GreekAgreementHelpers.accusativeArticle(noun.gender, isPlural, form))
                    }
                    perTileWords[i].add(form)
                } else {
                    perTileWords[i].add(item.rawTrimmed)
                }
                expectSubjunctiveVerb = false
                hasExplicitParticleBeforeNext = false
                i++
                continue
            }

            // 10. Unlisted / adverb / fallback passthrough
            perTileWords[i].add(item.rawTrimmed)
            hasExplicitParticleBeforeNext = false
            i++
        }

        val spokenTokens = mutableListOf<String>()
        val tokenToTile = mutableListOf<Int>()
        val perTileJoined = ArrayList<String>(tiles.size)
        for (idx in tiles.indices) {
            val words = perTileWords[idx]
            perTileJoined.add(words.joinToString(" "))
            for (w in words) {
                spokenTokens.add(w)
                tokenToTile.add(idx)
            }
        }
        return InflectedPhraseResult(
            spokenText = spokenTokens.joinToString(" "),
            spokenTokens = spokenTokens,
            tokenToSourceTileIndex = tokenToTile,
            perTileSpokenText = perTileJoined
        )
    }

    private fun analyzeTile(index: Int, input: PhraseTileInput): AnalyzedPhraseTile {
        val raw = input.text.trim()
        val isLocked = !input.lockedInflectedForm.isNullOrBlank()
        val isExplicitEnglish = input.languageHint?.lowercase()?.startsWith("en") == true
        // Recognize single-letter Greek definite articles `ο` / `η` (excluding accented conjunction `ή` = "or")
        val lowerRaw = raw.lowercase()
        val isSingleLetterArticle = !isExplicitEnglish && (lowerRaw == "ο" || lowerRaw == "η")
        val isGreekWord = isSingleLetterArticle || (!isExplicitEnglish && GreekMorphologyNormalizer.isSingleGreekWord(raw))
        val norm = if (isGreekWord) GreekMorphologyNormalizer.normalizeKey(raw) else ""

        if (!isGreekWord || input.hasCustomAudio) {
            return AnalyzedPhraseTile(index, input, raw, norm, false, isLocked, null, null, null, null, false)
        }
        if (GreekInvariables.isInvariableKey(norm)) {
            return AnalyzedPhraseTile(index, input, raw, norm, true, isLocked, null, null, null, null, false)
        }
        val closed = lexicon.lookupClosedWord(raw) ?: if (norm == "εναν") INDEFINITE_ONE_CLOSED_ENTRY else null
        val verb = if (closed == null) lexicon.lookupVerb(raw) ?: GreekFallbackRules.inferConservativeVerb(raw) else null
        val noun = if (closed == null && verb == null) {
            lexicon.lookupNoun(raw) ?: GreekFallbackRules.inferConservativeNoun(raw)
        } else {
            null
        }
        val adj = if (closed == null && verb == null) lexicon.lookupAdjective(raw) else null
        val isPluralNoun = noun != null &&
            (norm == GreekMorphologyNormalizer.normalizeKey(noun.nomPl) ||
                norm == GreekMorphologyNormalizer.normalizeKey(noun.accPl)) &&
            norm != GreekMorphologyNormalizer.normalizeKey(noun.nomSg)

        return AnalyzedPhraseTile(index, input, raw, norm, true, isLocked, closed, verb, noun, adj, isPluralNoun)
    }

    private fun buildLiteralResult(tiles: List<PhraseTileInput>): InflectedPhraseResult {
        val tokens = mutableListOf<String>()
        val mapping = mutableListOf<Int>()
        val perTile = ArrayList<String>(tiles.size)
        tiles.forEachIndexed { idx, tile ->
            val effective = (tile.lockedInflectedForm ?: tile.text).trim()
            perTile.add(effective)
            val split = effective.split(WHITESPACE_RE).filter { it.isNotEmpty() }
            for (w in split) {
                tokens.add(w)
                mapping.add(idx)
            }
        }
        return InflectedPhraseResult(
            spokenText = tokens.joinToString(" "),
            spokenTokens = tokens,
            tokenToSourceTileIndex = mapping,
            perTileSpokenText = perTile
        )
    }

    private fun findFollowingNounIndex(analyzed: List<AnalyzedPhraseTile>, startIdx: Int): Int? {
        var idx = startIdx
        while (idx < analyzed.size && idx <= startIdx + 2) {
            val cand = analyzed[idx]
            if (cand.isLocked || cand.input.hasCustomAudio) return null
            if (cand.noun != null) return idx
            if (cand.adj != null) {
                idx++
                continue
            }
            return null
        }
        return null
    }

    private fun hasUpcomingVerb(analyzed: List<AnalyzedPhraseTile>, startIdx: Int): Boolean {
        for (k in startIdx until analyzed.size) {
            val cand = analyzed[k]
            if (cand.input.hasCustomAudio) return false
            if (cand.verb != null) return true
            if (cand.normKey in PAST_MARKERS || cand.normKey in FUTURE_MARKERS || cand.normKey == "να" || cand.normKey == "θα") {
                continue
            }
            if (cand.noun?.isAnimatePerson == true || cand.closedWord?.pos == "PRON") {
                continue
            }
            return false
        }
        return false
    }

    companion object {
        private val WHITESPACE_RE = Regex("\\s+")
        private val PAST_MARKERS = setOf("χθεσ", "εχθεσ", "πριν", "προχθεσ", "περυσι")
        private val FUTURE_MARKERS = setOf("αυριο", "μετα", "αργοτερα", "συντομα")
        private val EXPLICIT_ARTICLES = setOf("ο", "η", "το", "οι", "τα", "τον", "την", "τη", "τουσ", "τισ")
        private val STATIVE_FUTURE_PRESENT_VERBS = setOf("θελω", "μπορω", "ξερω", "εχω", "ειμαι", "πρεπει")
        private val COPULA_SURFACE_FORMS = setOf(
            "ειμαι", "εισαι", "ειναι", "ειμαστε", "ειστε",
            "ημουν", "ημουνα", "ησουν", "ησουνα", "ηταν", "ητανε", "ημασταν", "ησασταν"
        )
        private val INDEFINITE_ONE_CLOSED_ENTRY = GreekClosedWordEntry(
            normKey = "εναν",
            lemma = "ένας",
            pos = "NUM",
            person = null,
            number = GreekNumber.SG,
            gender = GreekGender.M,
            mForm = "ένας",
            fForm = "μία",
            nForm = "ένα"
        )
    }
}

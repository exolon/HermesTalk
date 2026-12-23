package org.hermestalk.aac.language.el

import org.hermestalk.aac.ui.components.TouchActivationMode

/**
 * Pure JVM policy & option builder for the opt-in Long-Press Word Forms Popover (D03).
 *
 * Enforces the hard `F65` safety guard: whenever Touch Activation Mode is Hold-Delay / Dwell
 * (`TOUCH_AND_HOLD`), long-press word forms are automatically suppressed at runtime.
 */
object GreekWordFormsProvider {

    fun isSuppressedByTouchMode(touchActivationMode: TouchActivationMode): Boolean =
        touchActivationMode == TouchActivationMode.TOUCH_AND_HOLD

    fun isLongPressPopoverAllowed(
        longPressWordFormsEnabled: Boolean,
        touchActivationMode: TouchActivationMode,
        isEditMode: Boolean
    ): Boolean {
        if (!longPressWordFormsEnabled) return false
        if (isEditMode) return false
        if (isSuppressedByTouchMode(touchActivationMode)) return false
        return true
    }

    /**
     * Builds 4–6 high-frequency Greek inflected forms strictly for words resolved as inflectable
     * verbs or nouns in the bundled SQLite lexicon (including curated starter overrides).
     *
     * Returns an empty list for invariables, closed words, unknown words, proper nicknames,
     * multi-word/non-Greek tokens, or anything that would rely on deterministic suffix guessing.
     */
    fun formsForWord(
        rawWord: String,
        lexicon: GreekLexiconLookup
    ): List<GreekWordFormOption> {
        val trimmed = rawWord.trim()
        if (GreekInvariables.isInvariable(trimmed)) return emptyList()
        if (lexicon.lookupClosedWord(trimmed) != null) return emptyList()

        // Prefer verb forms when the tile is an inflectable verb in the bundled SQLite lexicon
        val verb = lexicon.lookupVerb(trimmed)
        if (verb != null) {
            return buildVerbForms(verb)
        }

        val noun = lexicon.lookupNoun(trimmed)
        if (noun != null) {
            return buildNounForms(noun)
        }

        return emptyList()
    }

    private fun buildVerbForms(verb: GreekVerbEntry): List<GreekWordFormOption> {
        val candidates = listOf(
            GreekWordFormOption(verb.pres1s, GreekFormLabelKey.VERB_PRES_1S),
            GreekWordFormOption(verb.pres3s, GreekFormLabelKey.VERB_PRES_3S),
            GreekWordFormOption(verb.past1s, GreekFormLabelKey.VERB_PAST_1S),
            GreekWordFormOption("θα ${verb.dep1s}", GreekFormLabelKey.VERB_FUTURE_1S),
            GreekWordFormOption(verb.pres1p, GreekFormLabelKey.VERB_PRES_1P),
            GreekWordFormOption(verb.imp2s, GreekFormLabelKey.VERB_IMPERATIVE)
        )
        return deduplicateByForm(candidates)
    }

    private fun buildNounForms(noun: GreekNounEntry): List<GreekWordFormOption> {
        val indefSg = "${GreekAgreementHelpers.indefiniteAccusativeArticle(noun.gender)} ${noun.accSg}"
        val defSg = "${GreekAgreementHelpers.accusativeArticle(noun.gender, plural = false, nextWord = noun.accSg)} ${noun.accSg}"
        val defPl = "${GreekAgreementHelpers.accusativeArticle(noun.gender, plural = true, nextWord = noun.accPl)} ${noun.accPl}"

        val candidates = buildList {
            add(GreekWordFormOption(noun.nomSg, GreekFormLabelKey.NOUN_NOM_SG))
            if (noun.nomPl != noun.nomSg) {
                add(GreekWordFormOption(noun.nomPl, GreekFormLabelKey.NOUN_NOM_PL))
            }
            add(GreekWordFormOption(indefSg, GreekFormLabelKey.NOUN_INDEF_SG))
            add(GreekWordFormOption(defSg, GreekFormLabelKey.NOUN_DEF_SG))
            if (noun.accPl != noun.accSg) {
                add(GreekWordFormOption(defPl, GreekFormLabelKey.NOUN_DEF_PL))
            }
            val dim = noun.diminutive?.trim()?.takeIf { it.isNotEmpty() }
            if (dim != null) {
                add(GreekWordFormOption(dim, GreekFormLabelKey.NOUN_DIMINUTIVE))
            } else if (noun.accSg != noun.nomSg) {
                add(GreekWordFormOption(noun.accSg, GreekFormLabelKey.NOUN_ACC_SG))
            }
        }
        val unique = deduplicateByForm(candidates).take(MAX_NOUN_FORM_OPTIONS)
        // Only open a popover when there are at least 2 distinct forms to pick from
        return if (unique.size >= 2) unique else emptyList()
    }

    private const val MAX_NOUN_FORM_OPTIONS: Int = 6

    private fun deduplicateByForm(options: List<GreekWordFormOption>): List<GreekWordFormOption> {
        val seen = LinkedHashSet<String>()
        val result = ArrayList<GreekWordFormOption>(options.size)
        for (option in options) {
            val clean = option.form.trim()
            if (clean.isNotEmpty() && seen.add(clean.lowercase())) {
                result.add(option.copy(form = clean))
            }
        }
        return result
    }
}

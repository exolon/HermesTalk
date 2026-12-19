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
     * Builds 4–6 high-frequency Greek inflected forms for a verb or noun tile,
     * or returns an empty list for folders, non-Greek words, or invariable tokens.
     */
    fun formsForWord(
        rawWord: String,
        lexicon: GreekLexiconLookup
    ): List<GreekWordFormOption> {
        val trimmed = rawWord.trim()
        if (!GreekMorphologyNormalizer.isSingleGreekWord(trimmed)) return emptyList()

        // Prefer verb forms when the tile is a Greek verb
        val verb = lexicon.lookupVerb(trimmed) ?: GreekFallbackRules.inferConservativeVerb(trimmed)
        if (verb != null) {
            return buildVerbForms(verb)
        }

        val noun = lexicon.lookupNoun(trimmed) ?: GreekFallbackRules.inferConservativeNoun(trimmed)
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
        val candidates = buildList {
            add(GreekWordFormOption(noun.nomSg, GreekFormLabelKey.NOUN_NOM_SG))
            if (noun.accSg != noun.nomSg) {
                add(GreekWordFormOption(noun.accSg, GreekFormLabelKey.NOUN_ACC_SG))
            }
            if (noun.nomPl != noun.nomSg) {
                add(GreekWordFormOption(noun.nomPl, GreekFormLabelKey.NOUN_NOM_PL))
            }
            if (noun.accPl != noun.nomPl && noun.accPl != noun.accSg) {
                add(GreekWordFormOption(noun.accPl, GreekFormLabelKey.NOUN_ACC_PL))
            }
            val dim = noun.diminutive?.trim()?.takeIf { it.isNotEmpty() }
            if (dim != null) {
                add(GreekWordFormOption(dim, GreekFormLabelKey.NOUN_DIMINUTIVE))
            }
        }
        val unique = deduplicateByForm(candidates)
        // Only open a popover when there are at least 2 distinct forms to pick from
        return if (unique.size >= 2) unique else emptyList()
    }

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

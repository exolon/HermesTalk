"""Unit tests for greek_enricher.py (tier precedence, OMW lookup, and MT quality filters)."""

from __future__ import annotations

import tempfile
import unittest
from pathlib import Path

from greek_enricher import (
    GreekEnricher,
    MarianMtGreekTranslator,
    OmwGreekIndex,
    sanitize_mt_greek,
)


class GreekEnricherTests(unittest.TestCase):
    def _make_stub_omw(self) -> OmwGreekIndex:
        by_pos = {
            ("ice cream", "n"): ["παγωτό"],
            ("run", "v"): ["τρέχω"],
            ("run", "n"): ["διαδρομή"],
            ("tree", "n"): ["δέντρο", "δένδρο"],
            ("apple", "n"): ["μήλο"],
        }
        any_pos = {
            "ice cream": ["παγωτό"],
            "run": ["τρέχω", "διαδρομή"],
            "tree": ["δέντρο", "δένδρο"],
            "apple": ["μήλο"],
        }
        return OmwGreekIndex(by_pos=by_pos, any_pos=any_pos)

    def test_tier1_upstream_never_overwritten_by_override_omw_or_mt(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            mt = MarianMtGreekTranslator(Path(tmp) / "mt.json")
            mt.cache["tree"] = "δενδρύλλιο"
            enricher = GreekEnricher(
                overrides={"tree": ["δεντράκι"]},
                omw_index=self._make_stub_omw(),
                mt_translator=mt,
            )
            r12 = enricher.resolve_tier1_and_tier2(["δέντρο"], ["tree"], pos_hint="n")
            res = enricher.resolve_with_mt_fallback(r12, "tree")
            self.assertEqual(res.el_source, "upstream")
            self.assertEqual(res.keywords_el[0], "δέντρο")
            self.assertNotIn("δενδρύλλιο", res.keywords_el)

    def test_tier1_override_beats_omw_and_mt(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            mt = MarianMtGreekTranslator(Path(tmp) / "mt.json")
            mt.cache["tree"] = "δενδρύλλιο"
            enricher = GreekEnricher(
                overrides={"tree": ["δέντρο"]},
                omw_index=self._make_stub_omw(),
                mt_translator=mt,
            )
            r12 = enricher.resolve_tier1_and_tier2([], ["tree"], pos_hint="n")
            res = enricher.resolve_with_mt_fallback(r12, "tree")
            self.assertEqual(res.el_source, "override")
            self.assertEqual(res.keywords_el, ["δέντρο"])

    def test_tier2_omw_respects_pos_hint_multiword_and_singular_fallback(self) -> None:
        omw = self._make_stub_omw()
        self.assertEqual(omw.lookup(["ice cream"], pos_hint="n"), ["παγωτό"])
        self.assertEqual(omw.lookup(["run"], pos_hint="v"), ["τρέχω"])
        self.assertEqual(omw.lookup(["run"], pos_hint="n"), ["διαδρομή"])
        self.assertEqual(omw.lookup(["apples"], pos_hint="n"), ["μήλο"])

        enricher = GreekEnricher(overrides={}, omw_index=omw, mt_translator=None)
        r12 = enricher.resolve_tier1_and_tier2([], ["ice cream"], pos_hint="n")
        self.assertEqual(r12.el_source, "omw")
        self.assertEqual(r12.keywords_el, ["παγωτό"])

    def test_tier3_mt_fallback_used_only_when_tier1_and_tier2_miss(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            mt = MarianMtGreekTranslator(Path(tmp) / "mt.json")
            mt.cache["spaceship"] = "διαστημόπλοιο"
            enricher = GreekEnricher(overrides={}, omw_index=self._make_stub_omw(), mt_translator=mt)

            r12 = enricher.resolve_tier1_and_tier2([], ["spaceship"], pos_hint="n")
            self.assertEqual(r12.el_source, "none")
            res = enricher.resolve_with_mt_fallback(r12, "spaceship")
            self.assertEqual(res.el_source, "mt")
            self.assertEqual(res.keywords_el, ["διαστημόπλοιο"])

    def test_mt_quality_filter_rejects_latin_runaway_loops_and_empty(self) -> None:
        self.assertEqual(sanitize_mt_greek("ice cream", "παγωτό."), "παγωτό")
        self.assertEqual(sanitize_mt_greek("red apple", " «κόκκινο μήλο»! "), "κόκκινο μήλο")

        # Reject empty / punctuation-only
        self.assertIsNone(sanitize_mt_greek("water", ""))
        self.assertIsNone(sanitize_mt_greek("water", "..."))

        # Reject Latin character leakage
        self.assertIsNone(sanitize_mt_greek("tablet", "tablet υπολογιστής"))
        self.assertIsNone(sanitize_mt_greek("cat", "cat"))

        # Reject runaway length (> 4x source words)
        self.assertIsNone(sanitize_mt_greek("dog", "ένα πολύ μεγάλο καφέ σκυλί που τρέχει"))

        # Reject repeated-token loops
        self.assertIsNone(sanitize_mt_greek("happy", "χαρούμενος χαρούμενος χαρούμενος"))
        self.assertIsNone(
            sanitize_mt_greek("big house", "το σπίτι το σπίτι το σπίτι")
        )


if __name__ == "__main__":
    unittest.main()

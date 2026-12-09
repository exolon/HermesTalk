"""Unit tests for greek_norm.py."""

from __future__ import annotations

import unittest

from greek_norm import (
    build_normalized_search,
    dedupe_preserve_order,
    normalize_english_lemma,
    normalize_greek,
)


class GreekNormTests(unittest.TestCase):
    def test_strips_accents_dialytika_and_folds_final_sigma(self) -> None:
        self.assertEqual(normalize_greek("Θέλω"), "θελω")
        self.assertEqual(normalize_greek("Μπαμπάς"), "μπαμπασ")
        self.assertEqual(normalize_greek("ύπνος"), "υπνοσ")
        self.assertEqual(normalize_greek("Μαΐου"), "μαιου")
        self.assertEqual(normalize_greek("προϋπόθεση"), "προυποθεση")
        self.assertEqual(normalize_greek("παιχνίδι!"), "παιχνιδι")
        self.assertEqual(normalize_greek("άλλο,  άλλο..."), "αλλο αλλο")

    def test_final_sigma_matches_medial_sigma(self) -> None:
        self.assertEqual(normalize_greek("φίλος"), normalize_greek("φιλοσ"))
        self.assertEqual(normalize_greek("ΣΤΑΜΑΤΑ"), normalize_greek("σταμάτα"))

    def test_english_lemma_cleanup(self) -> None:
        self.assertEqual(normalize_english_lemma("water_,_to"), "water to")
        self.assertEqual(normalize_english_lemma("apple (fruit)"), "apple")
        self.assertEqual(normalize_english_lemma("ice-cream_cone"), "ice cream cone")

    def test_build_normalized_search_deduplicates(self) -> None:
        s = build_normalized_search("Θέλω", ["θέλω", "θελω", "νερό"], "water")
        self.assertEqual(s, "θελω νερο water")

    def test_dedupe_preserve_order(self) -> None:
        self.assertEqual(
            dedupe_preserve_order(["Νερό", "νερο", "  νερό  ", "Μήλο"]),
            ["Νερό", "Μήλο"],
        )


if __name__ == "__main__":
    unittest.main()

import unittest

from apply_dedup_library_selection_fix import SOURCE, TEST_SOURCE, apply_patch


class DeDupLibrarySelectionPatchTest(unittest.TestCase):
    def test_all_excluded_candidates_are_safely_left_untouched(self):
        apply_patch()
        apply_patch()

        contents = SOURCE.read_text(encoding="utf-8")
        self.assertIn("if (selectedPath == null)", contents)
        self.assertIn("No eligible library versions found", contents)
        self.assertTrue(TEST_SOURCE.is_file())


if __name__ == "__main__":
    unittest.main()

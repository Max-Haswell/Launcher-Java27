import unittest

from apply_module_interrupt_fixes import PATCHES, patch_text


class ModuleInterruptFixesTest(unittest.TestCase):
    def test_each_module_patch_is_applied_and_idempotent(self):
        for path, (old, new) in PATCHES.items():
            with self.subTest(path=path):
                patched = patch_text(old, old, new, path)
                self.assertEqual(new, patched)
                self.assertEqual(new, patch_text(patched, old, new, path))

    def test_patch_requires_a_unique_source_match(self):
        with self.assertRaises(SystemExit):
            patch_text("no match", "expected", "replacement", "fixture")
        with self.assertRaises(SystemExit):
            patch_text("expected expected", "expected", "replacement", "fixture")


if __name__ == "__main__":
    unittest.main()

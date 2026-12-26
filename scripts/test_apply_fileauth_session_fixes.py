import unittest

from apply_fileauth_session_fixes import REPLACEMENTS, patch_text


class FileAuthSessionFixesTest(unittest.TestCase):
    def test_all_fileauth_fixes_are_applied_idempotently(self):
        source = "\n".join(old for old, _, _ in REPLACEMENTS)
        patched = patch_text(source)
        for _, new, label in REPLACEMENTS:
            with self.subTest(label=label):
                self.assertIn(new, patched)
        self.assertEqual(patched, patch_text(patched))

    def test_unrecognized_fileauth_source_fails_closed(self):
        with self.assertRaises(SystemExit):
            patch_text("unrecognized source")


if __name__ == "__main__":
    unittest.main()

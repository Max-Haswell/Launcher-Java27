import unittest

from apply_mojang_entitlement_check import NEW, OLD, patch_text


class MojangEntitlementCheckPatchTest(unittest.TestCase):
    def test_patch_adds_status_and_java_ownership_checks(self):
        patched = patch_text(OLD)
        self.assertEqual(NEW, patched)
        self.assertIn('"game_minecraft".equals(name)', patched)
        self.assertIn('"product_minecraft".equals(name)', patched)
        self.assertIn("response.statusCode() >= 300", patched)
        self.assertIn("Thread.currentThread().interrupt()", patched)

    def test_patch_is_idempotent_and_rejects_unknown_source(self):
        self.assertEqual(NEW, patch_text(NEW))
        with self.assertRaises(SystemExit):
            patch_text("unexpected source")


if __name__ == "__main__":
    unittest.main()

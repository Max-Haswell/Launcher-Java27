import unittest

from apply_maven_repository_url_fix import NEW_METHOD, OLD_METHODS, apply_patch, patch_text


class MavenRepositoryUrlPatchTest(unittest.TestCase):
    def test_both_installer_methods_use_shared_safe_url_resolution(self):
        for file_name, source in OLD_METHODS.items():
            with self.subTest(file_name=file_name):
                patched = patch_text(source, file_name)
                self.assertIn(NEW_METHOD, patched)
                self.assertNotIn("baseUri.toURL()", patched)
                self.assertEqual(patched, patch_text(patched, file_name))

    def test_patch_is_idempotent_for_checked_out_sources(self):
        apply_patch()
        apply_patch()


if __name__ == "__main__":
    unittest.main()

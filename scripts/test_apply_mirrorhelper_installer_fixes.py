import unittest

from apply_mirrorhelper_installer_fixes import (
    AUTHLIB_LIST_NEW,
    AUTHLIB_LIST_OLD,
    LIST_NEW,
    LIST_OLD,
    PROCESS_OLD,
    patch_authlib_text,
    patch_text,
)


class MirrorHelperInstallerPatchTest(unittest.TestCase):
    def test_failed_installers_are_rejected_before_profile_processing(self):
        for loader in ("Fabric", "Quilt"):
            with self.subTest(loader=loader):
                patched = patch_text(PROCESS_OLD + LIST_OLD, loader)
                self.assertIn(f"{loader} installer failed with exit code", patched)
                self.assertIn("try (var versionDirs = Files.list", patched)
                self.assertIn("try (var profileFiles = Files.list", patched)
                self.assertNotIn("Files.list(vanillaDir.resolve(\"versions\")).findFirst()", patched)

    def test_authlib_directory_streams_are_closed(self):
        patched = patch_authlib_text(AUTHLIB_LIST_OLD)
        self.assertEqual(AUTHLIB_LIST_NEW, patched)
        self.assertIn("try (var authlibDirs = Files.list", patched)
        self.assertIn("try (var authlibFiles = Files.list", patched)
        self.assertEqual(patched, patch_authlib_text(patched))

    def test_patch_is_idempotent_and_rejects_unexpected_source(self):
        patched = patch_text(PROCESS_OLD + LIST_OLD, "Fabric")
        self.assertEqual(patched, patch_text(patched, "Fabric"))
        self.assertIn(LIST_NEW, patched)
        with self.assertRaises(SystemExit):
            patch_text("unknown", "Fabric")


if __name__ == "__main__":
    unittest.main()

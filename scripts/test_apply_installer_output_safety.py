import unittest

from apply_installer_output_safety import BASE, HELPER_SOURCE, TEST_SOURCE, apply_patch
from apply_mirrorhelper_installer_fixes import main as apply_base_installer_fixes


class InstallerOutputSafetyPatchTest(unittest.TestCase):
    def test_installer_profiles_are_selected_and_cleaned_safely(self):
        apply_base_installer_fixes()
        apply_patch()
        apply_patch()

        fabric = (BASE / "FabricInstallerCommand.java").read_text(encoding="utf-8")
        quilt = (BASE / "QuiltInstallerCommand.java").read_text(encoding="utf-8")
        self.assertIn("InstallerOutputHelper.snapshotVersionDirectories(versionsDir)", fabric)
        self.assertIn("findNewVersionDirectory(versionsDir", fabric)
        self.assertIn("IOHelper.deleteDir(fabricClientDir, true)", fabric)
        self.assertNotIn("IOHelper.deleteDir(vanillaDir.resolve(\"versions\"), true)", fabric)
        self.assertIn("InstallerOutputHelper.snapshotVersionDirectories(versionsDir)", quilt)
        self.assertIn("findNewVersionDirectory(versionsDir", quilt)
        self.assertIn("IOHelper.deleteDir(fabricClientDir, true)", quilt)
        self.assertNotIn("IOHelper.deleteDir(vanillaDir.resolve(\"versions\"), true)", quilt)
        self.assertTrue(HELPER_SOURCE.is_file())
        self.assertTrue(TEST_SOURCE.is_file())


if __name__ == "__main__":
    unittest.main()

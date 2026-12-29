import unittest

from apply_installer_output_safety import BASE, HELPER_SOURCE, TEST_SOURCE, apply_patch


class InstallerOutputSafetyPatchTest(unittest.TestCase):
    def test_installer_profiles_are_selected_and_cleaned_safely(self):
        apply_patch()
        apply_patch()

        for name in ("FabricInstallerCommand.java", "QuiltInstallerCommand.java"):
            source = (BASE / name).read_text(encoding="utf-8")
            self.assertIn("InstallerOutputHelper.findNewVersionDirectory", source)
            self.assertIn("IOHelper.deleteDir(fabricClientDir, true)", source)
            self.assertNotIn('IOHelper.deleteDir(vanillaDir.resolve("versions"), true)', source)
        self.assertTrue(HELPER_SOURCE.is_file())
        self.assertTrue(TEST_SOURCE.is_file())


if __name__ == "__main__":
    unittest.main()

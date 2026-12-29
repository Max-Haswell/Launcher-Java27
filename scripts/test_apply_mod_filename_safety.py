import unittest

from apply_mod_filename_safety import SOURCE, TEST_SOURCE, apply_patch


class ModFilenameSafetyPatchTest(unittest.TestCase):
    def test_mod_downloads_use_a_single_valid_filename(self):
        apply_patch()
        apply_patch()

        contents = SOURCE.read_text(encoding="utf-8")
        self.assertIn("resolveModTarget(modsDir, fileInfo.fileName())", contents)
        self.assertIn("resolveModTarget(modsDir, file.filename())", contents)
        self.assertIn("IOHelper.verifyFileName(fileName.replace(\"+\", \"-\"))", contents)
        self.assertTrue(TEST_SOURCE.is_file())


if __name__ == "__main__":
    unittest.main()

import subprocess
import unittest

from apply_prism_install_arguments_fix import MODULES, PATCH, TEST_CONTENT, TEST_SOURCE, apply_patch


class PrismInstallArgumentsPatchTest(unittest.TestCase):
    def test_patch_is_valid_and_idempotent(self):
        subprocess.run(["git", "-C", str(MODULES), "apply", "--stat", str(PATCH)], check=True, capture_output=True, text=True)
        apply_patch()
        apply_patch()

        source = MODULES / "MirrorHelper_module/src/main/java/pro/gravit/launchermodules/mirrorhelper/PrismInstallClient.java"
        contents = source.read_text(encoding="utf-8")
        self.assertIn("ret.minecraftArguments = obj.get", contents)
        self.assertIn('logger.warn("Skip {}: {} not found", l.name, sourceFile);\n                continue;', contents)
        self.assertEqual(TEST_CONTENT, TEST_SOURCE.read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main()

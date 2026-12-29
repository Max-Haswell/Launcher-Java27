import unittest

from apply_workspace_path_safety import SOURCE, TEST_CONTENT, TEST_SOURCE, apply_patch, patch_text


class WorkspacePathSafetyPatchTest(unittest.TestCase):
    def test_patch_is_idempotent_and_covers_workspace_write_targets(self):
        apply_patch()
        apply_patch()

        contents = SOURCE.read_text(encoding="utf-8")
        self.assertIn("Workspace path escapes the workspace directory", contents)
        self.assertIn("resolveWorkspacePath(workspacePath, l.path())", contents)
        self.assertIn("resolveWorkspacePath(workspacePath, target)", contents)
        self.assertIn("resolveWorkspacePath(targetRoot, context.replace(buildScript.path()))", contents)
        self.assertEqual(TEST_CONTENT, TEST_SOURCE.read_text(encoding="utf-8"))

    def test_patch_rejects_unrecognized_source(self):
        with self.assertRaises(SystemExit):
            patch_text("unexpected source")


if __name__ == "__main__":
    unittest.main()

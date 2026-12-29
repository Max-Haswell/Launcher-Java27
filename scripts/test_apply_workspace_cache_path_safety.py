import unittest

from apply_workspace_cache_path_safety import SOURCE, TEST_SOURCE, apply_patch


class WorkspaceCachePathSafetyPatchTest(unittest.TestCase):
    def test_clearclientcache_is_scoped_to_validated_loader_version(self):
        apply_patch()
        apply_patch()

        contents = SOURCE.read_text(encoding="utf-8")
        self.assertIn("resolveClientCacheTarget(module.getWorkspaceDir(), args[0], args[1])", contents)
        self.assertIn('Set.of("vanilla", "forge", "fabric", "neoforge")', contents)
        self.assertTrue(TEST_SOURCE.is_file())


if __name__ == "__main__":
    unittest.main()

import unittest

from apply_jitpack_fallback_repository import BUILD_FILE, apply_patch


class JitPackFallbackRepositoryPatchTest(unittest.TestCase):
    def test_modules_have_jitpack_before_the_gravit_repository(self):
        apply_patch()
        apply_patch()

        contents = BUILD_FILE.read_text(encoding="utf-8")
        self.assertIn('url = uri("https://jitpack.io")', contents)
        self.assertLess(contents.index('url = uri("https://jitpack.io")'),
                        contents.index('url = uri("https://maven.gravitlauncher.com/")'))


if __name__ == "__main__":
    unittest.main()

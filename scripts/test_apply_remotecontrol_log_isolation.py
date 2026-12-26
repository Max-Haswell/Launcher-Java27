import unittest

from apply_remotecontrol_log_isolation import NEW, OLD, patch_text


class RemoteControlLogIsolationPatchTest(unittest.TestCase):
    def test_logs_are_filtered_to_the_command_thread(self):
        patched = patch_text(OLD)
        self.assertEqual(NEW, patched)
        self.assertIn("logEvent.getThreadId() == sourceThreadId", patched)
        self.assertIn("CopyOnWriteArrayList", patched)

    def test_patch_is_idempotent_and_fails_on_unknown_source(self):
        self.assertEqual(NEW, patch_text(NEW))
        with self.assertRaises(SystemExit):
            patch_text("unexpected source")


if __name__ == "__main__":
    unittest.main()

import unittest

from apply_process_interrupt_fixes import OPENSSL_FILES, patch_signer_text, patch_systemd


class ProcessInterruptPatchTest(unittest.TestCase):
    def test_signing_waits_preserve_interrupt_and_fail_on_abort(self):
        for signer, (failure_message, interrupt_message, original) in OPENSSL_FILES.items():
            with self.subTest(signer=signer):
                patched = patch_signer_text(original, signer)
                self.assertIn("process.destroyForcibly()", patched)
                self.assertIn("Thread.currentThread().interrupt()", patched)
                self.assertIn(failure_message, patched)
                self.assertIn(interrupt_message, patched)
                self.assertIn("if (exitCode != 0)", patched)
                self.assertEqual(patched, patch_signer_text(patched, signer))

    def test_systemd_wait_restores_thread_interrupt_flag(self):
        original = """        } catch (IOException | InterruptedException e) {
            logger.error("Systemd-notify error", e);
        }
"""
        patched = patch_systemd(original)
        self.assertIn("Thread.currentThread().interrupt()", patched)
        self.assertIn("catch (IOException e)", patched)
        self.assertEqual(patched, patch_systemd(patched))

    def test_unknown_source_fails_closed(self):
        with self.assertRaises(SystemExit):
            patch_signer_text("unexpected source", "SigntoolTask.java")
        with self.assertRaises(SystemExit):
            patch_systemd("unexpected source")


if __name__ == "__main__":
    unittest.main()

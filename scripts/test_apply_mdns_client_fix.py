import unittest

from apply_mdns_client_fix import NEW, OLD, patch_source


class ApplyMdnsClientFixTest(unittest.TestCase):
    def test_registers_listener_after_creating_mdns_instance(self):
        source = "class MDNSService {\n" + OLD + "}\n"

        patched = patch_source(source)

        self.assertIn(NEW, patched)
        self.assertEqual(1, patched.count("addServiceListener(serviceType, this)"))

    def test_patch_is_idempotent(self):
        source = "class MDNSService {\n" + NEW + "}\n"

        self.assertEqual(source, patch_source(source))

    def test_fails_loudly_if_expected_constructor_was_changed(self):
        with self.assertRaises(SystemExit):
            patch_source("class MDNSService {}")


if __name__ == "__main__":
    unittest.main()

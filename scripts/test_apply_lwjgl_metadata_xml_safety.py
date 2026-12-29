import unittest

from apply_lwjgl_metadata_xml_safety import SOURCE, TEST_SOURCE, apply_patch


class LwjglMetadataXmlSafetyPatchTest(unittest.TestCase):
    def test_parser_disables_external_xml_features_and_patch_is_idempotent(self):
        apply_patch()
        apply_patch()

        contents = SOURCE.read_text(encoding="utf-8")
        self.assertIn("XMLConstants.ACCESS_EXTERNAL_DTD, \"\"", contents)
        self.assertIn("disallow-doctype-decl", contents)
        self.assertIn("newSecureDocumentBuilderFactory().newDocumentBuilder()", contents)
        self.assertTrue(TEST_SOURCE.is_file())


if __name__ == "__main__":
    unittest.main()

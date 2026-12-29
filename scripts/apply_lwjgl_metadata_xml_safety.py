from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
MODULES = ROOT / "modules"
SOURCE = MODULES / "MirrorHelper_module/src/main/java/pro/gravit/launchermodules/mirrorhelper/commands/LwjglDownloadCommand.java"
TEST_SOURCE = MODULES / "MirrorHelper_module/src/test/java/pro/gravit/launchermodules/mirrorhelper/commands/LwjglDownloadCommandXmlTest.java"
TEST_CONTENT = """package pro.gravit.launchermodules.mirrorhelper.commands;

import org.junit.jupiter.api.Test;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import java.io.StringReader;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;

class LwjglDownloadCommandXmlTest {
    @Test
    void parsesOrdinaryMavenMetadata() throws Exception {
        String xml = "<metadata><versioning><snapshot><timestamp>20261222.010203</timestamp>"
                + "<buildNumber>4</buildNumber></snapshot></versioning></metadata>";
        var builder = LwjglDownloadCommand.newSecureDocumentBuilderFactory().newDocumentBuilder();

        var document = builder.parse(new InputSource(new StringReader(xml)));

        assertEquals("20261222.010203", document.getElementsByTagName("timestamp").item(0).getTextContent());
    }

    @Test
    void rejectsDocumentTypeDeclarations() throws Exception {
        String xml = "<!DOCTYPE metadata [<!ENTITY external SYSTEM 'file:///etc/passwd'>]>"
                + "<metadata>&external;</metadata>";
        var builder = LwjglDownloadCommand.newSecureDocumentBuilderFactory().newDocumentBuilder();

        assertThrows(SAXException.class,
                () -> builder.parse(new InputSource(new StringReader(xml))));
    }
}
"""
IMPORT_OLD = """import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
"""
IMPORT_NEW = """import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
"""
FACTORY_OLD = """            DocumentBuilderFactory dbFactory = DocumentBuilderFactory.newInstance();
            DocumentBuilder dBuilder = dbFactory.newDocumentBuilder();
"""
FACTORY_NEW = """            DocumentBuilder dBuilder = newSecureDocumentBuilderFactory().newDocumentBuilder();
"""
HELPER_OLD = "    private String resolveSnapshotVersion(String mirror, String component, String version) {\n"
HELPER_NEW = """    static DocumentBuilderFactory newSecureDocumentBuilderFactory() throws ParserConfigurationException {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        return factory;
    }

    private String resolveSnapshotVersion(String mirror, String component, String version) {
"""


def replace_once(source: str, old: str, new: str, label: str) -> str:
    if new in source:
        return source
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"Cannot secure Maven metadata XML ({label}): expected one source block, found {count}")
    return source.replace(old, new, 1)


def patch_text(source: str) -> str:
    source = replace_once(source, IMPORT_OLD, IMPORT_NEW, "parser imports")
    source = replace_once(source, FACTORY_OLD, FACTORY_NEW, "parser creation")
    source = replace_once(source, HELPER_OLD, HELPER_NEW, "secure parser configuration")
    return source


def apply_patch() -> None:
    source = SOURCE.read_text(encoding="utf-8")
    patched = patch_text(source)
    if patched != source:
        SOURCE.write_text(patched, encoding="utf-8")
    if TEST_SOURCE.exists():
        if TEST_SOURCE.read_text(encoding="utf-8") != TEST_CONTENT:
            raise SystemExit(f"Unexpected existing XML safety test: {TEST_SOURCE}")
    else:
        TEST_SOURCE.parent.mkdir(parents=True, exist_ok=True)
        TEST_SOURCE.write_text(TEST_CONTENT, encoding="utf-8")


if __name__ == "__main__":
    apply_patch()

from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
MODULES = ROOT / "modules"
SOURCE = MODULES / "MirrorHelper_module/src/main/java/pro/gravit/launchermodules/mirrorhelper/InstallClient.java"
TEST_SOURCE = MODULES / "MirrorHelper_module/src/test/java/pro/gravit/launchermodules/mirrorhelper/InstallClientModPathTest.java"
TEST_CONTENT = """package pro.gravit.launchermodules.mirrorhelper;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InstallClientModPathTest {
    @Test
    void resolvesModFilenamesUnderTheModsDirectory() {
        Path root = Path.of("client", "mods");

        assertEquals(root.toAbsolutePath().normalize().resolve("example-mod.jar"),
                InstallClient.resolveModTarget(root, "example+mod.jar"));
    }

    @Test
    void rejectsModFilenamesThatEscapeTheModsDirectory() {
        assertThrows(IllegalArgumentException.class,
                () -> InstallClient.resolveModTarget(Path.of("client", "mods"), "../outside.jar"));
        assertThrows(IllegalArgumentException.class,
                () -> InstallClient.resolveModTarget(Path.of("client", "mods"), "nested/mod.jar"));
    }
}
"""
HELPER_OLD = "    public static void installMod(CurseforgeAPI api, Path modsDir, long modId, ClientProfile.Version version) throws Exception {\n"
HELPER_NEW = """    static Path resolveModTarget(Path modsDir, String fileName) {
        String safeFileName = IOHelper.verifyFileName(fileName.replace("+", "-"));
        Path root = modsDir.toAbsolutePath().normalize();
        Path target = root.resolve(safeFileName).normalize();
        if (!target.startsWith(root)) {
            throw new IllegalArgumentException("Mod filename escapes the mods directory: " + fileName);
        }
        return target;
    }

    public static void installMod(CurseforgeAPI api, Path modsDir, long modId, ClientProfile.Version version) throws Exception {
"""


def replace_once(source: str, old: str, new: str, label: str) -> str:
    if new in source:
        return source
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"Cannot secure mod download path ({label}): expected one match, found {count}")
    return source.replace(old, new, 1)


def patch_text(source: str) -> str:
    source = replace_once(source,
                          "        Path path = modsDir.resolve(fileInfo.fileName().replace(\"+\", \"-\"));\n",
                          "        Path path = resolveModTarget(modsDir, fileInfo.fileName());\n",
                          "CurseForge target")
    source = replace_once(source,
                          "        Path path = modsDir.resolve(file.filename().replace(\"+\", \"-\"));\n",
                          "        Path path = resolveModTarget(modsDir, file.filename());\n",
                          "Modrinth target")
    source = replace_once(source, HELPER_OLD, HELPER_NEW, "shared filename validator")
    return source


def apply_patch() -> None:
    source = SOURCE.read_text(encoding="utf-8")
    patched = patch_text(source)
    if patched != source:
        SOURCE.write_text(patched, encoding="utf-8")
    if TEST_SOURCE.exists():
        if TEST_SOURCE.read_text(encoding="utf-8") != TEST_CONTENT:
            raise SystemExit(f"Unexpected existing mod path safety test: {TEST_SOURCE}")
    else:
        TEST_SOURCE.parent.mkdir(parents=True, exist_ok=True)
        TEST_SOURCE.write_text(TEST_CONTENT, encoding="utf-8")


if __name__ == "__main__":
    apply_patch()

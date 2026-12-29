from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "modules/MirrorHelper_module/src/main/java/pro/gravit/launchermodules/mirrorhelper/commands/DeDupLibrariesCommand.java"
TEST_SOURCE = ROOT / "modules/MirrorHelper_module/src/test/java/pro/gravit/launchermodules/mirrorhelper/commands/DeDupLibrariesCommandTest.java"
OLD = """                var version = value.stream()
                        .filter((f) -> !key.contains(\"jopt-simple\") || !f.getFileName().toString().contains(\"6.0\"))
                        .map(this::convertStringToVersion)
                        .max(Comparator.naturalOrder()).orElse(null);
                logger.info(\"In path {} variants [{}] selected {} version\", key,
                        value.stream().map(e -> e.getFileName().toString()).collect(Collectors.joining(\", \")),
                        version.originalPath.getFileName().toString());
                Path selectedPath = version.originalPath;
"""
NEW = """                Path selectedPath = selectVersionPath(value, key);
                if (selectedPath == null) {
                    logger.warn(\"No eligible library versions found in {}; leaving all variants untouched\", key);
                    continue;
                }
                logger.info(\"In path {} variants [{}] selected {} version\", key,
                        value.stream().map(e -> e.getFileName().toString()).collect(Collectors.joining(\", \")),
                        selectedPath.getFileName().toString());
"""
HELPER = """    static Path selectVersionPath(List<Path> paths, String key) {
        return paths.stream()
                .filter(path -> !key.contains(\"jopt-simple\") || !path.getFileName().toString().contains(\"6.0\"))
                .map(DeDupLibrariesCommand::convertStringToVersion)
                .max(Comparator.naturalOrder())
                .map(version -> version.originalPath)
                .orElse(null);
    }

"""
OLD_CONVERT = "    private InternalLibraryVersion convertStringToVersion(Path path) {"
NEW_CONVERT = "    private static InternalLibraryVersion convertStringToVersion(Path path) {"
TEST_CONTENT = """package pro.gravit.launchermodules.mirrorhelper.commands;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class DeDupLibrariesCommandTest {
    @Test
    void leavesJoptSimpleVariantsUntouchedWhenEveryVersionIsExcluded() {
        List<Path> versions = List.of(Path.of(\"6.0.0\"), Path.of(\"6.0.1\"));

        assertNull(DeDupLibrariesCommand.selectVersionPath(versions, \"libraries/jopt-simple\"));
    }

    @Test
    void selectsTheHighestEligibleVersion() {
        List<Path> versions = List.of(Path.of(\"5.0\"), Path.of(\"6.0.0\"), Path.of(\"7.1\"));

        assertEquals(Path.of(\"7.1\"),
                DeDupLibrariesCommand.selectVersionPath(versions, \"libraries/example\"));
    }
}
"""


def replace_once(source: str, old: str, new: str, label: str) -> str:
    if new in source:
        return source
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"Cannot apply duplicate-library selection fix ({label}): expected one match, found {count}")
    return source.replace(old, new, 1)


def apply_patch() -> None:
    source = SOURCE.read_text(encoding="utf-8")
    source = replace_once(source, OLD, NEW, "empty candidate handling")
    source = replace_once(source, OLD_CONVERT, NEW_CONVERT, "static version parser")
    source = replace_once(source, "    private static InternalLibraryVersion convertStringToVersion(Path path) {", HELPER + "    private static InternalLibraryVersion convertStringToVersion(Path path) {", "selection helper")
    SOURCE.write_text(source, encoding="utf-8")
    if TEST_SOURCE.exists():
        if TEST_SOURCE.read_text(encoding="utf-8") != TEST_CONTENT:
            raise SystemExit(f"Unexpected existing duplicate-library selection test: {TEST_SOURCE}")
    else:
        TEST_SOURCE.parent.mkdir(parents=True, exist_ok=True)
        TEST_SOURCE.write_text(TEST_CONTENT, encoding="utf-8")


if __name__ == "__main__":
    apply_patch()

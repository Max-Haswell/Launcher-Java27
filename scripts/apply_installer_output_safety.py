from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
MODULES = ROOT / "modules"
BASE = MODULES / "MirrorHelper_module/src/main/java/pro/gravit/launchermodules/mirrorhelper/installers"
SOURCES = {"FabricInstallerCommand.java": ("Fabric", "fabric-loader"), "QuiltInstallerCommand.java": ("Quilt", "quilt-loader")}
HELPER_SOURCE = BASE / "InstallerOutputHelper.java"
HELPER_CONTENT = """package pro.gravit.launchermodules.mirrorhelper.installers;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;

final class InstallerOutputHelper {
    private InstallerOutputHelper() {
    }

    static Set<Path> snapshotVersionDirectories(Path versionsDirectory) throws IOException {
        if (Files.notExists(versionsDirectory)) {
            return Set.of();
        }
        try (var entries = Files.list(versionsDirectory)) {
            return entries.filter(Files::isDirectory)
                    .map(path -> path.toAbsolutePath().normalize())
                    .collect(Collectors.toSet());
        }
    }

    static Path findNewVersionDirectory(Path versionsDirectory, Set<Path> existingDirectories, String loaderPrefix) throws IOException {
        try (var entries = Files.list(versionsDirectory)) {
            var newDirectories = entries.filter(Files::isDirectory)
                    .filter(path -> path.getFileName().toString().startsWith(loaderPrefix + "-"))
                    .filter(path -> !existingDirectories.contains(path.toAbsolutePath().normalize()))
                    .toList();
            if (newDirectories.size() != 1) {
                throw new IOException("Expected one newly installed " + loaderPrefix
                        + " profile directory, found " + newDirectories.size());
            }
            return newDirectories.getFirst();
        }
    }
}
"""
TEST_SOURCE = MODULES / "MirrorHelper_module/src/test/java/pro/gravit/launchermodules/mirrorhelper/installers/InstallerOutputHelperTest.java"
TEST_CONTENT = """package pro.gravit.launchermodules.mirrorhelper.installers;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InstallerOutputHelperTest {
    @TempDir
    Path tempDir;

    @Test
    void identifiesOnlyNewLoaderProfiles() throws IOException {
        Path versions = Files.createDirectories(tempDir.resolve("versions"));
        Files.createDirectories(versions.resolve("vanilla-1.21"));
        var existing = InstallerOutputHelper.snapshotVersionDirectories(versions);
        Path fabricProfile = Files.createDirectories(versions.resolve("fabric-loader-0.17.2-1.21"));
        Files.createDirectories(versions.resolve("unrelated-new-profile"));

        assertEquals(fabricProfile, InstallerOutputHelper.findNewVersionDirectory(versions, existing, "fabric-loader"));
    }

    @Test
    void doesNotSelectOrDeleteAnExistingLoaderProfile() throws IOException {
        Path versions = Files.createDirectories(tempDir.resolve("versions"));
        Files.createDirectories(versions.resolve("quilt-loader-0.28-1.21"));
        var existing = InstallerOutputHelper.snapshotVersionDirectories(versions);

        assertThrows(IOException.class,
                () -> InstallerOutputHelper.findNewVersionDirectory(versions, existing, "quilt-loader"));
        assertTrue(Files.isDirectory(versions.resolve("quilt-loader-0.28-1.21")));
    }
}
"""

PROCESS_BASE = """        Process process = new ProcessBuilder(processArgs).inheritIO().start();
        int exitCode = process.waitFor();
        if (exitCode != 0) {
            throw new java.io.IOException(\"{loader} installer failed with exit code \" + exitCode);
        }
"""
PROCESS_SAFE = """        Path versionsDir = vanillaDir.resolve(\"versions\");
        var existingVersionDirectories = InstallerOutputHelper.snapshotVersionDirectories(versionsDir);
        Process process = new ProcessBuilder(processArgs).inheritIO().start();
        int exitCode = process.waitFor();
        if (exitCode != 0) {
            throw new java.io.IOException(\"{loader} installer failed with exit code \" + exitCode);
        }
"""
VERSION_BLOCK_BASE = """        if (!Files.exists(vanillaDir.resolve(\"versions\"))) {
            throw new FileNotFoundException(\"versions not found. {loader} not installed\");
        }
        Path fabricClientDir;
        try (var versionDirs = Files.list(vanillaDir.resolve(\"versions\"))) {
            fabricClientDir = versionDirs.findFirst().orElseThrow();
        }
        Path fabricProfileFile;
        try (var profileFiles = Files.list(fabricClientDir)) {
            fabricProfileFile = profileFiles.filter(p -> p.getFileName().toString().endsWith(\".json\")).findFirst().orElseThrow();
        }
"""
VERSION_BLOCK_SAFE = """        if (!Files.isDirectory(versionsDir)) {
            throw new FileNotFoundException(\"versions not found. {loader} not installed\");
        }
        Path fabricClientDir = InstallerOutputHelper.findNewVersionDirectory(versionsDir, existingVersionDirectories, \"{prefix}\");
        Path fabricProfileFile;
        try (var profileFiles = Files.list(fabricClientDir)) {
            fabricProfileFile = profileFiles.filter(p -> p.getFileName().toString().endsWith(\".json\")).findFirst().orElseThrow();
        }
"""
CLEAR_BASE = """        logger.info(\"Clearing...\");
        IOHelper.deleteDir(vanillaDir.resolve(\"versions\"), true);
"""


def patch_text(source: str, loader: str, prefix: str) -> str:
    process_base = PROCESS_BASE.replace("{loader}", loader)
    process_safe = PROCESS_SAFE.replace("{loader}", loader)
    if process_safe not in source:
        if source.count(process_base) != 1:
            raise SystemExit(f"Cannot snapshot {loader} installer versions before launch")
        source = source.replace(process_base, process_safe, 1)

    version_base = VERSION_BLOCK_BASE.replace("{loader}", loader)
    version_safe = VERSION_BLOCK_SAFE.replace("{loader}", loader).replace("{prefix}", prefix)
    if version_safe not in source:
        if source.count(version_base) != 1:
            raise SystemExit(f"Cannot isolate newly created {loader} profile directory")
        source = source.replace(version_base, version_safe, 1)

    clear_safe = """        logger.info(\"Clearing installer profile {}\", fabricClientDir);
        IOHelper.deleteDir(fabricClientDir, true);
"""
    if clear_safe not in source:
        if source.count(CLEAR_BASE) != 1:
            raise SystemExit(f"Cannot restrict {loader} cleanup to its own profile directory")
        source = source.replace(CLEAR_BASE, clear_safe, 1)
    return source


def write_exact(path: Path, content: str) -> None:
    if path.exists():
        if path.read_text(encoding="utf-8") != content:
            raise SystemExit(f"Unexpected existing installer output safety file: {path}")
        return
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding="utf-8")


def apply_patch() -> None:
    for file_name, (loader, prefix) in SOURCES.items():
        path = BASE / file_name
        source = path.read_text(encoding="utf-8")
        patched = patch_text(source, loader, prefix)
        if patched != source:
            path.write_text(patched, encoding="utf-8")
    write_exact(HELPER_SOURCE, HELPER_CONTENT)
    write_exact(TEST_SOURCE, TEST_CONTENT)


if __name__ == "__main__":
    apply_patch()

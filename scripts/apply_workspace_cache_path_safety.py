from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "modules/MirrorHelper_module/src/main/java/pro/gravit/launchermodules/mirrorhelper/commands/WorkspaceCommand.java"
TEST_SOURCE = ROOT / "modules/MirrorHelper_module/src/test/java/pro/gravit/launchermodules/mirrorhelper/commands/WorkspaceCommandPathTest.java"
TEST_CONTENT = """package pro.gravit.launchermodules.mirrorhelper.commands;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WorkspaceCommandPathTest {
    @TempDir
    Path tempDirectory;

    @Test
    void resolvesOnlyTheRequestedLoaderAndVersionCache() throws Exception {
        Path workspace = Files.createDirectories(tempDirectory.resolve(\"workspace\"));

        assertEquals(workspace.resolve(\"clients/forge/1.20.1\"),
                WorkspaceCommand.resolveClientCacheTarget(workspace, \"forge\", \"1.20.1\"));
    }

    @Test
    void rejectsTraversalAndUnsupportedLoaderNames() throws Exception {
        Path workspace = Files.createDirectories(tempDirectory.resolve(\"workspace\"));

        assertThrows(IllegalArgumentException.class,
                () -> WorkspaceCommand.resolveClientCacheTarget(workspace, \"../../outside\", \"1.20.1\"));
        assertThrows(IllegalArgumentException.class,
                () -> WorkspaceCommand.resolveClientCacheTarget(workspace, \"forge\", \"../outside\"));
        assertThrows(IllegalArgumentException.class,
                () -> WorkspaceCommand.resolveClientCacheTarget(workspace, \"../../outside\", \"../outside\"));
    }
}
"""
CALL_OLD = '                Path target = module.getWorkspaceDir().resolve("clients").resolve(args[0]);\n'
CALL_NEW = '                Path target = resolveClientCacheTarget(module.getWorkspaceDir(), args[0], args[1]);\n'
HELPER_MARKER = "    @Override\n    public String getArgsDescription() {\n"
HELPER = """    static Path resolveClientCacheTarget(Path workspaceDir, String loader, String version) throws java.io.IOException {
        if (!java.util.Set.of(\"vanilla\", \"forge\", \"fabric\", \"neoforge\").contains(loader)) {
            throw new IllegalArgumentException(\"Unsupported client loader: \" + loader);
        }
        IOHelper.verifyFileName(version);
        Path root = workspaceDir.toRealPath();
        Path clients = root.resolve(\"clients\");
        Path loaderDirectory = clients.resolve(loader);
        Path target = loaderDirectory.resolve(version).normalize();
        if (!target.startsWith(clients) || Files.isSymbolicLink(clients)
                || Files.isSymbolicLink(loaderDirectory) || Files.isSymbolicLink(target)) {
            throw new java.io.IOException(\"Client cache path is not a safe workspace directory: \" + target);
        }
        return target;
    }

"""


def apply_patch() -> None:
    source = SOURCE.read_text(encoding="utf-8")
    if CALL_NEW not in source:
        if source.count(CALL_OLD) != 1:
            raise SystemExit("Cannot secure clearclientcache path: expected one target resolution")
        source = source.replace(CALL_OLD, CALL_NEW, 1)
    if HELPER not in source:
        if source.count(HELPER_MARKER) != 1:
            raise SystemExit("Cannot add clearclientcache path validation helper")
        source = source.replace(HELPER_MARKER, HELPER + HELPER_MARKER, 1)
    SOURCE.write_text(source, encoding="utf-8")
    if TEST_SOURCE.exists():
        if TEST_SOURCE.read_text(encoding="utf-8") != TEST_CONTENT:
            raise SystemExit(f"Unexpected existing workspace cache path test: {TEST_SOURCE}")
    else:
        TEST_SOURCE.parent.mkdir(parents=True, exist_ok=True)
        TEST_SOURCE.write_text(TEST_CONTENT, encoding="utf-8")


if __name__ == "__main__":
    apply_patch()

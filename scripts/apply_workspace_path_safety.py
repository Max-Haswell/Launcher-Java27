from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
MODULES = ROOT / "modules"
SOURCE = MODULES / "MirrorHelper_module/src/main/java/pro/gravit/launchermodules/mirrorhelper/WorkspaceTools.java"
TEST_SOURCE = MODULES / "MirrorHelper_module/src/test/java/pro/gravit/launchermodules/mirrorhelper/WorkspaceToolsTest.java"
TEST_CONTENT = """package pro.gravit.launchermodules.mirrorhelper;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkspaceToolsTest {
    @Test
    void resolvesWorkspaceFilesUnderTheWorkspaceRoot() throws IOException {
        Path root = Path.of("build", "workspace");

        assertEquals(root.toAbsolutePath().normalize().resolve("libraries/example.jar"),
                WorkspaceTools.resolveWorkspacePath(root, "libraries/example.jar"));
    }

    @Test
    void rejectsWorkspacePathsThatEscapeTheWorkspaceRoot() {
        IOException failure = assertThrows(IOException.class,
                () -> WorkspaceTools.resolveWorkspacePath(Path.of("build", "workspace"), "../outside.txt"));

        assertTrue(failure.getMessage().contains("escapes the workspace directory"));
    }

    @Test
    void rejectsAbsoluteWorkspacePaths() {
        String absolutePath = Path.of(System.getProperty("java.io.tmpdir"), "outside.txt").toAbsolutePath().toString();
        IOException failure = assertThrows(IOException.class,
                () -> WorkspaceTools.resolveWorkspacePath(Path.of("build", "workspace"), absolutePath));

        assertTrue(failure.getMessage().contains("must be relative"));
    }
}
"""

REPLACEMENTS = (
    (
        """    public WorkspaceTools(MirrorHelperModule module) {
        this.module = module;
        this.server = module.server;
    }
""",
        """    public WorkspaceTools(MirrorHelperModule module) {
        this.module = module;
        this.server = module.server;
    }

    static Path resolveWorkspacePath(Path workspaceRoot, String relativePath) throws IOException {
        if (workspaceRoot == null || relativePath == null || relativePath.isBlank()) {
            throw new IOException("Workspace root and relative path must be specified");
        }
        Path root = workspaceRoot.toAbsolutePath().normalize();
        Path relative = Path.of(relativePath);
        if (relative.isAbsolute()) {
            throw new IOException("Workspace path must be relative: " + relativePath);
        }
        Path resolved = root.resolve(relative).normalize();
        if (resolved.equals(root) || !resolved.startsWith(root)) {
            throw new IOException("Workspace path escapes the workspace directory: " + relativePath);
        }
        Path current = root;
        for (Path component : root.relativize(resolved)) {
            current = current.resolve(component);
            if (Files.isSymbolicLink(current)) {
                throw new IOException("Workspace path traverses a symbolic link: " + current);
            }
        }
        return resolved;
    }
""",
    ),
    (
        """                if (l.data() != null) {
                    IOHelper.createParentDirs(workspacePath.resolve(l.path()));
                    IOHelper.write(workspacePath.resolve(l.path()), l.data().getBytes(StandardCharsets.UTF_8));
                    continue;
                }
""",
        """                if (l.data() != null) {
                    Path target = resolveWorkspacePath(workspacePath, l.path());
                    IOHelper.createParentDirs(target);
                    IOHelper.write(target, l.data().getBytes(StandardCharsets.UTF_8));
                    continue;
                }
""",
    ),
    ("                    Path lPath = workspacePath.resolve(l.path());\n", "                    Path lPath = resolveWorkspacePath(workspacePath, l.path());\n"),
    ("                                Path targetPath = workspacePath.resolve(target);\n", "                                Path targetPath = resolveWorkspacePath(workspacePath, target);\n"),
    (
        "                Path target = workspacePath.resolve(\"multimods\").resolve(e.getKey().concat(\".jar\"));\n",
        "                Path target = resolveWorkspacePath(workspacePath, \"multimods/\" + e.getKey() + \".jar\");\n",
    ),
    (
        "        Path lwjgl3Path = workspacePath.resolve(\"workdir\").resolve(\"lwjgl\").resolve(lwjgl3version);\n",
        "        Path lwjgl3Path = resolveWorkspacePath(workspacePath, \"workdir/lwjgl/\" + lwjgl3version);\n",
    ),
    (
        "                var to = buildScript.dynamic() ? clientDir.resolve(context.replace(buildScript.path())) : module.getWorkspaceDir().resolve(buildScript.path());\n",
        "                Path targetRoot = buildScript.dynamic() ? clientDir : module.getWorkspaceDir();\n"
        "                var to = resolveWorkspacePath(targetRoot, context.replace(buildScript.path()));\n",
    ),
)


def patch_text(source: str) -> str:
    for old, new in REPLACEMENTS:
        if new in source:
            continue
        count = source.count(old)
        if count != 1:
            raise SystemExit(f"Cannot secure MirrorHelper workspace path: expected one source block, found {count}")
        source = source.replace(old, new, 1)
    return source


def apply_patch() -> None:
    source = SOURCE.read_text(encoding="utf-8")
    patched = patch_text(source)
    if patched != source:
        SOURCE.write_text(patched, encoding="utf-8")

    if TEST_SOURCE.exists():
        if TEST_SOURCE.read_text(encoding="utf-8") != TEST_CONTENT:
            raise SystemExit(f"Unexpected existing workspace path safety test: {TEST_SOURCE}")
    else:
        TEST_SOURCE.parent.mkdir(parents=True, exist_ok=True)
        TEST_SOURCE.write_text(TEST_CONTENT, encoding="utf-8")


if __name__ == "__main__":
    apply_patch()

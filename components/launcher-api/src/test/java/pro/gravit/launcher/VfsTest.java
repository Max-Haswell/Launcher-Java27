package pro.gravit.launcher;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pro.gravit.launcher.base.vfs.Vfs;
import pro.gravit.launcher.base.vfs.VfsDirectory;
import pro.gravit.launcher.base.vfs.VfsEntry;
import pro.gravit.launcher.base.vfs.directory.FileVfsDirectory;
import pro.gravit.launcher.base.vfs.directory.OverlayVfsDirectory;
import pro.gravit.launcher.base.vfs.file.UrlVfsFile;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class VfsTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    public void fileVfsDirectoryCannotEscapeItsRoot() throws IOException {
        Path root = Files.createDirectory(temporaryDirectory.resolve("vfs-root"));
        Files.writeString(root.resolve("inside.txt"), "inside");
        Path outside = temporaryDirectory.resolve("outside.txt");
        Files.writeString(outside, "outside");
        FileVfsDirectory directory = new FileVfsDirectory(root);

        Assertions.assertNotNull(directory.resolve(Path.of("inside.txt")));
        Assertions.assertNull(directory.resolve(Path.of("../outside.txt")));
        Assertions.assertNull(directory.resolve(outside.toAbsolutePath()));
        Assertions.assertNull(directory.find("../outside.txt"));
    }

    @Test
    public void vfsUrlPreservesPlusAndRejectsUnknownMounts() throws Exception {
        Path path = Path.of("vfs-plus-test", "a+b.txt");
        Vfs.get().put(path, new UrlVfsFile(URI.create("https://example.com").toURL()));
        var url = URI.create("vfs:/vfs-plus-test/a+b.txt").toURL();

        Assertions.assertNotNull(url.openConnection());
        Assertions.assertThrows(java.io.FileNotFoundException.class,
                () -> URI.create("vfs://missing-mount/file.txt").toURL().openConnection());
    }

    @Test
    public void testVfs() throws Exception {
        List<Path> paths = List.of(
                Path.of("test/testfile.txt"),
                Path.of("test/dir/testfile2.txt")
        );
        Map<Path, VfsEntry> testPaths  = new HashMap<>();
        for(var path : paths) {
            var file = new UrlVfsFile(URI.create("https://example.com").toURL());
            Vfs.get().put(path, file);
            testPaths.put(path, file);
        }
        for(var path : testPaths.entrySet()) {
            Assertions.assertSame(Vfs.get().resolve(path.getKey()), path.getValue());
        }
    }

    @Test
    public void testVfsWithOverlay() throws Exception {
        List<Path> paths = List.of(
                Path.of("test/testfile.txt"),
                Path.of("test/dir/testfile2.txt")
        );
        Path prefix = Path.of("base");
        Map<Path, VfsEntry> testPaths  = new HashMap<>();
        for(var path : paths) {
            var file = new UrlVfsFile(URI.create("https://example.com").toURL());
            Vfs.get().put(prefix.resolve(path), file);
            testPaths.put(path, file);
        }
        Path overlayPrefix = Path.of("oveerlay");
        OverlayVfsDirectory vfsDirectory = new OverlayVfsDirectory(List.of((VfsDirectory) Vfs.get().resolve(prefix)));
        Vfs.get().put(overlayPrefix, vfsDirectory);
        for(var path : testPaths.entrySet()) {
            Assertions.assertSame(Vfs.get().resolve(overlayPrefix.resolve(path.getKey())), path.getValue());
        }
    }
}

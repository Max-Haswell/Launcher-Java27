package pro.gravit.launcher.runtime.backend;

import org.junit.jupiter.api.Test;
import pro.gravit.launcher.base.profiles.optional.actions.OptionalActionFile;
import pro.gravit.launcher.core.hasher.HashedDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedList;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ClientDownloadImplTest {
    @Test
    void remapsDirectoryDescendantsWithoutMatchingSiblingPrefixes() {
        var mappings = new LinkedList<ClientDownloadImpl.PathRemapperData>();
        mappings.add(new ClientDownloadImpl.PathRemapperData("mods/alternate", "mods/original"));
        Function<String, String> remap = ClientDownloadImpl.makePathRemapperFunction(mappings);

        assertEquals("mods/original", remap.apply("mods/alternate"));
        assertEquals("mods/original/config.json", remap.apply("mods/alternate/config.json"));
        assertEquals("mods/alternates/config.json", remap.apply("mods/alternates/config.json"));
    }

    @Test
    void treatsFileActionWithoutMappingsAsAnEmptyAction() {
        var remappings = new LinkedList<ClientDownloadImpl.PathRemapperData>();

        ClientDownloadImpl.addFileActionMappings(new OptionalActionFile(), new HashedDir(), remappings);

        assertEquals(0, remappings.size());
    }

    @Test
    void rejectsDirectoryEntriesThatEscapeTheUpdateRoot() {
        Path root = Path.of("build", "client-update");
        IOException failure = assertThrows(IOException.class,
                () -> ClientDownloadImpl.resolveTargetPath(root, "../outside"));
        org.junit.jupiter.api.Assertions.assertTrue(failure.getMessage().contains("escapes the target directory"));
    }

    @Test
    void rejectsAbsoluteProfileDirectories() {
        String absolutePath = Path.of(System.getProperty("java.io.tmpdir"), "outside").toAbsolutePath().toString();
        IOException failure = assertThrows(IOException.class,
                () -> ClientDownloadImpl.resolveTargetPath(Path.of("build", "updates"), absolutePath));
        org.junit.jupiter.api.Assertions.assertTrue(failure.getMessage().contains("must be relative"));
    }

    @Test
    void resolvesSafeProfileDirectoriesUnderTheUpdateRoot() throws IOException {
        Path root = Path.of("build", "updates");
        Path result = ClientDownloadImpl.resolveTargetPath(root, "profiles/client");
        assertEquals(root.toAbsolutePath().normalize().resolve("profiles/client"), result);
    }
}

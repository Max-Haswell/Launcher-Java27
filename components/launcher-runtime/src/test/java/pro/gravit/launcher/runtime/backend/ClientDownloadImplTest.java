package pro.gravit.launcher.runtime.backend;

import org.junit.jupiter.api.Test;
import pro.gravit.launcher.base.profiles.ClientProfileBuilder;
import pro.gravit.launcher.base.profiles.optional.OptionalFile;
import pro.gravit.launcher.base.profiles.optional.OptionalView;
import pro.gravit.launcher.base.profiles.optional.actions.OptionalActionFile;
import pro.gravit.launcher.core.hasher.HashedDir;

import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.io.IOException;
import java.nio.file.Path;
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
        OptionalFile optional = new OptionalFile();
        optional.name = "optional";
        optional.actions = List.of(new OptionalActionFile());
        ClientProfile profile = new ClientProfileBuilder()
                .setUpdateOptional(new HashSet<>(List.of(optional)))
                .createClientProfile();
        OptionalView view = new OptionalView(profile);
        view.enabled.add(optional);

        var remappings = ClientDownloadImpl.applyOptionalMods(view, new HashedDir());

        assertEquals(0, remappings.size());
    }

    @Test
    void rejectsDirectoryEntriesThatEscapeTheUpdateRoot() {
        Path root = Path.of("build", "client-update");
        IOException failure = assertThrows(IOException.class,
                () -> ClientDownloadImpl.resolveTargetPath(root, "../outside"));
        org.junit.jupiter.api.Assertions.assertTrue(failure.getMessage().contains("escapes the target directory"));
    }
}

package pro.gravit.launchserver.helper;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pro.gravit.launcher.base.profiles.ClientProfileVersions;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MakeProfileHelperTest {
    @TempDir
    Path tempDir;

    @Test
    void forge1122ProfileUsesInstalledLibrariesInsteadOfMissingForgeJar() {
        var profile = MakeProfileHelper.makeProfile(ClientProfileVersions.MINECRAFT_1_12_2, "forge1122",
                new MakeProfileHelper.MakeProfileOptionForge());

        assertTrue(profile.getClassPath().contains("libraries"));
        assertTrue(profile.getClassPath().contains("minecraft.jar"));
        assertFalse(profile.getClassPath().contains("forge.jar"));
    }

    @Test
    void legacyForgeProfileKeepsTheStandaloneForgeJar() {
        var profile = MakeProfileHelper.makeProfile(pro.gravit.launcher.base.profiles.ClientProfile.Version.of("1.12.1"), "legacyForge",
                new MakeProfileHelper.MakeProfileOptionForge());

        assertTrue(profile.getClassPath().contains("forge.jar"));
    }

    @Test
    void detectsLog4jVersionFromClientLibraryDirectory() throws IOException {
        Path log4jVersion = tempDir.resolve("org/apache/logging/log4j/log4j-core/2.14.1");
        Files.createDirectories(log4jVersion);

        MakeProfileHelper.MakeProfileOptionLog4j option = Arrays.stream(MakeProfileHelper.getMakeProfileOptionsFromDir(
                        tempDir, ClientProfileVersions.MINECRAFT_1_20))
                .filter(MakeProfileHelper.MakeProfileOptionLog4j.class::isInstance)
                .map(MakeProfileHelper.MakeProfileOptionLog4j.class::cast)
                .findFirst()
                .orElseThrow();

        assertTrue(option.affected);
    }
}

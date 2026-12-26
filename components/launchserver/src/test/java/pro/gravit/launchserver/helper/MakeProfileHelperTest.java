package pro.gravit.launchserver.helper;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pro.gravit.launcher.base.profiles.ClientProfileVersions;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertTrue;

class MakeProfileHelperTest {
    @TempDir
    Path tempDir;

    @Test
    void detectsLog4jVersionFromClientLibraryDirectory() throws IOException {
        Path log4jVersion = tempDir.resolve("libraries/org/apache/logging/log4j/log4j-core/2.14.1");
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

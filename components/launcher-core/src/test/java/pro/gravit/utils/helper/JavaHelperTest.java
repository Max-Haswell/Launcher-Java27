package pro.gravit.utils.helper;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JavaHelperTest {
    @TempDir
    Path tempDir;

    @Test
    void parsesJava27ReleaseVersions() {
        JavaHelper.JavaVersionAndBuild version = JavaHelper.getJavaVersion("27.0.1");

        Assertions.assertEquals(27, version.version);
        Assertions.assertEquals(1, version.build);
    }

    @Test
    void parsesJava27EarlyAccessVersions() {
        JavaHelper.JavaVersionAndBuild version = JavaHelper.getJavaVersion("27-ea");

        Assertions.assertEquals(27, version.version);
        Assertions.assertEquals(0, version.build);
    }

    @Test
    void searchesJavaInstallationsAndClosesDirectoryStream() throws IOException {
        Path installation = Files.createDirectory(tempDir.resolve("jdk-17"));
        Files.createDirectories(installation.resolve("bin"));
        Files.writeString(installation.resolve("bin").resolve(JVMHelper.OS_TYPE == JVMHelper.OS.MUSTDIE ? "java.exe" : "java"), "");
        Files.writeString(installation.resolve("release"), "JAVA_VERSION=\"17.0.10\"\nMODULES=\"java.base\"\n");

        List<String> javaPaths = new ArrayList<>();
        List<JavaHelper.JavaVersion> results = new ArrayList<>();
        JavaHelper.trySearchJava(javaPaths, results, tempDir);

        assertEquals(1, results.size());
        assertEquals(installation, results.getFirst().jvmDir);
        assertTrue(javaPaths.contains(installation.toAbsolutePath().toString()));
    }
}

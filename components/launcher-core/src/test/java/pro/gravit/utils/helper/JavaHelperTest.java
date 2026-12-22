package pro.gravit.utils.helper;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class JavaHelperTest {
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
}

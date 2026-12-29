from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
MODULES = ROOT / "modules"
INSTALLERS = MODULES / "MirrorHelper_module/src/main/java/pro/gravit/launchermodules/mirrorhelper/installers"
SOURCES = ("FabricInstallerCommand.java", "QuiltInstallerCommand.java")
NEW_METHOD = """    public static NamedURL makeURL(String mavenUrl, String mavenId) throws URISyntaxException, MalformedURLException {
        String artifact = MavenRepositoryUrl.artifactPath(mavenId);
        URL url = MavenRepositoryUrl.resolve(mavenUrl, mavenId);
        return new NamedURL(url, artifact);
    }
"""
HELPER_SOURCE = INSTALLERS / "MavenRepositoryUrl.java"
HELPER_CONTENT = """package pro.gravit.launchermodules.mirrorhelper.installers;

import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;

final class MavenRepositoryUrl {
    private MavenRepositoryUrl() {
    }

    static String artifactPath(String mavenCoordinate) {
        if (mavenCoordinate == null) {
            throw new IllegalArgumentException("Maven coordinate must be specified");
        }
        String[] parts = mavenCoordinate.split(":", -1);
        if (parts.length != 3
                || !parts[0].matches("[A-Za-z0-9_-]+(?:\\\\.[A-Za-z0-9_-]+)*")
                || !isSafeCoordinatePart(parts[1])
                || !isSafeCoordinatePart(parts[2])) {
            throw new IllegalArgumentException("Invalid Maven coordinate: " + mavenCoordinate);
        }
        return "%s/%s/%s/%s-%s.jar".formatted(parts[0].replace('.', '/'),
                parts[1], parts[2], parts[1], parts[2]);
    }

    static URL resolve(String repositoryUrl, String mavenCoordinate) throws URISyntaxException, MalformedURLException {
        if (repositoryUrl == null || repositoryUrl.isBlank()) {
            throw new MalformedURLException("Maven repository URL must be specified");
        }
        URI uri = new URI(repositoryUrl.endsWith("/") ? repositoryUrl : repositoryUrl + "/");
        String scheme = uri.getScheme();
        if (uri.getHost() == null || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
            throw new MalformedURLException("Invalid Maven repository URL: " + repositoryUrl);
        }
        return uri.resolve(artifactPath(mavenCoordinate)).toURL();
    }

    private static boolean isSafeCoordinatePart(String part) {
        return part != null && !part.isBlank() && !part.equals(".") && !part.equals("..")
                && part.matches("[A-Za-z0-9_.+-]+");
    }
}
"""
TEST_SOURCE = MODULES / "MirrorHelper_module/src/test/java/pro/gravit/launchermodules/mirrorhelper/installers/MavenRepositoryUrlTest.java"
TEST_CONTENT = """package pro.gravit.launchermodules.mirrorhelper.installers;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MavenRepositoryUrlTest {
    @Test
    void resolvesMavenCoordinatesWithOrWithoutTrailingSlash() throws Exception {
        String expected = "https://repo.example/maven/org/example/library/1.2.3/library-1.2.3.jar";

        assertEquals(expected, MavenRepositoryUrl.resolve("https://repo.example/maven", "org.example:library:1.2.3").toString());
        assertEquals(expected, MavenRepositoryUrl.resolve("https://repo.example/maven/", "org.example:library:1.2.3").toString());
    }

    @Test
    void rejectsMalformedAndPathTraversalCoordinates() {
        assertThrows(IllegalArgumentException.class,
                () -> MavenRepositoryUrl.artifactPath("org.example:../../outside:1.0"));
        assertThrows(IllegalArgumentException.class,
                () -> MavenRepositoryUrl.artifactPath("org.example:library"));
    }
}
"""
OLD_METHODS = {
    "FabricInstallerCommand.java": """    public static NamedURL makeURL(String mavenUrl, String mavenId) throws URISyntaxException, MalformedURLException {
        //
        String[] mavenIdSplit = mavenId.split(\":\");
        String artifact = \"%s/%s/%s/%s-%s.jar\".formatted(mavenIdSplit[0].replaceAll(\"\\\\.\", \"/\"),
                mavenIdSplit[1], mavenIdSplit[2], mavenIdSplit[1], mavenIdSplit[2]);
        //
        URI baseUri = new URI(mavenUrl);
        if(mavenUrl.endsWith(\"/\")) {
            String scheme = baseUri.getScheme();
            String host = baseUri.getHost();
            int port = baseUri.getPort();
            if (port != -1)
                host = host + \":\" + port;
            String path = baseUri.getPath();
            URL url = new URI(scheme, host, path + artifact, \"\", \"\").toURL();
            return new NamedURL(url, artifact);
        }
        return new NamedURL(baseUri.toURL(), artifact);
    }
""",
    "QuiltInstallerCommand.java": """    public static NamedURL makeURL(String mavenUrl, String mavenId) throws URISyntaxException, MalformedURLException {
        URI baseUri = new URI(mavenUrl);
        String scheme = baseUri.getScheme();
        String host = baseUri.getHost();
        int port = baseUri.getPort();
        if (port != -1)
            host = host + \":\" + port;
        String path = baseUri.getPath();
        //
        String[] mavenIdSplit = mavenId.split(\":\");
        String artifact = \"%s/%s/%s/%s-%s.jar\".formatted(mavenIdSplit[0].replaceAll(\"\\\\.\", \"/\"),
                mavenIdSplit[1], mavenIdSplit[2], mavenIdSplit[1], mavenIdSplit[2]);
        //
        URL url = new URI(scheme, host, path + artifact, \"\", \"\").toURL();
        return new NamedURL(url, artifact);
    }
""",
}


def patch_text(source: str, file_name: str) -> str:
    if NEW_METHOD in source:
        return source
    old = OLD_METHODS[file_name]
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"Cannot patch Maven repository URL resolution in {file_name}: expected one method, found {count}")
    source = source.replace(old, NEW_METHOD, 1)
    source = source.replace("import java.net.URI;\n", "")
    return source


def write_exact(path: Path, content: str) -> None:
    if path.exists():
        if path.read_text(encoding="utf-8") != content:
            raise SystemExit(f"Unexpected existing Maven URL fix file: {path}")
        return
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(content, encoding="utf-8")


def apply_patch() -> None:
    for file_name in SOURCES:
        path = INSTALLERS / file_name
        source = path.read_text(encoding="utf-8")
        patched = patch_text(source, file_name)
        if patched != source:
            path.write_text(patched, encoding="utf-8")
    write_exact(HELPER_SOURCE, HELPER_CONTENT)
    write_exact(TEST_SOURCE, TEST_CONTENT)


if __name__ == "__main__":
    apply_patch()

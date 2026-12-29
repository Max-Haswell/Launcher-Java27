from pathlib import Path
import subprocess


ROOT = Path(__file__).resolve().parent.parent
MODULES = ROOT / "modules"
PATCH = ROOT / "scripts/patch_prism_install_arguments.patch"
TEST_SOURCE = MODULES / "MirrorHelper_module/src/test/java/pro/gravit/launchermodules/mirrorhelper/PrismInstallClientTest.java"
TEST_CONTENT = r'''package pro.gravit.launchermodules.mirrorhelper;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PrismInstallClientTest {
    @Test
    void readsMinecraftArgumentsWithoutOverwritingMainClass() {
        var json = JsonParser.parseString("""
                {
                  "libraries": [],
                  "mainClass": "example.Client",
                  "minecraftArguments": "--username player"
                }
                """).getAsJsonObject();

        var client = PrismInstallClient.getPrismClient(json);

        assertEquals("example.Client", client.mainClass);
        assertEquals("--username player", client.minecraftArguments);
    }
}
'''


def apply_patch() -> None:
    already_applied = subprocess.run(
        ["git", "-C", str(MODULES), "apply", "--reverse", "--check", str(PATCH)],
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
        check=False,
    )
    if already_applied.returncode != 0:
        subprocess.run(["git", "-C", str(MODULES), "apply", "--check", str(PATCH)], check=True)
        subprocess.run(["git", "-C", str(MODULES), "apply", str(PATCH)], check=True)

    if TEST_SOURCE.exists():
        if TEST_SOURCE.read_text(encoding="utf-8") != TEST_CONTENT:
            raise SystemExit(f"Unexpected existing Prism argument test: {TEST_SOURCE}")
    else:
        TEST_SOURCE.parent.mkdir(parents=True, exist_ok=True)
        TEST_SOURCE.write_text(TEST_CONTENT, encoding="utf-8")


if __name__ == "__main__":
    apply_patch()

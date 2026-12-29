from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
BUILD_FILE = ROOT / "modules/build.gradle.kts"
OLD = """        maven {
            url = uri(\"https://maven.gravitlauncher.com/\")
        }
"""
NEW = """        // Fallback for GitHub-hosted artifacts that are also published through JitPack.
        maven {
            url = uri(\"https://jitpack.io\")
        }
        maven {
            url = uri(\"https://maven.gravitlauncher.com/\")
        }
"""


def apply_patch() -> None:
    source = BUILD_FILE.read_text(encoding="utf-8")
    if NEW in source:
        return
    if source.count(OLD) != 1:
        raise SystemExit(f"Cannot add JitPack fallback repository: expected one module repository block, found {source.count(OLD)}")
    BUILD_FILE.write_text(source.replace(OLD, NEW, 1), encoding="utf-8")


if __name__ == "__main__":
    apply_patch()

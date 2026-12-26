from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
SOURCES = {
    "FabricInstallerCommand.java": ("Fabric",),
    "QuiltInstallerCommand.java": ("Quilt",),
}
BASE = ROOT / "modules/MirrorHelper_module/src/main/java/pro/gravit/launchermodules/mirrorhelper/installers"
AUTHLIB_SOURCE = ROOT / "modules/MirrorHelper_module/src/main/java/pro/gravit/launchermodules/mirrorhelper/commands/PatchAuthlibCommand.java"
AUTHLIB_LIST_OLD = """            Optional<Path> authlibDir = Files.list(dir.resolve(\"libraries/com/mojang/authlib\")).findFirst();
            if (authlibDir.isEmpty()) {
                throw new FileNotFoundException(\"Directory %s empty or not found\".formatted(dir.resolve(\"com/mojang/authlib\")));
            }
            originalAuthlib = Files.list(authlibDir.get()).findFirst().orElseThrow();
"""
AUTHLIB_LIST_NEW = """            Optional<Path> authlibDir;
            try (var authlibDirs = Files.list(dir.resolve(\"libraries/com/mojang/authlib\"))) {
                authlibDir = authlibDirs.findFirst();
            }
            if (authlibDir.isEmpty()) {
                throw new FileNotFoundException(\"Directory %s empty or not found\".formatted(dir.resolve(\"com/mojang/authlib\")));
            }
            try (var authlibFiles = Files.list(authlibDir.get())) {
                originalAuthlib = authlibFiles.findFirst().orElseThrow();
            }
"""

PROCESS_OLD = """        Process process = new ProcessBuilder(processArgs).inheritIO().start();
        process.waitFor();
"""

LIST_OLD = """        Path fabricClientDir = Files.list(vanillaDir.resolve("versions")).findFirst().orElseThrow();
        Path fabricProfileFile = Files.list(fabricClientDir).filter(p -> p.getFileName().toString().endsWith(".json")).findFirst().orElseThrow();
"""
LIST_NEW = """        Path fabricClientDir;
        try (var versionDirs = Files.list(vanillaDir.resolve("versions"))) {
            fabricClientDir = versionDirs.findFirst().orElseThrow();
        }
        Path fabricProfileFile;
        try (var profileFiles = Files.list(fabricClientDir)) {
            fabricProfileFile = profileFiles.filter(p -> p.getFileName().toString().endsWith(".json")).findFirst().orElseThrow();
        }
"""


def patch_text(source: str, loader: str) -> str:
    process_new = f"""        Process process = new ProcessBuilder(processArgs).inheritIO().start();
        int exitCode = process.waitFor();
        if (exitCode != 0) {{
            throw new java.io.IOException(\"{loader} installer failed with exit code \" + exitCode);
        }}
"""

    if process_new not in source:
        count = source.count(PROCESS_OLD)
        if count != 1:
            raise SystemExit(f"Cannot patch {loader} installer exit handling: expected one process block, found {count}")
        source = source.replace(PROCESS_OLD, process_new, 1)

    if LIST_NEW not in source:
        count = source.count(LIST_OLD)
        if count != 1:
            raise SystemExit(f"Cannot patch {loader} installer stream handling: expected one Files.list block, found {count}")
        source = source.replace(LIST_OLD, LIST_NEW, 1)

    return source


def patch_authlib_text(source: str) -> str:
    if AUTHLIB_LIST_NEW in source:
        return source
    count = source.count(AUTHLIB_LIST_OLD)
    if count != 1:
        raise SystemExit(f"Cannot patch authlib directory streams: expected one Files.list block, found {count}")
    return source.replace(AUTHLIB_LIST_OLD, AUTHLIB_LIST_NEW, 1)


def main() -> None:
    for file_name, (loader,) in SOURCES.items():
        path = BASE / file_name
        source = path.read_text(encoding="utf-8")
        patched = patch_text(source, loader)
        if patched != source:
            path.write_text(patched, encoding="utf-8")

    source = AUTHLIB_SOURCE.read_text(encoding="utf-8")
    patched = patch_authlib_text(source)
    if patched != source:
        AUTHLIB_SOURCE.write_text(patched, encoding="utf-8")


if __name__ == "__main__":
    main()

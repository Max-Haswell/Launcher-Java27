from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
PATCHES = {
    "modules/OpenSSLSignCode_module/src/main/java/pro/gravit/launchermodules/osslsigncode/SigntoolTask.java": (
        """        try {
            process.waitFor();
        } catch (InterruptedException ignored) {
        }
""",
        """        try {
            process.waitFor();
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while signing executable with signtool", e);
        }
""",
    ),
    "modules/OpenSSLSignCode_module/src/main/java/pro/gravit/launchermodules/osslsigncode/OSSLSignTask.java": (
        """        try {
            process.waitFor();
        } catch (InterruptedException ignored) {

        }
""",
        """        try {
            process.waitFor();
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while signing executable with osslsigncode", e);
        }
""",
    ),
    "modules/MojangSupport_module/src/main/java/pro/gravit/launchermodules/mojangsupport/MicrosoftAuthCoreProvider.java": (
        """        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
        logger.debug("Minecraft entitlements: {}", response.body());
""",
        """        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while checking Minecraft ownership", e);
        }
        logger.debug("Minecraft entitlements: {}", response.body());
""",
    ),
    "modules/SentryProGuardUpload_module/src/main/java/pro/gravit/launchermodules/sentryproguardupload/SentryProguardUploadModule.java": (
        """            } catch (InterruptedException e) {
                throw new IOException(e);
            }
""",
        """            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Interrupted while uploading ProGuard mapping", e);
            }
""",
    ),
}


def patch_text(source: str, old: str, new: str, label: str) -> str:
    if new in source:
        return source
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"Cannot apply module interruption fix ({label}): expected one match, found {count}")
    return source.replace(old, new, 1)


def main() -> None:
    for relative_path, (old, new) in PATCHES.items():
        path = ROOT / relative_path
        source = path.read_text(encoding="utf-8")
        patched = patch_text(source, old, new, relative_path)
        if patched != source:
            path.write_text(patched, encoding="utf-8")


if __name__ == "__main__":
    main()

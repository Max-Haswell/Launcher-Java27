from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
MODULES = ROOT / "modules"

OPENSSL_FILES = {
    "SigntoolTask.java": (
        "Signtool process return %d",
        "Signtool signing interrupted",
        """        try {
            process.waitFor();
        } catch (InterruptedException ignored) {
        }
        if (process.exitValue() != 0) {
            throw new RuntimeException("Signtool process return %d".formatted(process.exitValue()));
        }
""",
    ),
    "OSSLSignTask.java": (
        "OSSLSignCode process return %d",
        "OpenSSL signing interrupted",
        """        try {
            process.waitFor();
        } catch (InterruptedException ignored) {

        }
        if (process.exitValue() != 0) {
            throw new RuntimeException("OSSLSignCode process return %d".formatted(process.exitValue()));
        }
""",
    ),
}


def replace_once(source: str, old: str, new: str, description: str) -> str:
    if new in source:
        return source
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"Cannot patch {description}: expected one source block, found {count}")
    return source.replace(old, new, 1)


def patch_signer(source: str, message: str, interrupted_message: str, old: str) -> str:
    new = f"""        int exitCode;
        try {{
            exitCode = process.waitFor();
        }} catch (InterruptedException e) {{
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException(\"{interrupted_message}\", e);
        }}
        if (exitCode != 0) {{
            throw new IOException(\"{message}\".formatted(exitCode));
        }}
"""
    return replace_once(source, old, new, f"{interrupted_message} exit handling")


def patch_systemd(source: str) -> str:
    old = """        } catch (IOException | InterruptedException e) {
            logger.error("Systemd-notify error", e);
        }
"""
    new = """        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logger.error("Systemd-notify interrupted", e);
        } catch (IOException e) {
            logger.error("Systemd-notify error", e);
        }
"""
    return replace_once(source, old, new, "systemd-notify interrupt handling")


def patch_signer_text(source: str, signer: str) -> str:
    message, interrupted_message, old = OPENSSL_FILES[signer]
    return patch_signer(source, message, interrupted_message, old)


def main() -> None:
    openssl_dir = MODULES / "OpenSSLSignCode_module/src/main/java/pro/gravit/launchermodules/osslsigncode"
    for signer in OPENSSL_FILES:
        path = openssl_dir / signer
        source = path.read_text(encoding="utf-8")
        patched = patch_signer_text(source, signer)
        if patched != source:
            path.write_text(patched, encoding="utf-8")

    systemd_path = MODULES / "SystemdNotifer_module/src/main/java/pro/gravit/launchermodules/systemdnotify/SystemdNotifyModule.java"
    source = systemd_path.read_text(encoding="utf-8")
    patched = patch_systemd(source)
    if patched != source:
        systemd_path.write_text(patched, encoding="utf-8")


if __name__ == "__main__":
    main()

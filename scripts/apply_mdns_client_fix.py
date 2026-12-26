from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
MDNS_CLIENT_SERVICE = ROOT / "modules/mDNSClientside_lmodule/src/main/java/pro/gravit/launchermodules/mdnsclient/MDNSService.java"

OLD = """        this.serviceType = serviceType;
        this.jmDNS = JmDNS.create();
    }
"""
NEW = """        this.serviceType = serviceType;
        this.jmDNS = JmDNS.create();
        this.jmDNS.addServiceListener(serviceType, this);
    }
"""


def patch_source(source: str) -> str:
    if NEW in source:
        return source
    count = source.count(OLD)
    if count != 1:
        raise SystemExit(f"Cannot patch mDNS client: expected one constructor block, found {count}")
    return source.replace(OLD, NEW, 1)


def main() -> None:
    source = MDNS_CLIENT_SERVICE.read_text(encoding="utf-8")
    patched = patch_source(source)
    if patched != source:
        MDNS_CLIENT_SERVICE.write_text(patched, encoding="utf-8")


if __name__ == "__main__":
    main()

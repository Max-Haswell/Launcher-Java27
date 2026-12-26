from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "modules/RemoteControl_module/src/main/java/pro/gravit/launchermodules/remotecontrol/RemoteControlWebSeverlet.java"
OLD = """    public static class LogLinesContainer implements Consumer<LogEvent> {
        public List<LogEventView> lines = new ArrayList<>();

        @Override
        public void accept(LogEvent logEvent) {
            lines.add(new LogEventView(logEvent));
        }
    }
"""
NEW = """    public static class LogLinesContainer implements Consumer<LogEvent> {
        private final long sourceThreadId = Thread.currentThread().threadId();
        public List<LogEventView> lines = new java.util.concurrent.CopyOnWriteArrayList<>();

        @Override
        public void accept(LogEvent logEvent) {
            if (logEvent.getThreadId() == sourceThreadId) {
                lines.add(new LogEventView(logEvent));
            }
        }
    }
"""


def patch_text(source: str) -> str:
    if NEW in source:
        return source
    count = source.count(OLD)
    if count != 1:
        raise SystemExit(f"Cannot isolate RemoteControl log capture: expected one container, found {count}")
    return source.replace(OLD, NEW, 1)


def main() -> None:
    source = SOURCE.read_text(encoding="utf-8")
    patched = patch_text(source)
    if patched != source:
        SOURCE.write_text(patched, encoding="utf-8")


if __name__ == "__main__":
    main()

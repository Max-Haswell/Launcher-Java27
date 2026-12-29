package pro.gravit.launchserver.components;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import pro.gravit.launchserver.Reconfigurable;
import pro.gravit.utils.command.Command;
import pro.gravit.utils.command.SubCommand;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public abstract class AbstractLimiter<T> extends Component implements Reconfigurable {
    public List<T> exclude = new ArrayList<>();
    protected final transient Map<T, LimitEntry> map = Collections.synchronizedMap(new HashMap<>());
    private transient final Logger logger = LogManager.getLogger();
    public int rateLimit;
    public long rateLimitMillis;

    @Override
    public Map<String, Command> getCommands() {
        Map<String, Command> commands = new HashMap<>();
        commands.put("gc", new SubCommand() {
            @Override
            public void invoke(String... args) {
                long size = map.size();
                garbageCollection();
                logger.info("Cleared {} entity", size);
            }
        });
        commands.put("clear", new SubCommand() {
            @Override
            public void invoke(String... args) {
                long size = map.size();
                map.clear();
                logger.info("Cleared {} entity", size);
            }
        });
        commands.put("addExclude", new SubCommand() {
            @Override
            public void invoke(String... args) throws Exception {
                verifyArgs(args, 1);
                synchronized (exclude) {
                    exclude.add(getFromString(args[0]));
                }
            }
        });
        commands.put("rmExclude", new SubCommand() {
            @Override
            public void invoke(String... args) throws Exception {
                verifyArgs(args, 1);
                synchronized (exclude) {
                    exclude.remove(getFromString(args[0]));
                }
            }
        });
        commands.put("clearExclude", new SubCommand() {
            @Override
            public void invoke(String... args) {
                synchronized (exclude) {
                    exclude.clear();
                }
            }
        });

        return commands;
    }

    protected abstract T getFromString(String str);

    public void garbageCollection() {
        long time = System.currentTimeMillis();
        synchronized (map) {
            map.entrySet().removeIf((e) -> e.getValue().time + rateLimitMillis < time);
        }
    }

    public boolean check(T address) {
        synchronized (exclude) {
            if (exclude.contains(address)) return true;
        }
        if (rateLimit <= 0) return false;

        synchronized (map) {
            long time = System.currentTimeMillis();
            LimitEntry entry = map.get(address);
            if (entry == null || entry.time + rateLimitMillis < time) {
                map.put(address, new LimitEntry(time, 1));
                return true;
            }
            if (entry.trys < rateLimit) {
                map.put(address, new LimitEntry(time, entry.trys + 1));
                return true;
            }
            return false;
        }
    }

    protected static class LimitEntry {
        final long time;
        final int trys;

        public LimitEntry(long time, int trys) {
            this.time = time;
            this.trys = trys;
        }
    }
}

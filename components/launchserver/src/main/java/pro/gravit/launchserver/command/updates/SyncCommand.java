package pro.gravit.launchserver.command.updates;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import pro.gravit.launchserver.LaunchServer;
import pro.gravit.launchserver.auth.profiles.LocalProfilesProvider;
import pro.gravit.launchserver.command.Command;
import pro.gravit.utils.command.CommandException;

public final class SyncCommand extends Command {
    private static final Logger logger = LogManager.getLogger(SyncCommand.class);
    private final SyncMode mode;

    public SyncCommand(LaunchServer server, SyncMode mode) {
        super(server);
        this.mode = mode;
    }

    @Override
    public String getArgsDescription() {
        return "[]";
    }

    @Override
    public String getUsageDescription() {
        return switch (mode) {
            case PROFILES -> "reload local profiles from disk";
            case UPDATES -> "recalculate local update directory hashes";
            case ALL -> "reload local profiles and updates";
        };
    }

    @Override
    public void invoke(String... args) throws Exception {
        verifyArgs(args, 0);
        if (!(server.config.profilesProvider instanceof LocalProfilesProvider provider)) {
            throw new CommandException("Sync commands require the local profiles provider");
        }

        switch (mode) {
            case PROFILES -> {
                provider.syncProfiles();
                logger.info("Profiles synced");
            }
            case UPDATES -> {
                provider.syncUpdates();
                logger.info("Updates directory synced");
            }
            case ALL -> {
                provider.syncAll();
                logger.info("Profiles and updates synced");
            }
        }
    }

    public enum SyncMode {
        PROFILES,
        UPDATES,
        ALL
    }
}

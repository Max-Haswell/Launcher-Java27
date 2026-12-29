package pro.gravit.launchserver.auth.core.openid;

import org.junit.jupiter.api.Test;
import pro.gravit.launcher.base.ClientPermissions;
import pro.gravit.launchserver.auth.HikariSQLSourceConfig;
import pro.gravit.launchserver.auth.core.User;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Savepoint;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SQLUserStoreTest {
    @Test
    void insertsNewUserWithValidDeleteStatement() {
        RecordingJdbc jdbc = new RecordingJdbc(0);
        SQLUserStore store = new SQLUserStore(jdbc.config());
        User user = user("new-name", UUID.randomUUID());

        store.createOrUpdateUser(user);

        assertEquals(List.of(
                "delete from `gravit_user` where username = ? and uuid <> ?",
                "update `gravit_user` set username = ? where uuid = ?",
                "insert into `gravit_user` (uuid, username) values (?, ?)"
        ), jdbc.preparedStatements);
        assertEquals(jdbc.preparedStatements, jdbc.executedStatements);
    }

    @Test
    void updatesUsernameForAnExistingStableUuidInsteadOfInsertingDuplicateUuid() {
        RecordingJdbc jdbc = new RecordingJdbc(1);
        SQLUserStore store = new SQLUserStore(jdbc.config());

        store.createOrUpdateUser(user("renamed-user", UUID.randomUUID()));

        assertEquals(List.of(
                "delete from `gravit_user` where username = ? and uuid <> ?",
                "update `gravit_user` set username = ? where uuid = ?"
        ), jdbc.executedStatements);
    }

    private static User user(String username, UUID uuid) {
        return new UserEntity(username, uuid, new ClientPermissions());
    }

    private static final class RecordingJdbc {
        private final int rowsUpdated;
        private final List<String> preparedStatements = new ArrayList<>();
        private final List<String> executedStatements = new ArrayList<>();

        private RecordingJdbc(int rowsUpdated) {
            this.rowsUpdated = rowsUpdated;
        }

        private HikariSQLSourceConfig config() {
            return new HikariSQLSourceConfig() {
                @Override
                public Connection getConnection() {
                    return connection();
                }
            };
        }

        private Connection connection() {
            return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                    new Class<?>[]{Connection.class}, (proxy, method, args) -> switch (method.getName()) {
                        case "setAutoCommit", "commit", "close", "rollback" -> null;
                        case "setSavepoint" -> new Savepoint() {
                            @Override
                            public int getSavepointId() {
                                return 1;
                            }

                            @Override
                            public String getSavepointName() {
                                return "test";
                            }
                        };
                        case "prepareStatement" -> prepareStatement((String) args[0]);
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
        }

        private PreparedStatement prepareStatement(String sql) {
            preparedStatements.add(sql.trim());
            return (PreparedStatement) Proxy.newProxyInstance(PreparedStatement.class.getClassLoader(),
                    new Class<?>[]{PreparedStatement.class}, (proxy, method, args) -> switch (method.getName()) {
                        case "setString", "close" -> null;
                        case "execute" -> {
                            executedStatements.add(sql.trim());
                            yield false;
                        }
                        case "executeUpdate" -> {
                            executedStatements.add(sql.trim());
                            yield rowsUpdated;
                        }
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
        }
    }
}

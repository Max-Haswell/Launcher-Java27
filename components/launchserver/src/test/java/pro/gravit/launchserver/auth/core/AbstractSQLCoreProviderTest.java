package pro.gravit.launchserver.auth.core;

import org.junit.jupiter.api.Test;
import pro.gravit.launcher.base.request.auth.AuthRequest;
import pro.gravit.launcher.base.request.auth.password.AuthPlainPassword;
import pro.gravit.launcher.base.request.auth.password.AuthTOTPPassword;
import pro.gravit.launchserver.auth.AuthException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AbstractSQLCoreProviderTest {
    @Test
    void rolePermissionQueryUsesConfiguredRoleNameColumn() {
        String query = AbstractSQLCoreProvider.makeRolePermissionsQuery(
                "permission", "user_permissions", "user_uuid",
                "roles", "role_uuid", "role_name");

        assertTrue(query.contains("r.role_name = substring(req.permission FROM 6)"));
        assertFalse(query.contains("r.name = substring"));
    }

    @Test
    void acceptsExactlyPasswordAndTotpFactors() {
        assertDoesNotThrow(() -> AbstractSQLCoreProvider.validateMultiPasswordSize(List.of(
                new AuthPlainPassword("password"),
                new AuthTOTPPassword("123456")
        )));
    }

    @Test
    void rejectsNullPasswordList() {
        assertThrows(AuthException.class, () -> AbstractSQLCoreProvider.validateMultiPasswordSize(null));
    }

    @Test
    void rejectsPasswordListWithFewerThanTwoFactors() {
        assertThrows(AuthException.class, () -> AbstractSQLCoreProvider.validateMultiPasswordSize(List.of(
                new AuthPlainPassword("password")
        )));
    }

    @Test
    void rejectsPasswordListWithExtraFactors() {
        assertThrows(AuthException.class, () -> AbstractSQLCoreProvider.validateMultiPasswordSize(List.of(
                new AuthPlainPassword("password"),
                new AuthPlainPassword("totp"),
                new AuthPlainPassword("unexpected")
        )));
    }
}

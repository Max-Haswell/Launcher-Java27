package pro.gravit.launchserver.auth.core;

import org.junit.jupiter.api.Test;
import pro.gravit.launcher.base.request.auth.AuthRequest;
import pro.gravit.launcher.base.request.auth.password.AuthPlainPassword;
import pro.gravit.launcher.base.request.auth.password.AuthTOTPPassword;
import pro.gravit.launchserver.auth.AuthException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AbstractSQLCoreProviderTest {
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

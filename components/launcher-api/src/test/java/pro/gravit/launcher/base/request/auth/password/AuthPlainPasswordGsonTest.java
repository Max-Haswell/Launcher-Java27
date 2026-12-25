package pro.gravit.launcher.base.request.auth.password;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AuthPlainPasswordGsonTest {
    private final Gson gson = new Gson();

    @Test
    void deserializesNetworkPasswordWithoutMutatingFinalField() {
        AuthPlainPassword password = gson.fromJson("{\"password\":\"test-password\"}", AuthPlainPassword.class);

        assertEquals("test-password", password.password);
        assertEquals("{\"password\":\"test-password\"}", gson.toJson(password));
    }
}

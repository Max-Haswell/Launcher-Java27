package pro.gravit.launchserver.auth.core.openid;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class QueryBuilderTest {
    @Test
    void appendsAuthorizationParametersToExistingQuery() {
        String uri = QueryBuilder.get("https://identity.example/authorize?tenant=custom")
                .addQuery("client_id", "launcher")
                .addQuery("redirect_uri", "https://launcher.example/callback")
                .toUriString();

        assertEquals("https://identity.example/authorize?tenant=custom&client_id=launcher&redirect_uri=https%3A%2F%2Flauncher.example%2Fcallback", uri);
    }

    @Test
    void appendsParametersBeforeFragment() {
        String uri = QueryBuilder.get("https://identity.example/authorize?tenant=custom#login")
                .addQuery("client_id", "launcher")
                .toUriString();

        assertEquals("https://identity.example/authorize?tenant=custom&client_id=launcher#login", uri);
    }

    @Test
    void postBuilderStillReturnsOnlyEncodedFormBody() {
        String body = QueryBuilder.post()
                .addQuery("grant_type", "authorization_code")
                .addQuery("code", "a b")
                .toString();

        assertEquals("grant_type=authorization_code&code=a+b", body);
    }
}

package pro.gravit.launcher.base.profiles;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class ClientProfileGsonSerializerTest {
    private static Gson newGson() {
        return new GsonBuilder()
                .registerTypeAdapter(ClientProfile.Version.class, new ClientProfile.Version.GsonSerializer())
                .registerTypeAdapter(ClientProfile.class, new ClientProfile.GsonSerializer())
                .create();
    }

    @Test
    void deserializesThroughBuilderAndSerializesRoundTrip() {
        Gson gson = newGson();
        ClientProfile profile = gson.fromJson("""
                {
                  "title": "Techno",
                  "version": "1.7.10",
                  "dir": "Techno",
                  "classLoaderConfig": "LAUNCHER"
                }
                """, ClientProfile.class);

        assertNotNull(profile);
        assertEquals("Techno", profile.getTitle());
        assertEquals("1.7.10", profile.getVersion().toString());
        assertEquals("Techno", profile.getDir());
        assertEquals(27, profile.getRecommendJavaVersion());

        ClientProfile roundTrip = gson.fromJson(gson.toJson(profile), ClientProfile.class);
        assertEquals(profile.getTitle(), roundTrip.getTitle());
        assertEquals(profile.getVersion().toString(), roundTrip.getVersion().toString());
        assertEquals(profile.getDir(), roundTrip.getDir());
    }
}

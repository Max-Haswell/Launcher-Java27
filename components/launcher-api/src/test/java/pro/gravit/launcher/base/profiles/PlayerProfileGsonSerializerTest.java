package pro.gravit.launcher.base.profiles;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class PlayerProfileGsonSerializerTest {
    private static Gson newGson() {
        return new GsonBuilder()
                .registerTypeAdapter(PlayerProfile.class, new PlayerProfile.GsonSerializer())
                .create();
    }

    @Test
    void deserializesLegacyProfileJsonAndSerializesItWithoutChangingItsShape() {
        Gson gson = newGson();
        UUID expectedUuid = UUID.fromString("12345678-1234-5678-9abc-def012345678");
        String legacyJson = """
                {
                  "uuid": "12345678-1234-5678-9abc-def012345678",
                  "username": "TestPlayer",
                  "assets": {},
                  "properties": {"legacyProperty": "legacyValue"}
                }
                """;

        PlayerProfile profile = gson.fromJson(legacyJson, PlayerProfile.class);

        assertNotNull(profile);
        assertEquals(expectedUuid, profile.uuid);
        assertEquals(expectedUuid, profile.getUUID());
        assertEquals("TestPlayer", profile.username);
        assertEquals("legacyValue", profile.properties.get("legacyProperty"));

        JsonObject serialized = gson.toJsonTree(profile).getAsJsonObject();
        assertEquals(expectedUuid.toString(), serialized.get("uuid").getAsString());
        assertEquals("TestPlayer", serialized.get("username").getAsString());
        assertEquals(0, serialized.getAsJsonObject("assets").size());
        assertEquals("legacyValue", serialized.getAsJsonObject("properties").get("legacyProperty").getAsString());

        PlayerProfile roundTrip = gson.fromJson(serialized, PlayerProfile.class);
        assertEquals(expectedUuid, roundTrip.getUUID());
        assertEquals(profile.username, roundTrip.username);
        assertEquals(profile.assets, roundTrip.assets);
        assertEquals(profile.properties, roundTrip.properties);
    }
}

package pro.gravit.launcher.base.profiles;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import com.google.gson.reflect.TypeToken;
import pro.gravit.launcher.core.api.model.User;
import pro.gravit.utils.helper.IOHelper;

import java.lang.reflect.Type;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public final class PlayerProfile implements User {

    public final UUID uuid;
    public final String username;
    public final Map<String, Texture> assets;
    public final Map<String, String> properties;

    /**
     * Keeps the existing profile JSON shape while ensuring immutable fields are set by
     * the constructor instead of being mutated reflectively by Gson.
     */
    public static class GsonSerializer implements JsonSerializer<PlayerProfile>, JsonDeserializer<PlayerProfile> {
        private static final Type ASSETS_TYPE = new TypeToken<Map<String, Texture>>() { }.getType();
        private static final Type PROPERTIES_TYPE = new TypeToken<Map<String, String>>() { }.getType();

        @Override
        public PlayerProfile deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) throws JsonParseException {
            if (json == null || json.isJsonNull()) {
                return null;
            }
            JsonObject object = json.getAsJsonObject();
            UUID uuid = deserializeField(object, "uuid", UUID.class, context);
            String username = deserializeField(object, "username", String.class, context);
            Map<String, Texture> assets = deserializeField(object, "assets", ASSETS_TYPE, context);
            Map<String, String> properties = deserializeField(object, "properties", PROPERTIES_TYPE, context);
            return new PlayerProfile(uuid, username, assets, properties);
        }

        @Override
        public JsonElement serialize(PlayerProfile profile, Type typeOfSrc, JsonSerializationContext context) {
            if (profile == null) {
                return JsonNull.INSTANCE;
            }
            JsonObject object = new JsonObject();
            addField(object, "uuid", profile.uuid, context);
            addField(object, "username", profile.username, context);
            addField(object, "assets", profile.assets, context);
            addField(object, "properties", profile.properties, context);
            return object;
        }

        private static <T> T deserializeField(JsonObject object, String name, Type type, JsonDeserializationContext context) {
            JsonElement value = object.get(name);
            return value == null || value.isJsonNull() ? null : context.deserialize(value, type);
        }

        private static void addField(JsonObject object, String name, Object value, JsonSerializationContext context) {
            if (value != null) {
                object.add(name, context.serialize(value));
            }
        }
    }

    @Deprecated
    public PlayerProfile(UUID uuid, String username, Texture skin, Texture cloak) {
        this(uuid, username, skin, cloak, new HashMap<>());
    }

    @Deprecated
    public PlayerProfile(UUID uuid, String username, Texture skin, Texture cloak, Map<String, String> properties) {
        this.uuid = Objects.requireNonNull(uuid, "uuid");
        this.username = username;
        this.assets = new HashMap<>();
        if (skin != null) {
            this.assets.put("SKIN", skin);
        }
        if (cloak != null) {
            this.assets.put("CAPE", cloak);
        }
        this.properties = properties;
    }

    public PlayerProfile(UUID uuid, String username, Map<String, Texture> assets, Map<String, String> properties) {
        this.uuid = uuid;
        this.username = username;
        this.assets = assets;
        this.properties = properties;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public PlayerProfile(User user) {
        this.uuid = user.getUUID();
        this.username = user.getUsername();
        this.assets = new HashMap<>((Map) user.getAssets());
        this.properties = user.getProperties();
    }

    public static PlayerProfile newOfflineProfile(String username) {
        return new PlayerProfile(offlineUUID(username), username, new HashMap<>(), new HashMap<>());
    }

    public static UUID offlineUUID(String username) {
        return UUID.nameUUIDFromBytes(IOHelper.encodeASCII("OfflinePlayer:" + username));
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public UUID getUUID() {
        return uuid;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Override
    public Map<String, pro.gravit.launcher.core.api.model.Texture> getAssets() {
        return (Map) assets;
    }

    @Override
    public Map<String, String> getProperties() {
        return properties;
    }
}

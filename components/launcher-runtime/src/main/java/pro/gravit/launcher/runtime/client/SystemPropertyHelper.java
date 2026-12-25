package pro.gravit.launcher.runtime.client;

public final class SystemPropertyHelper {
    private SystemPropertyHelper() {
    }

    public static boolean getBoolean(String property, boolean defaultValue) {
        return Boolean.parseBoolean(System.getProperty(property, Boolean.toString(defaultValue)));
    }
}

package pro.gravit.launcher.runtime.client;

import org.junit.jupiter.api.Test;
import pro.gravit.launcher.base.profiles.ClientProfile;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientLauncherProcessTest {
    @Test
    void mapsLauncherLanguagesToMinecraftLocales() {
        assertEquals("ru_ru", ClientLauncherProcess.toMinecraftLocale("ru", ClientProfile.Version.of("1.20.1")));
        assertEquals("en_us", ClientLauncherProcess.toMinecraftLocale("en", ClientProfile.Version.of("1.20.1")));
        assertEquals("uk_ua", ClientLauncherProcess.toMinecraftLocale("uk", ClientProfile.Version.of("1.20.1")));
        assertEquals("be_by", ClientLauncherProcess.toMinecraftLocale("be", ClientProfile.Version.of("1.20.1")));
        assertEquals("pl_pl", ClientLauncherProcess.toMinecraftLocale("pl", ClientProfile.Version.of("1.20.1")));
        assertEquals("en_US", ClientLauncherProcess.toMinecraftLocale("en", ClientProfile.Version.of("1.10.2")));
        assertEquals("ru_RU", ClientLauncherProcess.toMinecraftLocale("unknown", ClientProfile.Version.of("1.8.9")));
    }

    @Test
    void replacesOnlyLanguageOptionAndPreservesLineEndings() {
        assertEquals("music:0.5\r\nlang:en_us\r\nchatVisibility:0\r\n",
                ClientLauncherProcess.replaceLanguageOption("music:0.5\r\nlang:de_de\r\nchatVisibility:0\r\n", "en_us"));
    }

    @Test
    void appendsLanguageOptionWhenMissing() {
        assertEquals("music:0.5\nlang:pl_pl\n",
                ClientLauncherProcess.replaceLanguageOption("music:0.5\n", "pl_pl"));
        assertEquals("lang:ru_ru", ClientLauncherProcess.replaceLanguageOption("", "ru_ru"));
    }
}

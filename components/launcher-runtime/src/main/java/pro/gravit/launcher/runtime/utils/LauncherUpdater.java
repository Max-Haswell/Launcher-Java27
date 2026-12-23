package pro.gravit.launcher.runtime.utils;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import pro.gravit.launcher.core.LauncherInject;
import pro.gravit.launcher.base.request.update.LauncherRequest;
import pro.gravit.utils.helper.IOHelper;
import pro.gravit.utils.helper.SecurityHelper;

import javax.net.ssl.HttpsURLConnection;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyManagementException;
import java.security.KeyStoreException;
import java.security.NoSuchAlgorithmException;
import java.security.cert.CertificateException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static pro.gravit.launcher.base.Downloader.makeSSLSocketFactory;

public class LauncherUpdater {

    private static final Logger logger =
            LoggerFactory.getLogger(LauncherUpdater.class);

    @LauncherInject("launcher.certificatePinning")
    private static boolean isCertificatePinning;

    public static void nothing() {

    }

    public static Path getLauncherPath() {
        Path pathToCore = IOHelper.getCodeSource(IOHelper.class);
        Path pathToApi = IOHelper.getCodeSource(LauncherRequest.class);
        Path pathToSelf = IOHelper.getCodeSource(LauncherUpdater.class);
        if (pathToCore.equals(pathToApi) && pathToCore.equals(pathToSelf)) {
            return pathToCore;
        } else {
            throw new SecurityException("Found split-jar launcher");
        }
    }

    public static Path prepareUpdate(URL url) throws Exception {
        Path pathToLauncher = getLauncherPath();
        Path tempFile = Files.createTempFile("launcher-update-", ".jar");
        URLConnection connection = url.openConnection();
        if (isCertificatePinning) {
            HttpsURLConnection connection1 = (HttpsURLConnection) connection;
            try {
                connection1.setSSLSocketFactory(makeSSLSocketFactory());
            } catch (NoSuchAlgorithmException | CertificateException | KeyStoreException | KeyManagementException e) {
                throw new IOException(e);
            }
        }
        try (InputStream in = connection.getInputStream()) {
            IOHelper.transfer(in, tempFile);
        }
        if (Arrays.equals(SecurityHelper.digest(SecurityHelper.DigestAlgorithm.MD5, tempFile),
                SecurityHelper.digest(SecurityHelper.DigestAlgorithm.MD5, pathToLauncher)))
            throw new IOException("Invalid update (launcher needs update, but link has old launcher), check LaunchServer config...");
        return tempFile;
    }

    /**
     * Windows keeps the currently running executable locked until the JVM has fully exited.
     * Delegate replacement and restart to PowerShell instead of writing from a shutdown hook.
     */
    public static void updateWindowsExecutableAfterExit(Path updateFile) throws IOException {
        Path launcherPath = getLauncherPath();
        Path script = Files.createTempFile("launcher-update-", ".ps1");
        String scriptContent = """
                param([long]$LauncherPid, [string]$UpdateFile, [string]$LauncherFile, [string]$ScriptFile)
                $ErrorActionPreference = 'Stop'
                try { Wait-Process -Id $LauncherPid -ErrorAction SilentlyContinue } catch {}
                $stagedFile = "$LauncherFile.update"
                $lastError = $null
                for ($attempt = 0; $attempt -lt 120; $attempt++) {
                    try {
                        Copy-Item -LiteralPath $UpdateFile -Destination $stagedFile -Force
                        Move-Item -LiteralPath $stagedFile -Destination $LauncherFile -Force
                        Start-Process -FilePath $LauncherFile -WorkingDirectory (Split-Path -LiteralPath $LauncherFile -Parent)
                        Remove-Item -LiteralPath $UpdateFile -Force -ErrorAction SilentlyContinue
                        Remove-Item -LiteralPath $ScriptFile -Force -ErrorAction SilentlyContinue
                        exit 0
                    } catch {
                        $lastError = $_
                        Remove-Item -LiteralPath $stagedFile -Force -ErrorAction SilentlyContinue
                        Start-Sleep -Milliseconds 500
                    }
                }
                $lastError | Out-File -FilePath (Join-Path $env:TEMP 'Launcher-update-error.log') -Encoding utf8
                """;
        Files.writeString(script, scriptContent, StandardCharsets.UTF_8);
        try {
            new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
                    "-WindowStyle", "Hidden", "-File", script.toAbsolutePath().toString(),
                    "-LauncherPid", Long.toString(ProcessHandle.current().pid()),
                    "-UpdateFile", updateFile.toAbsolutePath().toString(),
                    "-LauncherFile", launcherPath.toAbsolutePath().toString(),
                    "-ScriptFile", script.toAbsolutePath().toString())
                    .redirectInput(ProcessBuilder.Redirect.DISCARD)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            logger.info("Scheduled Windows launcher update; helper will replace {} after this process exits", launcherPath);
        } catch (IOException e) {
            Files.deleteIfExists(script);
            throw new IOException("Could not start the Windows update helper", e);
        }
    }

    public static void restart() {
        List<String> args = new ArrayList<>(8);
        args.add(IOHelper.resolveJavaBin(null).toString());
        args.add("-jar");
        args.add(IOHelper.getCodeSource(LauncherUpdater.class).toString());
        ProcessBuilder builder = new ProcessBuilder(args.toArray(new String[0]));
        builder.inheritIO();
        try {
            builder.start();
        } catch (IOException e) {
            logger.error("", e);
        }
    }
}
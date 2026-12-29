package pro.gravit.launcher.runtime.utils;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import pro.gravit.launcher.core.LauncherInject;
import pro.gravit.launcher.base.request.update.LauncherRequest;
import pro.gravit.utils.helper.IOHelper;
import pro.gravit.utils.Version;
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
        return prepareUpdate(url, getLauncherPath(), Path.of(System.getProperty("java.io.tmpdir")));
    }

    static Path prepareUpdate(URL url, Path pathToLauncher, Path tempDirectory) throws Exception {
        Path tempFile = Files.createTempFile(tempDirectory, "launcher-update-", ".jar");
        try {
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
        } catch (Exception | Error e) {
            try {
                Files.deleteIfExists(tempFile);
            } catch (IOException cleanupError) {
                e.addSuppressed(cleanupError);
            }
            throw e;
        }
    }

    /**
     * Windows keeps the currently running executable locked until the JVM has fully exited.
     * Delegate replacement and restart to PowerShell instead of writing from a shutdown hook.
     */
    public static void updateWindowsExecutableAfterExit(Path updateFile) throws IOException {
        updateWindowsExecutableAfterExit(updateFile, getLauncherPath(), ProcessHandle.current().pid());
    }

    static void updateWindowsExecutableAfterExit(Path updateFile, Path launcherPath, long launcherPid) throws IOException {
        Path script = Files.createTempFile("launcher-update-", ".ps1");
        Path log = Path.of(System.getProperty("java.io.tmpdir"), "Launcher-update-" + launcherPid + ".log");
        Files.writeString(script, windowsUpdateScript(), StandardCharsets.UTF_8);
        try {
            new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
                    "-WindowStyle", "Hidden", "-File", script.toAbsolutePath().toString(),
                    "-LauncherPid", Long.toString(launcherPid),
                    "-UpdateFile", updateFile.toAbsolutePath().toString(),
                    "-LauncherFile", launcherPath.toAbsolutePath().toString(),
                    "-ScriptFile", script.toAbsolutePath().toString(),
                    "-LogFile", log.toAbsolutePath().toString())
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            logger.info("Launcher updater {} (build #{}) started for {}; diagnostic log: {}",
                    Version.getVersion().getVersionString(), Version.BUILD, launcherPath, log);
        } catch (IOException e) {
            Files.deleteIfExists(script);
            throw new IOException("Could not start the Windows update helper", e);
        }
    }

    static String windowsUpdateScript() {
        return """
                param([long]$LauncherPid, [string]$UpdateFile, [string]$LauncherFile, [string]$ScriptFile, [string]$LogFile)
                $ErrorActionPreference = 'Stop'
                function Write-UpdateLog([string]$Message) {
                    Add-Content -LiteralPath $LogFile -Value ((Get-Date -Format o) + ' ' + $Message) -Encoding UTF8
                }
                Write-UpdateLog "Helper PID $PID started; waiting for launcher PID $LauncherPid"
                if ($LauncherPid -gt 0) {
                    try { Wait-Process -Id $LauncherPid -ErrorAction SilentlyContinue } catch {}
                }
                Write-UpdateLog 'Launcher process has exited'
                $stagedFile = $LauncherFile + '.update'
                $lastError = $null
                for ($attempt = 0; $attempt -lt 120; $attempt++) {
                    try {
                        Write-UpdateLog "Replacement attempt $attempt"
                        Copy-Item -LiteralPath $UpdateFile -Destination $stagedFile -Force
                        Move-Item -LiteralPath $stagedFile -Destination $LauncherFile -Force
                        Write-UpdateLog 'Executable replaced; starting updated launcher'
                        $startInfo = [System.Diagnostics.ProcessStartInfo]::new($LauncherFile)
                        $startInfo.WorkingDirectory = [System.IO.Path]::GetDirectoryName($LauncherFile)
                        $startInfo.UseShellExecute = $true
                        $updatedProcess = [System.Diagnostics.Process]::Start($startInfo)
                        Remove-Item -LiteralPath $UpdateFile -Force -ErrorAction SilentlyContinue
                        Remove-Item -LiteralPath $ScriptFile -Force -ErrorAction SilentlyContinue
                        Write-UpdateLog "Updated launcher started successfully; PID $($updatedProcess.Id)"
                        exit 0
                    } catch {
                        $lastError = $_
                        Write-UpdateLog "Attempt failed at $($_.InvocationInfo.Line): $($_.Exception.Message)"
                        Remove-Item -LiteralPath $stagedFile -Force -ErrorAction SilentlyContinue
                        Start-Sleep -Milliseconds 500
                    }
                }
                Write-UpdateLog "Update failed after retries: $lastError"
                """;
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
from pathlib import Path


SOURCE = Path("modules/MirrorHelper_module/src/main/java/pro/gravit/launchermodules/mirrorhelper/InstallClient.java")
source = SOURCE.read_text(encoding="utf-8")


def replace_once(old: str, new: str, label: str) -> None:
    global source
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"Cannot apply MirrorHelper preflight patch ({label}): expected one match, found {count}")
    source = source.replace(old, new, 1)


if "validateRequirementsBeforeInstall()" not in source:
    replace_once(
        "    public void run() throws Exception {\n        runPrepare();\n",
        "    public void run() throws Exception {\n        runPrepare();\n        validateRequirementsBeforeInstall();\n",
        "installation preflight call",
    )
    replace_once(
        "        clientProfile = modifier.build();\n"
        "        CreateProfileCommand.pushClientAndDownloadAssets(launchServer, clientProfile, clientPath, !config.disableDownloadAssets);\n",
        "        clientProfile = modifier.build();\n"
        "        validateGeneratedClientProfile(clientProfile, clientPath);\n"
        "        CreateProfileCommand.pushClientAndDownloadAssets(launchServer, clientProfile, clientPath, !config.disableDownloadAssets);\n",
        "profile validation call",
    )

    methods = r'''    private void validateRequirementsBeforeInstall() throws IOException {
        List<String> problems = new ArrayList<>();
        if (!Files.isDirectory(workdir)) problems.add("MirrorHelper workspace directory is missing: " + workdir.toAbsolutePath());
        if (mirrorWorkspace.lwjgl3version() == null || mirrorWorkspace.lwjgl3version().isBlank()) {
            problems.add("workspace has no lwjgl3version configured");
        }
        if (mirrorWorkspace.lwjglVersionOverride() == null || mirrorWorkspace.multiMods() == null
                || mirrorWorkspace.build() == null || mirrorWorkspace.libraries() == null) {
            problems.add("workspace is missing required sections (lwjglVersionOverride, multiMods, build, or libraries)");
        }
        Path launcherAuthlib = getPathToLauncherAuthlib();
        if (!Files.isRegularFile(launcherAuthlib)) {
            problems.add("required launcher authlib is missing: " + launcherAuthlib.toAbsolutePath());
        }

        switch (versionType) {
            case FABRIC -> requireRegularFile(workdir.resolve("installers/fabric-installer.jar"), "Fabric installer", problems);
            case QUILT -> requireRegularFile(workdir.resolve("installers/quilt-installer.jar"), "Quilt installer", problems);
            case FORGE, NEOFORGE -> {
                String loader = versionType == VersionType.FORGE ? "forge" : "neoforge";
                Path cachedClient = workdir.resolve("clients").resolve(loader).resolve(version.toString());
                boolean usableCache = Files.isDirectory(cachedClient.resolve("libraries"))
                        && containsLoaderProfile(cachedClient.resolve("versions"), loader);
                Path noGuiInstaller = workdir.resolve("installers").resolve(loader + "-" + version + "-installer-nogui.jar");
                Path guiInstaller = workdir.resolve("installers").resolve(loader + "-" + version + "-installer.jar");
                if (!usableCache && !Files.isRegularFile(noGuiInstaller) && !Files.isRegularFile(guiInstaller)) {
                    problems.add("Forge installer/cache missing: expected " + noGuiInstaller.toAbsolutePath()
                            + " or " + guiInstaller.toAbsolutePath() + " or a prepared client at " + cachedClient.toAbsolutePath());
                }
            }
            case VANILLA -> { }
        }

        if (!problems.isEmpty()) {
            String message = "Client installation preflight failed before downloading client files:\n - " + String.join("\n - ", problems);
            logger.error(message);
            throw new IOException(message);
        }
        logger.info("Client installation preflight passed: workspace, {} authlib and {} prerequisites are ready",
                launcherAuthlib.getFileName(), versionType);
    }

    private static void requireRegularFile(Path path, String label, List<String> problems) {
        if (!Files.isRegularFile(path)) problems.add(label + " is missing: " + path.toAbsolutePath());
    }

    private static boolean containsLoaderProfile(Path versionsDir, String loader) throws IOException {
        if (!Files.isDirectory(versionsDir)) return false;
        try (Stream<Path> files = Files.list(versionsDir)) {
            return files.anyMatch(path -> {
                String filename = path.getFileName().toString().toLowerCase(Locale.ROOT);
                return Files.isRegularFile(path) && filename.endsWith(".json")
                        && (filename.contains(loader) || filename.contains("cleanroom"));
            });
        }
    }

    private void validateGeneratedClientProfile(ClientProfile profile, Path clientPath) throws IOException {
        List<String> problems = new ArrayList<>();
        List<String> classPath = null;
        if (profile == null) {
            problems.add("profile builder returned null");
        } else {
            if (profile.getTitle() == null || profile.getTitle().isBlank()) problems.add("profile title is empty");
            if (profile.getMainClass() == null || profile.getMainClass().isBlank()) problems.add("profile main class is empty");
            try {
                classPath = profile.getClassPath();
                if (classPath.isEmpty()) problems.add("profile classpath is empty");
            } catch (RuntimeException e) {
                problems.add("profile classpath is invalid: " + e.getMessage());
            }
        }
        if (!Files.isRegularFile(clientPath.resolve("minecraft.jar"))) problems.add("minecraft.jar was not produced");
        if (!Files.isDirectory(clientPath.resolve("libraries"))) problems.add("libraries directory was not produced");
        if (!problems.isEmpty()) {
            String message = "Generated client profile validation failed in " + clientPath.toAbsolutePath()
                    + ":\n - " + String.join("\n - ", problems);
            logger.error(message);
            throw new IOException(message);
        }
        logger.info("Generated client profile validated: title={}, version={}, mainClass={}, classpathEntries={}",
                profile.getTitle(), profile.getVersion(), profile.getMainClass(), classPath.size());
    }

'''
    replace_once(
        "    @NonNull ProfileModifier getProfileModifier(Path originalMinecraftProfile, ClientProfile clientProfile, Path clientPath) {\n",
        methods + "    @NonNull ProfileModifier getProfileModifier(Path originalMinecraftProfile, ClientProfile clientProfile, Path clientPath) {\n",
        "preflight methods",
    )
    SOURCE.write_text(source, encoding="utf-8")
else:
    print("MirrorHelper preflight checks already applied")

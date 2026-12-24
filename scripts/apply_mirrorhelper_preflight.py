from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent
INSTALL_CLIENT = ROOT / "modules/MirrorHelper_module/src/main/java/pro/gravit/launchermodules/mirrorhelper/InstallClient.java"
WORKSPACE_TOOLS = ROOT / "modules/MirrorHelper_module/src/main/java/pro/gravit/launchermodules/mirrorhelper/WorkspaceTools.java"


def replace_once(source: str, old: str, new: str, label: str) -> str:
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"Cannot apply MirrorHelper change ({label}): expected one match, found {count}")
    return source.replace(old, new, 1)


def patch_install_client() -> None:
    source = INSTALL_CLIENT.read_text(encoding="utf-8")
    if "private void validateRequirementsBeforeInstall()" in source:
        return

    source = replace_once(
        source,
        "    public void run() throws Exception {\n        runPrepare();\n",
        "    public void run() throws Exception {\n        runPrepare();\n        validateRequirementsBeforeInstall();\n",
        "preflight call",
    )
    source = replace_once(
        source,
        "        clientProfile = modifier.build();\n"
        "        CreateProfileCommand.pushClientAndDownloadAssets(launchServer, clientProfile, clientPath, !config.disableDownloadAssets);\n",
        "        clientProfile = modifier.build();\n"
        "        validateGeneratedClientProfile(clientProfile, clientPath);\n"
        "        CreateProfileCommand.pushClientAndDownloadAssets(launchServer, clientProfile, clientPath, !config.disableDownloadAssets);\n",
        "final profile validation call",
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
        requireValidJar(launcherAuthlib, "required launcher authlib", problems);

        switch (versionType) {
            case FABRIC -> requireValidJar(workdir.resolve("installers/fabric-installer.jar"), "Fabric installer", problems);
            case QUILT -> requireValidJar(workdir.resolve("installers/quilt-installer.jar"), "Quilt installer", problems);
            case FORGE, NEOFORGE -> {
                String loader = versionType == VersionType.FORGE ? "forge" : "neoforge";
                Path cachedClient = workdir.resolve("clients").resolve(loader).resolve(version.toString());
                boolean usableCache = Files.isDirectory(cachedClient.resolve("libraries"))
                        && containsLoaderProfile(cachedClient.resolve("versions"), loader)
                        && containsJar(cachedClient.resolve("libraries"));
                Path noGuiInstaller = workdir.resolve("installers").resolve(loader + "-" + version + "-installer-nogui.jar");
                Path guiInstaller = workdir.resolve("installers").resolve(loader + "-" + version + "-installer.jar");
                if (!usableCache) {
                    Path selectedInstaller = Files.exists(noGuiInstaller) ? noGuiInstaller : guiInstaller;
                    if (Files.isRegularFile(selectedInstaller)) {
                        requireValidJar(selectedInstaller, loader + " installer", problems);
                    } else {
                        problems.add("Forge installer/cache missing: expected " + noGuiInstaller.toAbsolutePath()
                                + " or " + guiInstaller.toAbsolutePath() + " or a prepared client at " + cachedClient.toAbsolutePath());
                    }
                }
            }
            case VANILLA -> { }
        }

        if (!problems.isEmpty()) {
            String message = "Client installation preflight failed before downloading client files:\n - " + String.join("\n - ", problems);
            logger.error(message);
            throw new IOException(message);
        }
        logger.info("Client installation preflight passed: workspace, authlib and {} prerequisites are ready", versionType);
    }

    private static void requireValidJar(Path path, String label, List<String> problems) {
        if (!Files.isRegularFile(path)) {
            problems.add(label + " is missing: " + path.toAbsolutePath());
            return;
        }
        try (java.util.jar.JarFile jar = new java.util.jar.JarFile(path.toFile())) {
            if (jar.size() == 0) problems.add(label + " is empty: " + path.toAbsolutePath());
        } catch (IOException e) {
            problems.add(label + " is not a readable JAR: " + path.toAbsolutePath() + " (" + e.getMessage() + ")");
        }
    }

    private static boolean containsJar(Path directory) throws IOException {
        if (!Files.isDirectory(directory)) return false;
        try (Stream<Path> files = Files.walk(directory)) {
            return files.anyMatch(path -> Files.isRegularFile(path)
                    && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")
                    && path.toFile().length() > 0);
        }
    }

    private static boolean containsLoaderProfile(Path versionsDir, String loader) throws IOException {
        if (!Files.isDirectory(versionsDir)) return false;
        try (Stream<Path> files = Files.list(versionsDir)) {
            return files.anyMatch(path -> {
                String filename = path.getFileName().toString().toLowerCase(Locale.ROOT);
                return Files.isRegularFile(path) && filename.endsWith(".json") && path.toFile().length() > 0
                        && (filename.contains(loader) || filename.contains("cleanroom"));
            });
        }
    }

    private void validateGeneratedClientProfile(ClientProfile profile, Path clientPath) throws IOException {
        List<String> problems = new ArrayList<>();
        List<String> classPath = null;
        Path normalizedClientPath = clientPath.toAbsolutePath().normalize();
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

        if (classPath != null) {
            for (String entry : classPath) {
                Path resolved = normalizedClientPath.resolve(entry).normalize();
                if (!resolved.startsWith(normalizedClientPath)) {
                    problems.add("profile classpath entry escapes the client directory: " + entry);
                } else if (Files.isDirectory(resolved)) {
                    if (!containsJar(resolved)) {
                        problems.add("profile classpath directory contains no non-empty JARs: " + resolved);
                    }
                } else if (!Files.isRegularFile(resolved) || Files.size(resolved) == 0) {
                    problems.add("profile classpath file is missing or empty: " + resolved);
                }
            }
        }
        if (!problems.isEmpty()) {
            String message = "Generated client profile validation failed in " + normalizedClientPath
                    + ":\n - " + String.join("\n - ", problems);
            logger.error(message);
            throw new IOException(message);
        }
        logger.info("Generated client profile validated: title={}, version={}, mainClass={}, classpathEntries={}",
                profile.getTitle(), profile.getVersion(), profile.getMainClass(), classPath.size());
    }

'''
    source = replace_once(
        source,
        "    @NonNull ProfileModifier getProfileModifier(Path originalMinecraftProfile, ClientProfile clientProfile, Path clientPath) {\n",
        methods + "    @NonNull ProfileModifier getProfileModifier(Path originalMinecraftProfile, ClientProfile clientProfile, Path clientPath) {\n",
        "preflight and profile validation methods",
    )

    source = replace_once(
        source,
        "    void runWorkspaceLibraryBuild(Path clientPath) {\n"
        "        for(var entry : mirrorWorkspace.build().entrySet()) {\n"
        "            var k = entry.getKey();\n"
        "            var v = entry.getValue();\n"
        "            if(!v.check(versionType, version)) {\n"
        "                continue;\n"
        "            }\n"
        "            Path target = workdir.resolve(v.path());\n"
        "            if(entry.getValue().dynamic() || Files.notExists(target)) {\n"
        "                logger.info(\"Build {}\", k);\n"
        "                try {\n"
        "                    tools.build(k, v, clientPath);\n"
        "                } catch (Throwable e) {\n"
        "                    logger.error(\"Build error\", e);\n"
        "                }\n"
        "            }\n"
        "        }\n"
        "    }\n",
        "    void runWorkspaceLibraryBuild(Path clientPath) throws IOException {\n"
        "        for(var entry : mirrorWorkspace.build().entrySet()) {\n"
        "            var k = entry.getKey();\n"
        "            var v = entry.getValue();\n"
        "            if(!v.check(versionType, version)) {\n"
        "                continue;\n"
        "            }\n"
        "            Path target = (v.dynamic() ? clientPath : workdir).resolve(v.path()).normalize();\n"
        "            if(v.dynamic() || !Files.isRegularFile(target) || Files.size(target) == 0) {\n"
        "                logger.info(\"Build {}\", k);\n"
        "                tools.build(k, v, clientPath);\n"
        "            }\n"
        "            if (!Files.isRegularFile(target) || Files.size(target) == 0) {\n"
        "                throw new IOException(\"Workspace build '\" + k + \"' did not produce a non-empty file: \" + target.toAbsolutePath());\n"
        "            }\n"
        "        }\n"
        "    }\n",
        "workspace build error and output validation",
    )
    INSTALL_CLIENT.write_text(source, encoding="utf-8")


def patch_workspace_tools() -> None:
    source = WORKSPACE_TOOLS.read_text(encoding="utf-8")
    old = '''        } catch (Throwable e){
            logger.error("Build {} failed: {}", scriptName, e);
        }
'''
    new = '''        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Workspace build " + scriptName + " was interrupted", e);
        } catch (Exception e) {
            logger.error("Build {} failed", scriptName, e);
            throw new IOException("Workspace build " + scriptName + " failed", e);
        }
'''
    if new not in source:
        source = replace_once(source, old, new, "propagate workspace build failures")
        WORKSPACE_TOOLS.write_text(source, encoding="utf-8")


patch_install_client()
patch_workspace_tools()

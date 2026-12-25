package pro.gravit.launcher.server;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import pro.gravit.utils.helper.IOHelper;

import java.io.IOException;
import java.lang.instrument.Instrumentation;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.file.FileVisitResult;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.jar.JarFile;

public class ServerAgent {

    private static final Logger logger =
            LoggerFactory.getLogger(ServerAgent.class);

    private static final String AUTOLOAD_LIBRARIES_PROPERTY = "serverwrapper.agentlibrariesload";
    private static final String LEGACY_AUTOLOAD_LIBRARIES_PROPERTY = "serverwrapper,agentlibrariesload";
    public static final boolean isAutoloadLibraries = isAutoloadLibrariesEnabled(
            System.getProperty(AUTOLOAD_LIBRARIES_PROPERTY),
            System.getProperty(LEGACY_AUTOLOAD_LIBRARIES_PROPERTY));

    static boolean isAutoloadLibrariesEnabled(String propertyValue, String legacyPropertyValue) {
        String value = propertyValue != null ? propertyValue : legacyPropertyValue;
        return Boolean.parseBoolean(value);
    }
    public static Instrumentation inst = null;
    private static boolean isAgentStarted = false;

    public static void addJVMClassPath(String path) throws IOException {
        logger.debug("Load {}", path);
        inst.appendToSystemClassLoaderSearch(new JarFile(path));
    }

    public static void addJVMClassPath(JarFile file) {
        logger.debug("Load {}", file.getName());
        inst.appendToSystemClassLoaderSearch(file);
    }

    public static boolean isAgentStarted() {
        return isAgentStarted;
    }

    public static long getObjSize(Object obj) {
        return inst.getObjectSize(obj);
    }

    public static void premain(String agentArgument, Instrumentation instrumentation) {
        logger.debug("Server Agent");
        inst = instrumentation;
        isAgentStarted = true;
        if (isAutoloadLibraries) {
            Path libraries = Paths.get("libraries");
            if (IOHelper.exists(libraries)) loadLibraries(libraries);
        }
        String proxyClassName = System.getProperty("serverwrapper.agentproxy", null);
        if (proxyClassName != null) {
            Class<?> proxyClass;
            try {
                proxyClass = Class.forName(proxyClassName);
                MethodHandle mainMethod = MethodHandles.publicLookup().findStatic(proxyClass, "premain", MethodType.methodType(void.class, String.class, Instrumentation.class));
                mainMethod.invoke(agentArgument, instrumentation);
            } catch (Throwable e) {
                logger.error("", e);
            }
        }
    }

    public static void loadLibraries(Path dir) {
        try {
            IOHelper.walk(dir, new StarterVisitor(), true);
        } catch (IOException e) {
            logger.error("", e);
        }
    }

    private static final class StarterVisitor extends SimpleFileVisitor<Path> {
        @Override
        public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
            if (file.toFile().getName().endsWith(".jar")) addJVMClassPath(new JarFile(file.toFile()));
            return super.visitFile(file, attrs);
        }
    }
}
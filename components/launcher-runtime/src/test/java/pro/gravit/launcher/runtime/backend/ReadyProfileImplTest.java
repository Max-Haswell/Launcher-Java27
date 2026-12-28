package pro.gravit.launcher.runtime.backend;

import org.junit.jupiter.api.Test;
import pro.gravit.launcher.core.backend.LauncherBackendAPI;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReadyProfileImplTest {
    @Test
    void reportsExitCodeWhenProcessHasAlreadyExitedBeforeOutputEofIsHandled() throws InterruptedException {
        int expectedExitCode = 17;
        AlreadyExitedProcess process = new AlreadyExitedProcess(expectedExitCode);
        AtomicInteger reportedExitCode = new AtomicInteger(Integer.MIN_VALUE);

        ReadyProfileImpl.waitForAndNotify(process, new LauncherBackendAPI.RunCallback() {
            @Override
            public void onFinished(int code) {
                reportedExitCode.set(code);
            }
        });

        assertTrue(process.waitForCalled);
        assertEquals(expectedExitCode, reportedExitCode.get());
    }

    private static final class AlreadyExitedProcess extends Process {
        private final int exitCode;
        private boolean waitForCalled;

        private AlreadyExitedProcess(int exitCode) {
            this.exitCode = exitCode;
        }

        @Override
        public OutputStream getOutputStream() {
            return OutputStream.nullOutputStream();
        }

        @Override
        public InputStream getInputStream() {
            return InputStream.nullInputStream();
        }

        @Override
        public InputStream getErrorStream() {
            return InputStream.nullInputStream();
        }

        @Override
        public int waitFor() {
            waitForCalled = true;
            return exitCode;
        }

        @Override
        public int exitValue() {
            return exitCode;
        }

        @Override
        public void destroy() {
        }

        @Override
        public boolean isAlive() {
            return false;
        }
    }
}

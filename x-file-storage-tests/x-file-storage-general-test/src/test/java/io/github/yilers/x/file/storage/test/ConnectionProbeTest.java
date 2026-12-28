package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.yilers.x.file.storage.core.*;
import io.github.yilers.x.file.storage.core.connection.ConnectionTestResult;
import io.github.yilers.x.file.storage.core.connection.ConnectionTestResult.Status;
import io.github.yilers.x.file.storage.core.platform.*;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConnectionProbeTest {
    @Test
    void probesDirectoryWithoutCreatingMissingTarget(@TempDir Path root) {
        LocalPlusFileStorage storage = new LocalPlusFileStorage();
        storage.setPlatform("local");
        storage.setStoragePath(root.toString());
        FileStorageService service = FileStorageServiceBuilder.create(
                        new FileStorageProperties().setDefaultPlatform("local"))
                .addFileStorage(storage)
                .build();
        assertTrue(service.testConnection().isSuccess());
        storage.setStoragePath(root.resolve("missing").toString());
        assertEquals(Status.NOT_FOUND, service.testConnection("local").getStatus());
        assertFalse(root.resolve("missing").toFile().exists());
    }

    @Test
    void hidesSdkDetailsAndClassifiesFailures() throws Exception {
        FileStorage storage = mock(FileStorage.class, CALLS_REAL_METHODS);
        FileStorageService service = new FileStorageService();
        assertEquals(Status.UNSUPPORTED, service.testConnection(storage).getStatus());
        when(storage.testConnection()).thenThrow(new java.net.SocketTimeoutException("secret"));
        ConnectionTestResult result = service.testConnection(storage);
        assertEquals(Status.TIMEOUT, result.getStatus());
        assertFalse(result.toString().contains("secret"));
        assertEquals(Status.ACCESS_DENIED, ConnectionTestResult.fromHttpStatus(403));
    }
}

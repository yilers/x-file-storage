package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.yilers.x.file.storage.core.*;
import io.github.yilers.x.file.storage.core.exception.ExceptionFactory;
import io.github.yilers.x.file.storage.core.exception.FileStorageRuntimeException;
import io.github.yilers.x.file.storage.core.platform.FileStorage;
import io.github.yilers.x.file.storage.core.presigned.*;
import java.util.Date;
import org.junit.jupiter.api.Test;

class PresignedUrlContractTest {
    private final FileStorage storage = mock(FileStorage.class);
    private final FileStorageService service;

    PresignedUrlContractTest() {
        when(storage.getPlatform()).thenReturn("test");
        service = FileStorageServiceBuilder.create(new FileStorageProperties().setDefaultPlatform("test"))
                .useDefault()
                .addFileStorage(storage)
                .build();
    }

    private GeneratePresignedUrlPretreatment request() {
        return service.generatePresignedUrl()
                .setFilename("a.txt")
                .setMethod("GET")
                .setExpiration(new Date(System.currentTimeMillis() + 60000));
    }

    @Test
    void distinguishesEmptyResultsFromLegacyDownloads() {
        assertThrows(FileStorageRuntimeException.class, () -> request().generatePresignedUrl());
        when(storage.isSupportPresignedUrl()).thenReturn(true);
        when(storage.generatePresignedUrl(any())).thenReturn(new GeneratePresignedUrlResult());
        assertThrows(FileStorageRuntimeException.class, () -> request().generatePresignedUrl());
        FileInfo info = new FileInfo("", "", "file").setPlatform("test").setThFilename("small");
        assertNull(service.generatePresignedUrl(info, request().getExpiration()));
        assertNull(service.generateThPresignedUrl(info, request().getExpiration()));
        assertNull(service.generatePresignedUrl(null, null));
    }

    @Test
    void rejectsInvalidInputBeforeSigning() {
        assertThrows(
                FileStorageRuntimeException.class,
                () -> request().setExpiration(new Date(0)).generatePresignedUrl());
        assertThrows(
                FileStorageRuntimeException.class,
                () -> request().setMethod(" ").generatePresignedUrl());
        assertThrows(
                FileStorageRuntimeException.class,
                () -> request().setFilename("").generatePresignedUrl());
        verify(storage, never()).generatePresignedUrl(any());
    }

    @Test
    void hidesSecretsAndKeepsSdkCause() {
        Exception cause = new IllegalArgumentException();
        FileStorageRuntimeException error = ExceptionFactory.generatePresignedUrl(
                request().putHeaders("Authorization", "secret").putQueryParams("token", "secret"), cause);
        assertSame(cause, error.getCause());
        assertFalse(error.getMessage().contains("secret"));
        assertFalse(new GeneratePresignedUrlResult()
                .setUrl("https://test/?token=secret")
                .toString()
                .contains("secret"));
    }
}

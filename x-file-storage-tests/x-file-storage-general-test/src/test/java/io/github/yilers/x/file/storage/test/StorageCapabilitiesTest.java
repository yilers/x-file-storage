package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.yilers.x.file.storage.core.*;
import io.github.yilers.x.file.storage.core.exception.FileStorageRuntimeException;
import io.github.yilers.x.file.storage.core.platform.FileStorage;
import org.junit.jupiter.api.Test;

class StorageCapabilitiesTest {
    @Test
    void aggregatesLiveCapabilitiesIncludingLegacyPresigning() {
        FileStorage storage = mock(FileStorage.class, CALLS_REAL_METHODS);
        when(storage.getPlatform()).thenReturn("test");
        when(storage.isSupportPresignedUrl()).thenReturn(true);
        FileStorageService service = FileStorageServiceBuilder.create(
                        new FileStorageProperties().setDefaultPlatform("test"))
                .addFileStorage(storage)
                .build();
        FileStorageSupportInfo info = service.getFileStorageSupportInfo();
        assertEquals("test", info.getPlatform());
        assertTrue(info.isPresignedUrl());
        assertFalse(info.getPresignedUrlSupportInfo().getIsSupportUpload());
        assertFalse(info.getMultipartUpload().getIsSupport());
        when(storage.isSupportRangeDownload()).thenReturn(true);
        assertTrue(service.getFileStorageSupportInfo("test").isRangeDownload());
        assertTrue(service.getFileStorageSupportInfo(storage).isRangeDownload());
        assertThrows(FileStorageRuntimeException.class, () -> service.getFileStorageSupportInfo("missing"));
    }
}

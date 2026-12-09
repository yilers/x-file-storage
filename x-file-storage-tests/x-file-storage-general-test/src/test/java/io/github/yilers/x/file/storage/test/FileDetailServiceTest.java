package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;

import io.github.yilers.x.file.storage.core.FileStorageProperties;
import io.github.yilers.x.file.storage.core.FileStorageService;
import io.github.yilers.x.file.storage.core.FileStorageServiceBuilder;
import io.github.yilers.x.file.storage.test.service.FileDetailService;
import org.junit.jupiter.api.Test;

class FileDetailServiceTest {
    @Test
    void treatsMissingDatabaseRecordAsMissingThroughThePublicService() {
        FileDetailService recorder = spy(new FileDetailService());
        doReturn(null).when(recorder).getOne(any());
        FileStorageService storage = FileStorageServiceBuilder.create(new FileStorageProperties())
                .setFileRecorder(recorder)
                .build();
        String url = "https://example.test/missing.txt";

        assertNull(storage.getFileInfoByUrl(url));
        assertFalse(storage.exists(url));
        assertTrue(storage.delete(url));
    }

    @Test
    void rejectsNullFileInfoWhenConvertingForPersistence() {
        FileDetailService recorder = new FileDetailService();
        assertThrows(IllegalArgumentException.class, () -> recorder.toFileDetail(null));
    }
}

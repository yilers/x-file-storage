package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.yilers.x.file.storage.core.FileInfo;
import io.github.yilers.x.file.storage.core.FileStorageProperties;
import io.github.yilers.x.file.storage.core.FileStorageService;
import io.github.yilers.x.file.storage.core.FileStorageServiceBuilder;
import io.github.yilers.x.file.storage.core.ProgressListener;
import io.github.yilers.x.file.storage.core.exception.FileStorageRuntimeException;
import io.github.yilers.x.file.storage.core.platform.MinioFileStorage;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MinioFileStorageUploadTest {
    private static final byte[] CONTENT = {1, 2, 3};
    private static final String FILENAME = "file.bin";
    private static final String CONTENT_TYPE = "application/octet-stream";
    private final MinioClient client = mock(MinioClient.class);
    private final ProgressListener listener = mock(ProgressListener.class);
    private FileStorageService service;

    @BeforeEach
    void setUp() {
        MinioFileStorage storage = new MinioFileStorage() {
            @Override
            public MinioClient getClient() {
                return client;
            }
        };
        storage.setPlatform("minio");
        storage.setBucketName("files");
        storage.setDomain("https://files.example.test/");
        storage.setBasePath("");
        storage.setMultipartThreshold(16 * 1024 * 1024);
        storage.setMultipartPartSize(5 * 1024 * 1024);
        service = FileStorageServiceBuilder.create(new FileStorageProperties().setDefaultPlatform("minio"))
                .useDefault()
                .addFileStorage(storage)
                .build();
    }

    @Test
    void finishesAfterUploadingAnObjectOfKnownSizeWithoutReadingEof() throws Exception {
        when(client.putObject(any())).thenAnswer(invocation -> {
            PutObjectArgs args = invocation.getArgument(0);
            assertEquals(CONTENT.length, args.objectSize());
            assertEquals(CONTENT.length, args.stream().read(new byte[CONTENT.length]));
            verify(listener).start();
            verify(listener).progress(CONTENT.length, (long) CONTENT.length);
            verify(listener, never()).finish();
            return null;
        });

        service.of(CONTENT, FILENAME, CONTENT_TYPE)
                .setProgressListener(listener)
                .upload();

        verify(listener).finish();
    }

    @Test
    void finishesAfterTheSdkReturnsForAnObjectOfUnknownSize() throws Exception {
        when(client.putObject(any())).thenAnswer(invocation -> {
            readThroughEof(invocation.getArgument(0));
            verify(listener, never()).finish();
            return null;
        });

        FileInfo uploaded = uploadWithoutSize();

        assertEquals((long) CONTENT.length, uploaded.getSize());
        verify(listener).finish();
    }

    @Test
    void doesNotFinishWhenTheSdkFailsAfterReadingEof() throws Exception {
        when(client.putObject(any())).thenAnswer(invocation -> {
            readThroughEof(invocation.getArgument(0));
            throw new IOException("MinIO upload failed");
        });

        FileStorageRuntimeException error = assertThrows(FileStorageRuntimeException.class, this::uploadWithoutSize);

        assertEquals("MinIO upload failed", error.getCause().getMessage());
        verify(listener, never()).finish();
    }

    private FileInfo uploadWithoutSize() {
        return service.of(new ByteArrayInputStream(CONTENT), FILENAME, CONTENT_TYPE, null)
                .setProgressListener(listener)
                .upload();
    }

    private void readThroughEof(PutObjectArgs args) throws IOException {
        assertEquals(-1L, args.objectSize());
        byte[] buffer = new byte[CONTENT.length];
        assertEquals(CONTENT.length, args.stream().read(buffer));
        assertEquals(-1, args.stream().read(buffer));
    }
}

package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.hutool.extra.ftp.Ftp;
import io.github.yilers.x.file.storage.core.FileInfo;
import io.github.yilers.x.file.storage.core.FileStorageProperties;
import io.github.yilers.x.file.storage.core.FileStorageProperties.FtpConfig;
import io.github.yilers.x.file.storage.core.FileStorageService;
import io.github.yilers.x.file.storage.core.FileStorageServiceBuilder;
import io.github.yilers.x.file.storage.core.exception.FileStorageRuntimeException;
import io.github.yilers.x.file.storage.core.platform.FileStorageClientFactory;
import io.github.yilers.x.file.storage.core.platform.FtpFileStorage;
import io.github.yilers.x.file.storage.core.platform.FtpFileStorageClientFactory;
import io.github.yilers.x.file.storage.core.platform.FtpFileStorageClientFactory.FtpPooledObjectFactory;
import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.pool2.PooledObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class FtpFileStorageUploadTest {
    private final Ftp client = mock(Ftp.class);
    private final FTPClient ftp = mock(FTPClient.class);
    private FileStorageService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws Exception {
        FileStorageClientFactory<Ftp> factory = mock(FileStorageClientFactory.class);
        when(factory.getClient()).thenReturn(client);
        when(client.getClient()).thenReturn(ftp);
        when(ftp.setFileType(FTPClient.BINARY_FILE_TYPE)).thenReturn(true);
        FtpConfig config = new FtpConfig().setStoragePath("/equipment/");
        config.setPlatform("ftp");
        service = FileStorageServiceBuilder.create(new FileStorageProperties().setDefaultPlatform("ftp"))
                .useDefault()
                .addFileStorage(new FtpFileStorage(config, factory))
                .build();
    }

    @Test
    void uploadsWhenAnotherConnectionCreatesTheDirectoryFirst() throws Exception {
        when(ftp.changeWorkingDirectory("/equipment/a/b/")).thenReturn(false);
        when(ftp.changeWorkingDirectory("/")).thenReturn(true);
        when(ftp.changeWorkingDirectory("equipment")).thenReturn(true);
        when(ftp.changeWorkingDirectory("a")).thenReturn(false, true);
        when(ftp.makeDirectory("a")).thenReturn(false);
        when(ftp.changeWorkingDirectory("b")).thenReturn(true);
        when(ftp.storeFile(eq("file.bin"), any())).thenReturn(true);

        assertNotNull(upload("a/b/"));

        InOrder order = inOrder(ftp);
        order.verify(ftp).changeWorkingDirectory("a");
        order.verify(ftp).makeDirectory("a");
        order.verify(ftp).changeWorkingDirectory("a");
        order.verify(ftp).changeWorkingDirectory("b");
        order.verify(ftp).storeFile(eq("file.bin"), any());
    }

    @Test
    void stopsAtTheFirstUnreachableParentDirectory() throws Exception {
        when(ftp.changeWorkingDirectory("/")).thenReturn(true);
        when(ftp.changeWorkingDirectory("equipment")).thenReturn(true);
        when(ftp.getReplyString()).thenReturn("550 Permission denied");

        FileStorageRuntimeException error =
                assertThrows(FileStorageRuntimeException.class, () -> upload("forbidden/child/"));

        assertTrue(error.getCause().getMessage().contains("550 Permission denied"));
        verify(ftp).makeDirectory("forbidden");
        verify(ftp, never()).makeDirectory("child");
        verify(ftp, never()).storeFile(anyString(), any());
        verify(ftp, never()).deleteFile(anyString());
    }

    @Test
    void rejectsAnUnsuccessfulStoreWithoutDeletingAnExistingTarget() throws Exception {
        when(ftp.changeWorkingDirectory("/equipment/reports/")).thenReturn(true);
        when(ftp.getReplyString()).thenReturn("550 Store denied");

        FileStorageRuntimeException error = assertThrows(FileStorageRuntimeException.class, () -> upload("reports/"));

        assertTrue(error.getCause().getMessage().contains("550 Store denied"));
        verify(ftp).storeFile(eq("file.bin"), any());
        verify(ftp, never()).deleteFile(anyString());
    }

    @Test
    void resetsTheLoginDirectoryBeforeReusingARelativePathConnection() throws Exception {
        FtpConfig config = new FtpConfig().setStoragePath("relative/");
        FtpPooledObjectFactory factory = new FtpPooledObjectFactory(new FtpFileStorageClientFactory(config));
        when(client.pwd()).thenReturn("/home");
        when(client.cd("/home")).thenReturn(true);
        PooledObject<Ftp> pooled = factory.wrap(client);
        factory.activateObject(pooled);
        factory.activateObject(pooled);

        InOrder order = inOrder(client);
        order.verify(client).pwd();
        order.verify(client).cd("/home");
    }

    private FileInfo upload(String path) {
        return service.of(new byte[] {1}, "file.bin", "application/octet-stream")
                .setPath(path)
                .setSaveFilename("file.bin")
                .upload();
    }
}

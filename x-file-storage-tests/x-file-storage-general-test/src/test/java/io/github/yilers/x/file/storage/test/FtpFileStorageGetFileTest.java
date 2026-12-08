package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.hutool.extra.ftp.Ftp;
import io.github.yilers.x.file.storage.core.get.GetFilePretreatment;
import io.github.yilers.x.file.storage.core.get.RemoteFileInfo;
import io.github.yilers.x.file.storage.core.platform.FileStorageClientFactory;
import io.github.yilers.x.file.storage.core.platform.FtpFileStorage;
import java.util.Calendar;
import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPFile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FtpFileStorageGetFileTest {
    @Mock
    private FileStorageClientFactory<Ftp> factory;

    @Mock
    private Ftp client;

    @Mock
    private FTPClient ftpClient;

    private final FtpFileStorage storage = new FtpFileStorage();
    private final GetFilePretreatment request =
            new GetFilePretreatment().setPlatform("ftp").setPath("target/").setFilename("sample.txt");

    @BeforeEach
    void setUp() {
        storage.setStoragePath("/storage/");
        storage.setBasePath("");
        storage.setDomain("https://example.test/");
        storage.setClientFactory(factory);
        when(factory.getClient()).thenReturn(client);
    }

    @Test
    void skipsListingWhenDirectoryChangeFails() {
        when(client.cd("/storage/target/")).thenReturn(false);

        assertNull(storage.getFile(request));
        verify(client, never()).getClient();
        verify(factory).returnClient(client);
    }

    @Test
    void returnsNullWhenDirectoryDoesNotContainFile() throws Exception {
        when(client.cd("/storage/target/")).thenReturn(true);
        when(client.getClient()).thenReturn(ftpClient);
        when(ftpClient.listFiles("sample.txt")).thenReturn(new FTPFile[0]);

        assertNull(storage.getFile(request));
        verify(factory).returnClient(client);
    }

    @Test
    void returnsFileFromTargetDirectory() throws Exception {
        FTPFile entry = new FTPFile();
        entry.setName("sample.txt");
        entry.setSize(42);
        entry.setTimestamp(Calendar.getInstance());
        when(client.cd("/storage/target/")).thenReturn(true);
        when(client.getClient()).thenReturn(ftpClient);
        when(ftpClient.listFiles(entry.getName())).thenReturn(new FTPFile[] {entry});

        RemoteFileInfo file = storage.getFile(request);

        assertEquals("https://example.test/target/sample.txt", file.getUrl());
        assertEquals(42L, file.getSize());
        verify(factory).returnClient(client);
    }
}

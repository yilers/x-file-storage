package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.hutool.extra.ftp.Ftp;
import io.github.yilers.x.file.storage.core.FileInfo;
import io.github.yilers.x.file.storage.core.exception.FileStorageRuntimeException;
import io.github.yilers.x.file.storage.core.platform.FtpFileStorage;
import io.github.yilers.x.file.storage.core.platform.FtpFileStorageClientFactory;
import java.io.IOException;
import java.io.InputStream;
import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.pool2.impl.GenericObjectPool;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class FtpFileStorageDownloadTest {
    private final Ftp client = mock(Ftp.class);
    private final FTPClient ftp = mock(FTPClient.class);
    private final FtpFileStorageClientFactory factory = new FtpFileStorageClientFactory();
    private final FtpFileStorage storage = new FtpFileStorage();
    private final FileInfo file = new FileInfo("", "", "file.txt").setThFilename("thumb.txt");
    private GenericObjectPool<Ftp> pool;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws Exception {
        pool = mock(GenericObjectPool.class);
        factory.setPool(pool);
        storage.setClientFactory(factory);
        storage.setStoragePath("/");
        when(pool.borrowObject()).thenReturn(client);
        when(client.getClient()).thenReturn(ftp);
        when(ftp.isConnected()).thenReturn(true);
    }

    @Test
    void reusesConnectionAfterMissingFileWithoutWaitingForAnotherReply() throws Exception {
        InputStream stream = mock(InputStream.class);
        when(ftp.retrieveFileStream("file.txt")).thenReturn(null, stream);
        when(ftp.getReplyString()).thenReturn("550 File not found");
        when(ftp.completePendingCommand()).thenReturn(true);

        FileStorageRuntimeException missing = assertThrows(
                FileStorageRuntimeException.class,
                () -> storage.download(file, in -> {
                    throw new AssertionError("Missing file has no stream");
                }));
        assertEquals("FTP 无法打开下载数据流：550 File not found", missing.getCause().getMessage());
        verify(ftp, never()).completePendingCommand();

        storage.download(file, in -> assertSame(stream, in));

        InOrder order = inOrder(ftp, stream, pool);
        order.verify(ftp).retrieveFileStream("file.txt");
        order.verify(pool).returnObject(client);
        order.verify(ftp).retrieveFileStream("file.txt");
        order.verify(stream).close();
        order.verify(ftp).completePendingCommand();
        order.verify(pool).returnObject(client);
    }

    @Test
    void finishesTransferWhenConsumerThrowsAndReusesConnectionForThumbnail() throws Exception {
        InputStream stream = mock(InputStream.class);
        InputStream thumbnail = mock(InputStream.class);
        when(ftp.retrieveFileStream("file.txt")).thenReturn(stream);
        when(ftp.retrieveFileStream("thumb.txt")).thenReturn(thumbnail);
        when(ftp.completePendingCommand()).thenReturn(true);
        RuntimeException consumerFailure = new IllegalStateException("read failed");

        FileStorageRuntimeException failure = assertThrows(
                FileStorageRuntimeException.class,
                () -> storage.download(file, in -> {
                    throw consumerFailure;
                }));
        assertSame(consumerFailure, failure.getCause());
        storage.downloadTh(file, in -> assertSame(thumbnail, in));

        InOrder order = inOrder(ftp, stream, thumbnail, pool);
        order.verify(stream).close();
        order.verify(ftp).completePendingCommand();
        order.verify(pool).returnObject(client);
        order.verify(ftp).retrieveFileStream("thumb.txt");
        order.verify(thumbnail).close();
        order.verify(ftp).completePendingCommand();
        order.verify(pool).returnObject(client);
    }

    @Test
    void invalidatesConnectionAfterUnsuccessfulTransferReply() throws Exception {
        InputStream stream = mock(InputStream.class);
        when(ftp.retrieveFileStream("thumb.txt")).thenReturn(stream);
        when(ftp.getReplyString()).thenReturn("426 Transfer aborted");
        when(ftp.isConnected()).thenReturn(false);

        FileStorageRuntimeException failure =
                assertThrows(FileStorageRuntimeException.class, () -> storage.downloadTh(file, in -> {}));

        assertEquals("FTP 下载未完成：426 Transfer aborted", failure.getCause().getMessage());
        InOrder order = inOrder(ftp, stream, pool);
        order.verify(stream).close();
        order.verify(ftp).completePendingCommand();
        order.verify(ftp).disconnect();
        order.verify(pool).invalidateObject(client);
        verify(pool, never()).returnObject(client);
    }

    @Test
    void keepsConsumerFailureWhenCompletingTheTransferAlsoFails() throws Exception {
        when(ftp.retrieveFileStream("file.txt")).thenReturn(mock(InputStream.class));
        IOException replyFailure = new IOException("control connection timed out");
        when(ftp.completePendingCommand()).thenThrow(replyFailure);
        when(ftp.isConnected()).thenReturn(false);
        RuntimeException consumerFailure = new IllegalStateException("read failed");

        FileStorageRuntimeException failure = assertThrows(
                FileStorageRuntimeException.class,
                () -> storage.download(file, in -> {
                    throw consumerFailure;
                }));

        assertSame(consumerFailure, failure.getCause());
        assertSame(replyFailure, consumerFailure.getSuppressed()[0]);
        verify(pool).invalidateObject(client);
    }
}

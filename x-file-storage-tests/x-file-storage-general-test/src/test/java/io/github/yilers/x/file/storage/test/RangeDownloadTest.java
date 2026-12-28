package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.yilers.x.file.storage.core.*;
import io.github.yilers.x.file.storage.core.exception.FileStorageRuntimeException;
import io.github.yilers.x.file.storage.core.platform.*;
import java.nio.file.*;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RangeDownloadTest {
    @TempDir
    Path root;

    @Test
    void readsClosedOpenAndSuffixRangesOnBothLocalAdapters() throws Exception {
        byte[] bytes = {1, 2, 3, 4, 5};
        Files.write(root.resolve("test.bin"), bytes);
        LocalFileStorage local = new LocalFileStorage();
        local.setBasePath(root + "/");
        LocalPlusFileStorage plus = new LocalPlusFileStorage();
        plus.setStoragePath(root + "/");
        for (FileStorage storage : new FileStorage[] {local, plus}) {
            FileInfo info = new FileInfo()
                    .setBasePath("")
                    .setPath("")
                    .setFilename("test.bin")
                    .setSize(5L);
            Downloader download = new Downloader(info, Collections.emptyList(), storage, Downloader.TARGET_FILE);
            assertArrayEquals(bytes, download.bytes());
            ProgressListener progress = mock(ProgressListener.class);
            assertArrayEquals(
                    new byte[] {2, 3},
                    download.setRange(1, 2).setProgressListener(progress).bytes());
            verify(progress).progress(2L, 2L);
            assertArrayEquals(new byte[] {5}, download.setRange(4).bytes());
            assertArrayEquals(new byte[] {4, 5}, download.setSuffixLength(2).bytes());
            assertArrayEquals(bytes, download.setRange(0, Long.MAX_VALUE).bytes());
            assertThrows(IllegalArgumentException.class, () -> download.setRange(5));
            assertThrows(IllegalArgumentException.class, () -> download.setRange(2, 1));
            assertThrows(IllegalArgumentException.class, () -> download.setSuffixLength(0));
            Downloader hash = new Downloader(info, Collections.emptyList(), storage, Downloader.TARGET_FILE);
            hash.setHashCalculatorMd5().setRange(1, 2).bytes();
            assertEquals(
                    cn.hutool.crypto.digest.DigestUtil.md5Hex(new byte[] {2, 3}),
                    hash.getHashCalculatorManager().getHashInfo().getMd5());
            info.setSize(0L);
            assertThrows(IllegalArgumentException.class, () -> download.setRange(0));
        }
    }

    @Test
    void refusesUnsupportedAdaptersWithoutReadingTheFile() {
        Downloader download = new Downloader(
                new FileInfo().setSize(1L), Collections.emptyList(), mock(FileStorage.class), Downloader.TARGET_FILE);
        assertThrows(FileStorageRuntimeException.class, () -> download.setRange(0));
    }

    /** 在网络调用边界截获原生 SDK 参数，避免依赖真实云账号。 */
    @Test
    void passesClosedIntervalToNativeClients() throws Exception {
        FileInfo info = new FileInfo("", "", "test.bin").setSize(10L);
        int start = 2;
        int end = 5;
        MinioFileStorage minio = spy(new MinioFileStorage());
        minio.setBucketName("test-bucket");
        io.minio.MinioClient minioClient = mock(io.minio.MinioClient.class);
        doReturn(minioClient).when(minio).getClient();
        when(minioClient.getObject(any())).thenThrow(new IllegalStateException("stop"));
        assertThrows(FileStorageRuntimeException.class, () -> new Downloader(
                        info, Collections.emptyList(), minio, Downloader.TARGET_FILE)
                .setRange(start, end)
                .bytes());
        verify(minioClient).getObject(argThat(args -> args.offset() == start && args.length() == end - start + 1));

        AliyunOssFileStorage oss = spy(new AliyunOssFileStorage());
        oss.setBucketName("test-bucket");
        com.aliyun.oss.OSS ossClient = mock(com.aliyun.oss.OSS.class);
        doReturn(ossClient).when(oss).getClient();
        when(ossClient.getObject(any(com.aliyun.oss.model.GetObjectRequest.class)))
                .thenThrow(new IllegalStateException("stop"));
        assertThrows(FileStorageRuntimeException.class, () -> new Downloader(
                        info, Collections.emptyList(), oss, Downloader.TARGET_FILE)
                .setRange(start, end)
                .bytes());
        verify(ossClient)
                .getObject(argThat((com.aliyun.oss.model.GetObjectRequest req) ->
                        java.util.Arrays.equals(req.getRange(), new long[] {start, end})));

        TencentCosFileStorage cos = spy(new TencentCosFileStorage());
        cos.setBucketName("test-bucket");
        com.qcloud.cos.COSClient cosClient = mock(com.qcloud.cos.COSClient.class);
        doReturn(cosClient).when(cos).getClient();
        when(cosClient.getObject(any(com.qcloud.cos.model.GetObjectRequest.class)))
                .thenThrow(new IllegalStateException("stop"));
        assertThrows(FileStorageRuntimeException.class, () -> new Downloader(
                        info, Collections.emptyList(), cos, Downloader.TARGET_FILE)
                .setRange(start, end)
                .bytes());
        verify(cosClient)
                .getObject(argThat((com.qcloud.cos.model.GetObjectRequest req) ->
                        java.util.Arrays.equals(req.getRange(), new long[] {start, end})));
    }
}

package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.*;

import io.github.yilers.x.file.storage.core.*;
import io.github.yilers.x.file.storage.core.platform.AmazonS3V2FileStorage;
import io.github.yilers.x.file.storage.core.presigned.GeneratePresignedUrlResult;
import io.github.yilers.x.file.storage.core.upload.FilePartInfo;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import software.amazon.awssdk.services.s3.S3Client;

/** 仅在显式指定测试环境时连接 RustFS，每次运行使用独立桶。 */
@EnabledIfEnvironmentVariable(named = "XFS_RUSTFS_TEST", matches = "true")
class RustFsIntegrationTest {
    private static final String INTERNAL = System.getenv().getOrDefault("XFS_INTERNAL", "http://127.0.0.1:9100");
    private static final String EXTERNAL = System.getenv().getOrDefault("XFS_EXTERNAL", "http://localhost:9100");
    private static final int PART_SIZE = 5 * 1024 * 1024;
    private final String bucket = "xfs-" + UUID.randomUUID();
    private FileStorageService service;
    private S3Client sdk;
    private boolean created;

    @BeforeEach
    void start() {
        FileStorageProperties.AmazonS3V2Config config = new FileStorageProperties.AmazonS3V2Config()
                .setAccessKey(Objects.requireNonNull(System.getenv("RUSTFS_ACCESS_KEY")))
                .setSecretKey(Objects.requireNonNull(System.getenv("RUSTFS_SECRET_KEY")))
                .setEndPoint(INTERNAL)
                .setPresignedEndPoint(EXTERNAL)
                .setPathStyleAccess(true)
                .setRegion("us-east-1")
                .setRequestChecksumCalculation("WHEN_REQUIRED")
                .setBucketName(bucket)
                .setDomain("https://cdn.example.test/")
                .setBasePath("uploads/");
        config.setPlatform("rustfs");
        service = FileStorageServiceBuilder.create(new FileStorageProperties()
                        .setDefaultPlatform("rustfs")
                        .setAmazonS3V2(Collections.singletonList(config)))
                .useDefault()
                .build();
        AmazonS3V2FileStorage storage = service.getFileStorage();
        sdk = storage.getClient().getClient();
        assertEquals(
                INTERNAL,
                sdk.serviceClientConfiguration().endpointOverride().get().toString());
        sdk.createBucket(b -> b.bucket(bucket));
        created = true;
        assertTrue(service.testConnection().isSuccess());
    }

    @AfterEach
    void close() {
        try {
            if (created) sdk.deleteBucket(b -> b.bucket(bucket));
        } finally {
            if (service != null) service.destroy();
        }
    }

    private static Date expiry() {
        return new Date(System.currentTimeMillis() + 120000);
    }

    /** 只发送浏览器可以主动设置的请求头，禁止跟随重定向。 */
    private HttpURLConnection request(GeneratePresignedUrlResult signed, byte[] data) throws IOException {
        assertTrue(signed.isBrowserCompatible());
        URL url = new URL(signed.getUrl());
        assertEquals(EXTERNAL, url.getProtocol() + "://" + url.getAuthority());
        HttpURLConnection connection = (HttpURLConnection) url.openConnection(Proxy.NO_PROXY);
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(30000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestMethod(signed.getMethod());
        signed.getClientHeaders().forEach(connection::setRequestProperty);
        if (data != null) {
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(data.length);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(data);
            }
        }
        return connection;
    }

    private String put(GeneratePresignedUrlResult signed, byte[] bytes) throws IOException {
        HttpURLConnection c = request(signed, bytes);
        try {
            assertEquals(200, c.getResponseCode());
            return Objects.requireNonNull(c.getHeaderField("ETag"));
        } finally {
            c.disconnect();
        }
    }

    @Test
    void ordinaryAndSignedOperations() throws Exception {
        byte[] bytes = new byte[] {1, 2, 3};
        FileInfo info = service.of(bytes, "test.bin")
                .setPath("内 容/")
                .setSaveFilename("a+b.bin")
                .upload();
        try {
            assertTrue(info.getUrl().startsWith("https://cdn.example.test/"));
            assertEquals(3L, service.getFile(info).getSize());
            assertTrue(service.isSupportRangeDownload());
            assertArrayEquals(
                    new byte[] {2}, service.download(info).setRange(1, 1).bytes());
            assertArrayEquals(
                    new byte[] {2, 3}, service.download(info).setRange(1).bytes());
            assertArrayEquals(
                    new byte[] {3}, service.download(info).setSuffixLength(1).bytes());
            assertArrayEquals(bytes, service.download(info).bytes());
            assertNotNull(service.generatePresignedUrl(info, expiry()));
            byte[] replacement = new byte[] {4, 5, 6};
            GeneratePresignedUrlResult upload = service.generatePresignedUrl()
                    .setMethod("PUT")
                    .setPath(info.getPath())
                    .setFilename(info.getFilename())
                    .setExpiration(expiry())
                    .putHeaders("Content-Type", "application/octet-stream")
                    .generatePresignedUrl();
            put(upload, replacement);
            GeneratePresignedUrlResult download = service.generatePresignedUrl()
                    .setMethod("GET")
                    .setPath(info.getPath())
                    .setFilename(info.getFilename())
                    .setExpiration(expiry())
                    .generatePresignedUrl();
            HttpURLConnection c = request(download, null);
            try (InputStream in = c.getInputStream()) {
                assertArrayEquals(replacement, cn.hutool.core.io.IoUtil.readBytes(in));
            } finally {
                c.disconnect();
            }
            GeneratePresignedUrlResult expired = service.generatePresignedUrl()
                    .setMethod("GET")
                    .setPath(info.getPath())
                    .setFilename(info.getFilename())
                    .setExpiration(new Date(System.currentTimeMillis() + 2000))
                    .generatePresignedUrl();
            Thread.sleep(3500);
            HttpURLConnection denied = request(expired, null);
            try {
                assertEquals(403, denied.getResponseCode());
            } finally {
                denied.disconnect();
            }
        } finally {
            assertTrue(service.delete(info));
        }
        assertFalse(service.exists(info));
    }

    private FileInfo init() {
        return service.initiateMultipartUpload()
                .setPath("视频/")
                .setOriginalFilename("sample.bin")
                .setContentType("application/octet-stream")
                .init();
    }

    private String uploadPart(FileInfo info, int number, byte[] data) throws IOException {
        GeneratePresignedUrlResult signed = service.generateUploadPartPresignedUrl(info)
                .setPartNumber(number)
                .setExpiration(expiry())
                .generatePresignedUrl();
        assertEquals("PUT", signed.getMethod());
        assertEquals(info.getUploadId(), signed.getUploadId());
        assertEquals(number, signed.getPartNumber());
        return put(signed, data);
    }

    @Test
    void resumeMissingPartAndVerifyBytes() throws Exception {
        FileInfo info = init();
        byte[] bytes = new byte[PART_SIZE * 2 + 37];
        new Random(42).nextBytes(bytes);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        boolean complete = false;
        try {
            Future<String> first = pool.submit(() -> uploadPart(info, 1, Arrays.copyOfRange(bytes, 0, PART_SIZE)));
            Future<String> last =
                    pool.submit(() -> uploadPart(info, 3, Arrays.copyOfRange(bytes, 2 * PART_SIZE, bytes.length)));
            assertNotNull(first.get(60, TimeUnit.SECONDS));
            assertNotNull(last.get(60, TimeUnit.SECONDS));
            List<FilePartInfo> uploaded = service.listParts(info).listParts().getList();
            assertEquals(
                    Arrays.asList(1, 3),
                    uploaded.stream().map(FilePartInfo::getPartNumber).collect(Collectors.toList()));
            uploadPart(info, 2, Arrays.copyOfRange(bytes, PART_SIZE, 2 * PART_SIZE));
            assertEquals(3, service.listParts(info).listParts().getList().size());
            service.completeMultipartUpload(info).complete();
            complete = true;
            assertArrayEquals(bytes, service.download(info).bytes());
        } finally {
            pool.shutdownNow();
            if (complete) service.delete(info);
            else service.abortMultipartUpload(info).abort();
        }
    }

    @Test
    void abortRemovesRemoteTask() throws Exception {
        FileInfo info = init();
        try {
            uploadPart(info, 1, new byte[] {1});
        } finally {
            service.abortMultipartUpload(info).abort();
        }
        assertTrue(sdk.listMultipartUploads(b -> b.bucket(bucket)).uploads().isEmpty());
        assertFalse(service.exists(info));
    }
}

package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.*;

import io.github.yilers.x.file.storage.core.*;
import io.github.yilers.x.file.storage.core.exception.FileStorageRuntimeException;
import io.github.yilers.x.file.storage.core.platform.*;
import io.github.yilers.x.file.storage.core.presigned.*;
import io.minio.MinioClient;
import java.net.*;
import java.util.*;
import org.junit.jupiter.api.Test;

/** 用测试凭据调用厂商 SDK 本地签名，检查实际 URL 参数，不访问云端。 */
class UploadPartSigningTest {
    private static final String BUCKET = "test-1234567890";
    private static final String TASK = "abc+/=xyz";
    private static final String KEY = "test-access-key";
    private static final String SECRET = "test-secret-key";

    private static Date expiry() {
        return new Date(System.currentTimeMillis() + 120000);
    }

    private static void assertPart(GeneratePresignedUrlResult result) throws Exception {
        assertEquals("PUT", result.getMethod());
        assertEquals(42, result.getPartNumber());
        assertEquals(TASK, result.getUploadId());
        assertNotNull(result.getExpiration());
        URI uri = URI.create(result.getUrl());
        assertTrue(uri.getPath().endsWith("/dir/file.bin"));
        List<String> parts = new ArrayList<>();
        for (String pair : uri.getRawQuery().split("&")) {
            parts.add(URLDecoder.decode(pair, "UTF-8"));
        }
        assertEquals(1, Collections.frequency(parts, "uploadId=" + TASK));
        assertEquals(1, Collections.frequency(parts, "partNumber=42"));
        assertFalse(result.getUrl().contains(SECRET));
    }

    private static void check(FileStorageService service) throws Exception {
        try {
            verifyPart(service);
        } finally {
            service.destroy();
        }
    }

    private static void verifyPart(FileStorageService service) throws Exception {
        assertTrue(service.getPresignedUrlSupportInfo().getIsSupportUploadPart());
        FileInfo info = new FileInfo("", "dir/", "file.bin")
                .setUploadId(TASK)
                .setPlatform(service.getProperties().getDefaultPlatform());
        GeneratePresignedUrlPretreatment request =
                service.generateUploadPartPresignedUrl(info).setPartNumber(42).setExpiration(expiry());
        assertPart(request.generatePresignedUrl());
        assertTrue(request.getQueryParams().isEmpty());
    }

    @Test
    void minio() throws Exception {
        FileStorageProperties.MinioConfig c = new FileStorageProperties.MinioConfig().setBucketName(BUCKET);
        c.setPlatform("minio");
        MinioFileStorageClientFactory factory = new MinioFileStorageClientFactory(c);
        // 显式指定 region，避免 SDK 查询桶所在区域。
        factory.setClient(MinioClient.builder()
                .endpoint("https://minio.example.test")
                .region("us-east-1")
                .credentials(KEY, SECRET)
                .build());
        check(FileStorageServiceBuilder.create(new FileStorageProperties().setDefaultPlatform("minio"))
                .useDefault()
                .addFileStorage(new MinioFileStorage(c, factory))
                .build());
    }

    @Test
    void aliyun() throws Exception {
        FileStorageProperties.AliyunOssConfig c = new FileStorageProperties.AliyunOssConfig()
                .setBucketName(BUCKET)
                .setAccessKey(KEY)
                .setSecretKey(SECRET)
                .setEndPoint("https://oss-cn-hangzhou.aliyuncs.com");
        c.setPlatform("oss");
        check(FileStorageServiceBuilder.create(new FileStorageProperties()
                        .setDefaultPlatform("oss")
                        .setAliyunOss(Collections.singletonList(c)))
                .useDefault()
                .build());
    }

    @Test
    void tencent() throws Exception {
        FileStorageProperties.TencentCosConfig c = new FileStorageProperties.TencentCosConfig()
                .setBucketName(BUCKET)
                .setSecretId(KEY)
                .setSecretKey(SECRET)
                .setRegion("ap-guangzhou");
        c.setPlatform("cos");
        check(FileStorageServiceBuilder.create(new FileStorageProperties()
                        .setDefaultPlatform("cos")
                        .setTencentCos(Collections.singletonList(c)))
                .useDefault()
                .build());
    }

    @Test
    void s3V2LegacyAndTypedRequests() throws Exception {
        FileStorageProperties.AmazonS3V2Config config = new FileStorageProperties.AmazonS3V2Config()
                .setBucketName(BUCKET)
                .setRegion("us-east-1")
                .setAccessKey(KEY)
                .setSecretKey(SECRET)
                .setEndPoint("http://internal.example.test:9000")
                .setPresignedEndPoint("https://files.example.test")
                .setPathStyleAccess(true);
        config.setPlatform("s3");
        FileStorageService service = FileStorageServiceBuilder.create(new FileStorageProperties()
                        .setDefaultPlatform("s3")
                        .setAmazonS3V2(Collections.singletonList(config)))
                .useDefault()
                .build();
        try {
            GeneratePresignedUrlPretreatment legacy = service.generatePresignedUrl()
                    .setPath("dir/")
                    .setFilename("file.bin")
                    .setExpiration(expiry())
                    .setMethod("UploadPart");
            assertThrows(FileStorageRuntimeException.class, legacy::generatePresignedUrl);
            legacy.putQueryParams("uploadId", TASK).putQueryParams("partNumber", "42");
            assertPart(legacy.generatePresignedUrl());
            legacy.getQueryParams().remove("partNumber");
            assertEquals(
                    "DELETE",
                    legacy.setMethod("AbortMultipartUpload")
                            .generatePresignedUrl()
                            .getMethod());
            assertEquals(
                    "POST",
                    legacy.setMethod("CompleteMultipartUpload")
                            .generatePresignedUrl()
                            .getMethod());
            FileInfo info =
                    new FileInfo("", "dir/", "file.bin").setUploadId(TASK).setPlatform("s3");
            assertThrows(FileStorageRuntimeException.class, () -> service.generateUploadPartPresignedUrl(info)
                    .setExpiration(expiry())
                    .setPartNumber(10001)
                    .generatePresignedUrl());
            verifyPart(service);
        } finally {
            service.destroy();
        }
    }
}

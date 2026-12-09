package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.yilers.x.file.storage.core.FileStorageProperties.AmazonS3Config;
import io.github.yilers.x.file.storage.core.FileStorageProperties.AmazonS3V2Config;
import io.github.yilers.x.file.storage.core.platform.AmazonS3FileStorageClientFactory;
import io.github.yilers.x.file.storage.core.platform.AmazonS3V2FileStorageClientFactory;
import java.time.Duration;
import java.util.Date;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;

class AmazonS3CompatibilityOptionsTest {
    private static final String BUCKET = "test-bucket";
    private static final String ENDPOINT = "http://s3.example.test:9000";

    @Test
    void s3V1SignsPathStyleUrlsForCustomEndpoints() {
        AmazonS3FileStorageClientFactory factory = new AmazonS3FileStorageClientFactory(
                v1Config().setEndPoint(ENDPOINT).setPathStyleAccess(true).setChunkedEncoding(false));
        try {
            java.net.URL url = factory.getClient().generatePresignedUrl(BUCKET, "hello.txt", expiration());
            assertEquals("s3.example.test", url.getHost());
            assertEquals("/test-bucket/hello.txt", url.getPath());
        } finally {
            factory.close();
        }
    }

    @Test
    void s3V2SignsBrowserExecutablePathStyleUrlsAndKeepsChecksumPolicy() {
        AmazonS3V2FileStorageClientFactory factory = new AmazonS3V2FileStorageClientFactory(v2Config()
                .setEndPoint(ENDPOINT)
                .setPathStyleAccess(true)
                .setChunkedEncoding(false)
                .setRequestChecksumCalculation("WHEN_REQUIRED"));
        try {
            assertEquals(
                    RequestChecksumCalculation.WHEN_REQUIRED,
                    factory.getClient().getClient().serviceClientConfiguration().requestChecksumCalculation());
            PresignedGetObjectRequest signed = signV2(factory);
            assertEquals("s3.example.test", signed.url().getHost());
            assertEquals("/test-bucket/hello.txt", signed.url().getPath());
            assertTrue(signed.isBrowserExecutable());
        } finally {
            factory.close();
        }
    }

    @Test
    void s3V2UsesSdkAddressingDefaultsWhenOptionsAreOmitted() {
        AmazonS3V2FileStorageClientFactory factory =
                new AmazonS3V2FileStorageClientFactory(v2Config().setEndPoint(ENDPOINT));
        try {
            PresignedGetObjectRequest signed = signV2(factory);
            assertEquals("test-bucket.s3.example.test", signed.url().getHost());
            assertEquals("/hello.txt", signed.url().getPath());
            assertTrue(signed.isBrowserExecutable());
        } finally {
            factory.close();
        }
    }

    @Test
    void bothSdkVersionsCanUseAnAccelerateEndpoint() {
        AmazonS3FileStorageClientFactory v1 =
                new AmazonS3FileStorageClientFactory(v1Config().setAccelerate(true));
        AmazonS3V2FileStorageClientFactory v2 =
                new AmazonS3V2FileStorageClientFactory(v2Config().setAccelerate(true));
        try {
            assertEquals(
                    "test-bucket.s3-accelerate.amazonaws.com",
                    v1.getClient()
                            .generatePresignedUrl(BUCKET, "hello.txt", expiration())
                            .getHost());
            assertEquals(
                    "test-bucket.s3-accelerate.amazonaws.com", signV2(v2).url().getHost());
        } finally {
            v1.close();
            v2.close();
        }
    }

    @Test
    void rejectsConflictingAddressingOptions() {
        AmazonS3FileStorageClientFactory v1 = new AmazonS3FileStorageClientFactory(
                v1Config().setPathStyleAccess(true).setAccelerate(true));
        AmazonS3V2FileStorageClientFactory v2 = new AmazonS3V2FileStorageClientFactory(
                v2Config().setPathStyleAccess(true).setAccelerate(true));
        assertThrows(IllegalArgumentException.class, v1::getClient);
        assertThrows(IllegalArgumentException.class, () -> v2.getClient().getClient());
        assertThrows(IllegalArgumentException.class, () -> v2.getClient().getPresigner());
    }

    private static AmazonS3Config v1Config() {
        return new AmazonS3Config()
                .setRegion("us-east-1")
                .setAccessKey("test-key")
                .setSecretKey("test-secret");
    }

    private static AmazonS3V2Config v2Config() {
        return new AmazonS3V2Config()
                .setRegion("us-east-1")
                .setAccessKey("test-key")
                .setSecretKey("test-secret");
    }

    private static Date expiration() {
        return Date.from(java.time.Instant.now().plusSeconds(300));
    }

    private static PresignedGetObjectRequest signV2(AmazonS3V2FileStorageClientFactory factory) {
        return factory.getClient()
                .getPresigner()
                .presignGetObject(GetObjectPresignRequest.builder()
                        .signatureDuration(Duration.ofMinutes(5))
                        .getObjectRequest(request -> request.bucket(BUCKET).key("hello.txt"))
                        .build());
    }
}

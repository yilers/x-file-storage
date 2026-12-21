package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.yilers.x.file.storage.core.FileStorageProperties.AmazonS3Config;
import io.github.yilers.x.file.storage.core.FileStorageProperties.AmazonS3V2Config;
import io.github.yilers.x.file.storage.core.platform.AmazonS3FileStorageClientFactory;
import io.github.yilers.x.file.storage.core.platform.AmazonS3V2FileStorageClientFactory;
import io.github.yilers.x.file.storage.spring.SpringFileStorageProperties.SpringAmazonS3V2Config;
import java.time.Duration;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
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
    void bindsSigningEndpointSeparately() {
        String key = "dromara.x-file-storage.amazon-s3-v2[0]";
        MapConfigurationPropertySource source = new MapConfigurationPropertySource();
        source.put(key + ".end-point", ENDPOINT);
        source.put(key + ".presigned-end-point", "https://files.example.test");
        SpringAmazonS3V2Config config = new Binder(source)
                .bind(key, Bindable.of(SpringAmazonS3V2Config.class))
                .get();
        assertEquals(ENDPOINT, config.getEndPoint());
        assertEquals("https://files.example.test", config.getPresignedEndPoint());
    }

    @Test
    void separatesSdkAndSigningEndpoints() {
        AmazonS3V2FileStorageClientFactory factory = new AmazonS3V2FileStorageClientFactory(v2Config()
                .setEndPoint(ENDPOINT)
                .setPresignedEndPoint("https://files.example.test:9443")
                .setPathStyleAccess(true));
        try {
            assertEquals(
                    ENDPOINT,
                    factory.getClient()
                            .getClient()
                            .serviceClientConfiguration()
                            .endpointOverride()
                            .get()
                            .toString());
            assertEquals("files.example.test:9443", signV2(factory).url().getAuthority());
            assertEquals("https", signV2(factory).url().getProtocol());
            assertSame(factory.getClient().getPresigner(), factory.getClient().getPresigner());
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

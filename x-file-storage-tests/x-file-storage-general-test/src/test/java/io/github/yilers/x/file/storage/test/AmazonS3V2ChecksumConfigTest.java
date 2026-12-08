package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.yilers.x.file.storage.core.FileStorageProperties.AmazonS3V2Config;
import io.github.yilers.x.file.storage.core.platform.AmazonS3V2FileStorageClientFactory;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;

class AmazonS3V2ChecksumConfigTest {
    @Test
    void appliesPlatformChecksumStrategyToSdkClient() {
        AmazonS3V2Config config = new AmazonS3V2Config()
                .setAccessKey("test-access-key")
                .setSecretKey("test-secret-key")
                .setRegion("us-east-1")
                .setEndPoint("http://127.0.0.1:9000/")
                .setRequestChecksumCalculation("WHEN_REQUIRED");
        AmazonS3V2FileStorageClientFactory factory = new AmazonS3V2FileStorageClientFactory(config);
        try {
            assertEquals(
                    RequestChecksumCalculation.WHEN_REQUIRED,
                    factory.getClient().getClient().serviceClientConfiguration().requestChecksumCalculation());
        } finally {
            factory.close();
        }
    }
}

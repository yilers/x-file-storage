package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import io.github.yilers.x.file.storage.core.FileStorageProperties.MinioConfig;
import io.github.yilers.x.file.storage.core.platform.MinioFileStorageClientFactory;
import io.minio.MinioClient;
import org.junit.jupiter.api.Test;

class MinioFileStorageClientFactoryTest {
    @Test
    void initializesRealMinioClientWithManagedDependencies() throws Exception {
        MinioConfig config = new MinioConfig()
                .setEndPoint("http://127.0.0.1:9000")
                .setAccessKey("test-access-key")
                .setSecretKey("test-secret-key");
        MinioFileStorageClientFactory factory = new MinioFileStorageClientFactory(config);

        try (MinioClient client = factory.getClient()) {
            assertNotNull(client);
        }
    }
}

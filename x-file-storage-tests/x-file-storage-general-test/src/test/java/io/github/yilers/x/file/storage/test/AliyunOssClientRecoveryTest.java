package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.aliyun.oss.ClientException;
import com.aliyun.oss.OSS;
import io.github.yilers.x.file.storage.core.FileStorageProperties.AliyunOssConfig;
import io.github.yilers.x.file.storage.core.platform.AliyunOssFileStorageClientFactory;
import java.util.Date;
import org.junit.jupiter.api.Test;

class AliyunOssClientRecoveryTest {
    @Test
    void rebuildsAfterSdkPoolShutdownAndKeepsCnameConfiguration() {
        AliyunOssConfig config = new AliyunOssConfig()
                .setEndPoint("https://files.example.com")
                .setSupportCname(true)
                .setAccessKey("test-access-key")
                .setSecretKey("test-secret-key");
        try (AliyunOssFileStorageClientFactory factory = new AliyunOssFileStorageClientFactory(config)) {
            OSS closed = factory.getClient();
            closed.shutdown();

            ClientException failure =
                    assertThrows(ClientException.class, () -> closed.getObject("example-bucket", "example.pdf"));
            assertEquals("Connection pool shut down", failure.getCause().getMessage());

            OSS fresh = factory.getClient();
            assertNotSame(closed, fresh);
            assertSame(fresh, factory.getClient());
            assertEquals(
                    "files.example.com",
                    fresh.generatePresignedUrl(
                                    "example-bucket", "example.pdf", new Date(System.currentTimeMillis() + 60_000))
                            .getHost());
        }
    }

    @Test
    void rethrowsWithoutRetryingAndDoesNotInvalidateAReplacement() {
        ClientException failure = new ClientException(new IllegalStateException("Connection pool shut down"));
        OSS invalid = mock(OSS.class);
        when(invalid.getObject("example-bucket", "example.pdf")).thenThrow(failure);
        OSS replacement = mock(OSS.class);

        try (AliyunOssFileStorageClientFactory factory = new AliyunOssFileStorageClientFactory()) {
            factory.setClient(invalid);
            OSS oldClient = factory.getClient();

            assertSame(
                    failure,
                    assertThrows(ClientException.class, () -> oldClient.getObject("example-bucket", "example.pdf")));
            verify(invalid).getObject("example-bucket", "example.pdf");
            verify(invalid).shutdown();

            factory.setClient(replacement);
            OSS replacementClient = factory.getClient();
            assertSame(
                    failure,
                    assertThrows(ClientException.class, () -> oldClient.getObject("example-bucket", "example.pdf")));
            assertSame(replacementClient, factory.getClient());
            verify(invalid).shutdown();
            verifyNoInteractions(replacement);
        }
    }

    @Test
    void retainsTheClientWhenTheFailureIsUnrelated() {
        ClientException failure = new ClientException(new IllegalStateException("Unrelated failure"));
        OSS delegate = mock(OSS.class);
        when(delegate.getObject("example-bucket", "example.pdf")).thenThrow(failure);

        try (AliyunOssFileStorageClientFactory factory = new AliyunOssFileStorageClientFactory()) {
            factory.setClient(delegate);
            OSS client = factory.getClient();

            assertSame(
                    failure,
                    assertThrows(ClientException.class, () -> client.getObject("example-bucket", "example.pdf")));
            assertSame(client, factory.getClient());
        }
    }
}

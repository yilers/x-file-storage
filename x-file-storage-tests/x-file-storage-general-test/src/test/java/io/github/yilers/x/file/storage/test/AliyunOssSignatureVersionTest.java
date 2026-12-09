package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.yilers.x.file.storage.core.FileStorageProperties.AliyunOssConfig;
import io.github.yilers.x.file.storage.core.platform.AliyunOssFileStorageClientFactory;
import io.github.yilers.x.file.storage.spring.SpringFileStorageProperties.SpringAliyunOssConfig;
import java.net.URI;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class AliyunOssSignatureVersionTest {
    @ParameterizedTest
    @CsvSource(
            value = {
                "omitted,OSSAccessKeyId=",
                "V1,OSSAccessKeyId=",
                "V2,x-oss-signature-version=OSS2",
                "V4,x-oss-signature-version=OSS4-HMAC-SHA256"
            },
            nullValues = "omitted")
    void generatesPresignedUrlsWithTheConfiguredSignature(String version, String marker) {
        AliyunOssConfig config = configureCredentials(new AliyunOssConfig())
                .setSignatureVersion(version)
                .setRegion("V4".equals(version) ? "cn-hangzhou" : null);

        URI url = presign(config);

        assertEquals("example-bucket.oss-cn-hangzhou.aliyuncs.com", url.getHost());
        assertTrue(url.getQuery().contains(marker));
    }

    @Test
    void bindsV4ConfigAndPreservesCnameInPresignedUrls() {
        String prefix = "dromara.x-file-storage.aliyun-oss[0]";
        Map<String, Object> properties = new HashMap<>();
        properties.put(prefix + ".signature-version", "v4");
        properties.put(prefix + ".region", "cn-hangzhou");
        properties.put(prefix + ".support-cname", true);
        AliyunOssConfig config = new Binder(new MapConfigurationPropertySource(properties))
                .bind(prefix, Bindable.of(SpringAliyunOssConfig.class))
                .get();

        URI url = presign(configureCredentials(config).setEndPoint("https://files.example.test"));

        assertEquals("files.example.test", url.getHost());
        assertTrue(url.getQuery().contains("x-oss-signature-version=OSS4-HMAC-SHA256"));
        assertTrue(url.getQuery().contains("/cn-hangzhou/oss/"));
    }

    @Test
    void reportsMissingRegionForV4() {
        AliyunOssConfig config = configureCredentials(new AliyunOssConfig()).setSignatureVersion("V4");
        try (AliyunOssFileStorageClientFactory factory = new AliyunOssFileStorageClientFactory(config)) {
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class, factory::getClient);
            assertTrue(error.getMessage().contains("region"));
        }
    }

    @Test
    void reportsUnsupportedSignatureVersions() {
        AliyunOssConfig config = configureCredentials(new AliyunOssConfig()).setSignatureVersion("V3");
        try (AliyunOssFileStorageClientFactory factory = new AliyunOssFileStorageClientFactory(config)) {
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class, factory::getClient);
            assertTrue(error.getMessage().contains("V1、V2 或 V4"));
        }
    }

    private AliyunOssConfig configureCredentials(AliyunOssConfig config) {
        return config.setAccessKey("test-access-key")
                .setSecretKey("test-secret")
                .setEndPoint("https://oss-cn-hangzhou.aliyuncs.com");
    }

    private URI presign(AliyunOssConfig config) {
        try (AliyunOssFileStorageClientFactory factory = new AliyunOssFileStorageClientFactory(config)) {
            return URI.create(factory.getClient()
                    .generatePresignedUrl(
                            "example-bucket", "example.txt", new Date(System.currentTimeMillis() + 60_000))
                    .toExternalForm());
        }
    }
}

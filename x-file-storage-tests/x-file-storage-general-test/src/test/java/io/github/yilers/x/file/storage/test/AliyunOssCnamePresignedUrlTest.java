package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import io.github.yilers.x.file.storage.core.FileInfo;
import io.github.yilers.x.file.storage.core.FileStorageProperties;
import io.github.yilers.x.file.storage.core.FileStorageProperties.AliyunOssConfig;
import io.github.yilers.x.file.storage.core.FileStorageService;
import io.github.yilers.x.file.storage.core.FileStorageServiceBuilder;
import io.github.yilers.x.file.storage.spring.SpringFileStorageProperties.SpringAliyunOssConfig;
import java.net.URI;
import java.util.Collections;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class AliyunOssCnamePresignedUrlTest {
    @Test
    void defaultsToTheOssBucketHostEvenWithASeparateFileDomain() {
        AliyunOssConfig config = ossConfig(new AliyunOssConfig()).setEndPoint("https://oss-cn-hangzhou.aliyuncs.com");

        assertFalse(config.isSupportCname());
        assertEquals(
                "example-bucket.oss-cn-hangzhou.aliyuncs.com",
                presignedUrl(config).getHost());
    }

    @Test
    void signsWithTheBoundCustomDomainWhenCnameIsEnabled() {
        String prefix = "dromara.x-file-storage.aliyun-oss[0]";
        MapConfigurationPropertySource properties =
                new MapConfigurationPropertySource(Collections.singletonMap(prefix + ".support-cname", "true"));
        AliyunOssConfig bound = new Binder(properties)
                .bind(prefix, Bindable.of(SpringAliyunOssConfig.class))
                .get();
        AliyunOssConfig config = ossConfig(bound).setEndPoint("https://files.example.com");

        assertEquals("files.example.com", presignedUrl(config).getHost());
    }

    private AliyunOssConfig ossConfig(AliyunOssConfig config) {
        config.setBucketName("example-bucket")
                .setAccessKey("test-access-key")
                .setSecretKey("test-secret-key")
                .setDomain("https://files.example.com/");
        config.setPlatform("oss");
        return config;
    }

    private URI presignedUrl(AliyunOssConfig config) {
        FileStorageProperties properties = new FileStorageProperties();
        properties.setDefaultPlatform(config.getPlatform());
        properties.setAliyunOss(Collections.singletonList(config));
        FileStorageService storage =
                FileStorageServiceBuilder.create(properties).useDefault().build();
        try {
            FileInfo file = new FileInfo("", "docs/", "example.pdf").setPlatform(config.getPlatform());
            return URI.create(storage.generatePresignedUrl(file, new Date(System.currentTimeMillis() + 60_000)));
        } finally {
            storage.destroy();
        }
    }
}

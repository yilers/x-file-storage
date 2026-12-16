package io.github.yilers.x.file.storage.test.boot4;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.yilers.x.file.storage.core.FileStorageService;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.SpringBootVersion;

class SpringFileStorageBoot4Test {
    @TempDir
    Path storageDirectory;

    @Test
    void uploadsAndDownloadsFilesWithSpringBoot() throws Exception {
        assertEquals(
                System.getProperty("xfs.expected-boot-major", "4"),
                SpringBootVersion.getVersion().split("\\.")[0]);
        try (var application = SpringApplication.run(
                SpringFileStorageBoot4Application.class,
                "--server.port=0",
                "--xfs.example.storage-path=" + storageDirectory.toAbsolutePath() + "/")) {
            byte[] content = "Spring Boot 4 upload".getBytes(StandardCharsets.UTF_8);
            String port = application.getEnvironment().getRequiredProperty("local.server.port");
            URI base = URI.create("http://127.0.0.1:" + port);
            var http = HttpClient.newBuilder()
                    .version(HttpClient.Version.HTTP_1_1)
                    .connectTimeout(Duration.ofSeconds(10))
                    .build();

            assertHttpRoundTrip(http, base, "/upload", content);
            assertHttpRoundTrip(http, base, "/upload-request", content);

            var storage = application.getBean(FileStorageService.class);
            var stored = storage.of(content, "service.txt").upload();
            assertArrayEquals(content, storage.download(stored).bytes());
        }
    }

    private void assertHttpRoundTrip(HttpClient client, URI base, String route, byte[] content) throws Exception {
        String boundary = "test-boundary";
        String body = "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"sample.txt\"\r\n"
                + "Content-Type: text/plain\r\n\r\n"
                + new String(content, StandardCharsets.UTF_8) + "\r\n--" + boundary + "--\r\n";
        var uploadRequest = HttpRequest.newBuilder(base.resolve(route))
                .header("Content-Type", "multipart/form-data; boundary=\"" + boundary + "\"")
                .timeout(Duration.ofSeconds(30))
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        var uploaded = client.send(uploadRequest, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, uploaded.statusCode(), uploaded.body());

        var downloadRequest = HttpRequest.newBuilder(base.resolve(uploaded.body()))
                .timeout(Duration.ofSeconds(30))
                .build();
        var downloaded = client.send(downloadRequest, HttpResponse.BodyHandlers.ofByteArray());
        assertEquals(200, downloaded.statusCode());
        assertArrayEquals(content, downloaded.body());
    }
}

package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import cn.hutool.core.io.IoUtil;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.yilers.x.file.storage.core.FileStorageProperties.GoFastDfsConfig;
import io.github.yilers.x.file.storage.core.platform.GoFastDfsFileStorageClientFactory;
import io.github.yilers.x.file.storage.core.platform.GoFastDfsFileStorageClientFactory.GoFastDfsClient;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class GoFastDfsAuthTokenTest {
    @Test
    void sendsTokenForApiCallsAndDownloadsOnlyWhenConfigured() throws IOException {
        AtomicReference<String> receivedToken = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(
                "/group1/get_file_info",
                exchange -> respond(
                        exchange, receivedToken, "{\"status\":\"ok\",\"data\":{\"path\":\"/group1/test.txt\"}}"));
        server.createContext("/group1/test.txt", exchange -> respond(exchange, receivedToken, "test content"));
        server.start();
        try {
            String endpoint = "http://127.0.0.1:" + server.getAddress().getPort();
            GoFastDfsConfig config = new GoFastDfsConfig()
                    .setServer(endpoint)
                    .setGroup("group1")
                    .setTimeout(5000)
                    .setAuthToken("test-token");
            GoFastDfsClient configured = new GoFastDfsFileStorageClientFactory(config).getClient();
            assertEquals(
                    "/group1/test.txt", configured.getFile("test.txt").getData().getPath());
            assertEquals("test-token", receivedToken.getAndSet(null));
            try (InputStream download = configured.downloadFile("test.txt")) {
                assertEquals("test content", IoUtil.readUtf8(download));
            }
            assertEquals("test-token", receivedToken.get());

            GoFastDfsClient legacy = new GoFastDfsClient(endpoint, "group1", null, null, 5000);
            assertEquals(
                    "/group1/test.txt", legacy.getFile("test.txt").getData().getPath());
            assertNull(receivedToken.get());
        } finally {
            server.stop(0);
        }
    }

    private void respond(HttpExchange exchange, AtomicReference<String> receivedToken, String body) throws IOException {
        try {
            receivedToken.set(exchange.getRequestHeaders().getFirst("Auth-Token"));
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
        } finally {
            exchange.close();
        }
    }
}

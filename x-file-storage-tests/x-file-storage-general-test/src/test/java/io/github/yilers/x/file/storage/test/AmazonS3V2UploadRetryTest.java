package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import cn.hutool.core.io.IoUtil;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.yilers.x.file.storage.core.*;
import io.github.yilers.x.file.storage.core.platform.AmazonS3V2FileStorage;
import java.io.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.*;

/** 使用真实 SDK 和本地 HTTP 服务，在服务端读完整个 PUT 后触发一次重试。 */
class AmazonS3V2UploadRetryTest {
    private final List<byte[]> requests = Collections.synchronizedList(new ArrayList<>());
    private final ProgressListener progress = mock(ProgressListener.class);
    private FileStorageService service;
    private HttpServer server;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.start();
        FileStorageProperties.AmazonS3V2Config config = new FileStorageProperties.AmazonS3V2Config()
                .setAccessKey("test")
                .setSecretKey("test")
                .setRegion("us-east-1")
                .setBucketName("files")
                .setEndPoint("http://127.0.0.1:" + server.getAddress().getPort())
                .setPathStyleAccess(true)
                .setChunkedEncoding(false)
                .setRequestChecksumCalculation("WHEN_REQUIRED");
        config.setPlatform("s3");
        service = FileStorageServiceBuilder.create(new FileStorageProperties()
                        .setDefaultPlatform("s3")
                        .setAmazonS3V2(Collections.singletonList(config)))
                .useDefault()
                .build();
    }

    private void handle(HttpExchange exchange) throws IOException {
        try {
            byte[] data = IoUtil.readBytes(exchange.getRequestBody());
            String xml = "";
            int status = 200;
            if ("PUT".equals(exchange.getRequestMethod())) {
                requests.add(data);
                if (requests.size() == 1) {
                    status = 503;
                    xml = "<Error><Code>ServiceUnavailable</Code></Error>";
                } else {
                    exchange.getResponseHeaders().set("ETag", "etag");
                }
            } else if ("POST".equals(exchange.getRequestMethod())) {
                xml = exchange.getRequestURI().getQuery().contains("uploads")
                        ? "<InitiateMultipartUploadResult><UploadId>test</UploadId></InitiateMultipartUploadResult>"
                        : "<CompleteMultipartUploadResult><ETag>etag</ETag></CompleteMultipartUploadResult>";
            }
            byte[] response = xml.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, response.length == 0 ? -1 : response.length);
            if (response.length > 0) exchange.getResponseBody().write(response);
        } finally {
            exchange.close();
        }
    }

    @AfterEach
    void close() {
        try {
            if (service != null) service.destroy();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void ordinaryUploadRetriesWithIdenticalBytes() {
        byte[] data = new byte[200000];
        new Random(365).nextBytes(data);
        service.of(data, "file.bin", "application/octet-stream")
                .setProgressListener(progress)
                .upload();
        assertReplay(data);
    }

    @Test
    void manualPartOfUnknownSizeRetriesWithIdenticalBytes() {
        byte[] data = {4, 5, 6};
        FileInfo info = new FileInfo()
                .setPlatform("s3")
                .setBasePath("")
                .setPath("")
                .setFilename("file.bin")
                .setUploadId("test");
        assertEquals(
                (long) data.length,
                service.uploadPart(info, 1, new ByteArrayInputStream(data))
                        .setProgressListener(progress)
                        .upload()
                        .getPartSize());
        assertReplay(data);
    }

    private void assertReplay(byte[] expected) {
        assertEquals(2, requests.size());
        assertArrayEquals(expected, requests.get(0));
        assertArrayEquals(expected, requests.get(1));
        verify(progress).finish();
    }

    @Test
    void automaticPartsReportCumulativeProgressOncePerPart() {
        AmazonS3V2FileStorage storage = service.getFileStorage();
        storage.setMultipartThreshold(4);
        storage.setMultipartPartSize(4);
        byte[] data = {1, 2, 3, 4, 5, 6};
        service.of(data, "file.bin", "application/octet-stream")
                .setProgressListener(progress)
                .upload();
        assertEquals(3, requests.size());
        assertArrayEquals(Arrays.copyOf(data, 4), requests.get(0));
        assertArrayEquals(requests.get(0), requests.get(1));
        assertArrayEquals(new byte[] {5, 6}, requests.get(2));
        verify(progress).progress(4, 6L);
        verify(progress).progress(6, 6L);
        verify(progress).finish();
    }
}

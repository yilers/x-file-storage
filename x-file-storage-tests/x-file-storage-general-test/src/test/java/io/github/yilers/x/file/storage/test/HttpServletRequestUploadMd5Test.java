package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import cn.hutool.crypto.digest.DigestUtil;
import io.github.yilers.x.file.storage.core.FileInfo;
import io.github.yilers.x.file.storage.core.FileStorageProperties;
import io.github.yilers.x.file.storage.core.FileStorageProperties.LocalPlusConfig;
import io.github.yilers.x.file.storage.core.FileStorageService;
import io.github.yilers.x.file.storage.core.FileStorageServiceBuilder;
import io.github.yilers.x.file.storage.core.file.MultipartFormDataReader;
import io.github.yilers.x.file.storage.spring.file.MultipartFileWrapperAdapter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Collections;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockPart;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.multipart.support.StandardServletMultipartResolver;

class HttpServletRequestUploadMd5Test {
    @TempDir
    Path storageDirectory;

    private FileStorageService service;

    @BeforeEach
    void setUp() {
        LocalPlusConfig config = new LocalPlusConfig().setStoragePath(storageDirectory + "/");
        config.setPlatform("local");
        FileStorageProperties properties = new FileStorageProperties();
        properties.setLocalPlus(Collections.singletonList(config));
        service = new FileStorageServiceBuilder(properties)
                .useDefault()
                .addFileWrapperAdapter(new MultipartFileWrapperAdapter())
                .build();
    }

    @Test
    void uploadsTheSameBytesAsMultipartFileRegardlessOfBoundary() throws IOException {
        byte[] content = "hello world\r\n".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile("file", "test.bin", "application/octet-stream", content);
        assertUploadMatchesContent(file, content);
        assertUploadMatchesContent(request(content, "first-boundary"), content);
        assertUploadMatchesContent(request(content, "second-boundary"), content);
    }

    @Test
    void preservesTheStoredMultipartFileAfterServletCleanup(@TempDir Path uploadDirectory) throws IOException {
        byte[] content = "hello world\r\n".getBytes(StandardCharsets.UTF_8);
        Path temporaryFile = Files.write(uploadDirectory.resolve("upload.tmp"), content);
        MockPart part = new MockPart("file", "test.bin", content) {
            private Path backingFile = temporaryFile;

            @Override
            public InputStream getInputStream() throws IOException {
                return Files.newInputStream(backingFile);
            }

            @Override
            public void write(String destination) throws IOException {
                // 模拟 Jetty 移动 Part 后更新底层文件路径。
                backingFile = Files.move(backingFile, Paths.get(destination), StandardCopyOption.REPLACE_EXISTING);
            }

            @Override
            public void delete() throws IOException {
                Files.delete(backingFile);
            }
        };
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContentType("multipart/form-data");
        request.addPart(part);
        StandardServletMultipartResolver resolver = new StandardServletMultipartResolver();
        MultipartHttpServletRequest multipart = resolver.resolveMultipart(request);

        FileInfo uploaded = service.of(multipart.getFile("file")).upload();
        Path storedFile = storageDirectory.resolve(uploaded.getFilename());
        assertArrayEquals(content, Files.readAllBytes(storedFile));

        resolver.cleanupMultipart(multipart);

        assertFalse(Files.exists(temporaryFile));
        assertArrayEquals(content, Files.readAllBytes(storedFile));
    }

    @Test
    void uploadsWithQuotedBoundaryParameters() throws IOException {
        byte[] content = "hello world\r\n".getBytes(StandardCharsets.UTF_8);

        MockHttpServletRequest quoted = request(content, "test-boundary");
        quoted.setContentType("multipart/form-data; boundary=\"test-boundary\"");
        assertUploadMatchesContent(quoted, content);

        MockHttpServletRequest withOtherParameters = request(content, "test boundary:42");
        withOtherParameters.setContentType("multipart/form-data; charset=UTF-8; BOUNDARY = \"test boundary:42\"");
        assertUploadMatchesContent(withOtherParameters, content);
    }

    @Test
    void stripsTheSeparatorWhenItsCrLfSpansTwoBuffers() throws IOException {
        byte[] content = new byte[MultipartFormDataReader.BUFFER_LENGTH - 1];
        Arrays.fill(content, (byte) 'a');
        assertUploadMatchesContent(request(content, "test-boundary"), content);
    }

    @Test
    void keepsBoundaryLikeBytesThatStartABufferInTheMiddleOfAFileLine() throws IOException {
        String boundary = "test-boundary";
        byte[] suffix = ("--" + boundary + "--\r\nmore content").getBytes(StandardCharsets.UTF_8);
        byte[] content = new byte[MultipartFormDataReader.BUFFER_LENGTH + suffix.length];
        Arrays.fill(content, 0, MultipartFormDataReader.BUFFER_LENGTH, (byte) 'a');
        System.arraycopy(suffix, 0, content, MultipartFormDataReader.BUFFER_LENGTH, suffix.length);
        assertUploadMatchesContent(request(content, boundary), content);
    }

    private void assertUploadMatchesContent(Object source, byte[] content) throws IOException {
        FileInfo result = service.of(source).setHashCalculatorMd5().upload();
        assertNotNull(result);
        assertEquals(content.length, result.getSize().longValue());
        assertEquals(DigestUtil.md5Hex(content), result.getHashInfo().getMd5());
        assertArrayEquals(content, Files.readAllBytes(storageDirectory.resolve(result.getFilename())));
    }

    private MockHttpServletRequest request(byte[] content, String boundary) throws IOException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContentType("multipart/form-data; boundary=" + boundary);
        request.setCharacterEncoding("UTF-8");
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        String header = "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"file\"; filename=\"test.bin\"\r\n"
                + "Content-Type: application/octet-stream\r\n\r\n";
        body.write(header.getBytes(StandardCharsets.UTF_8));
        body.write(content);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        request.setContent(body.toByteArray());
        return request;
    }
}

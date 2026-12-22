package io.github.yilers.x.file.storage.core.platform;

import cn.hutool.core.io.IoUtil;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import software.amazon.awssdk.core.sync.RequestBody;

/** 为同步 S3 上传保存可重复打开的请求体。每次 SDK 重试均从头读取，原始流只消费一次。 */
final class S3UploadBody implements AutoCloseable {
    private static final int MEMORY_LIMIT = 1024 * 1024;
    final RequestBody requestBody;
    private final Path temporaryFile;

    private S3UploadBody(RequestBody requestBody, Path temporaryFile) {
        this.requestBody = requestBody;
        this.temporaryFile = temporaryFile;
    }

    /** 已知的小请求使用内存。大请求和未知大小的分片使用临时文件，限制并发上传的堆占用。 */
    static S3UploadBody read(InputStream source, Long size) throws IOException {
        if (size != null && size < 0) throw new IOException("上传长度不能为负数");
        if (size != null && size <= MEMORY_LIMIT) {
            byte[] data = new byte[size.intValue()];
            new DataInputStream(source).readFully(data);
            if (source.read() != -1) throw new IOException("实际上传长度超过声明长度");
            return new S3UploadBody(RequestBody.fromBytes(data), null);
        }
        Path path = Files.createTempFile("xfs-s3-", ".upload");
        try {
            long copied;
            try (OutputStream out = Files.newOutputStream(path)) {
                copied = IoUtil.copy(source, out);
            }
            if (size != null && copied != size) throw new IOException("实际上传长度与声明长度不符");
            return new S3UploadBody(RequestBody.fromFile(path), path);
        } catch (IOException | RuntimeException | Error e) {
            try {
                Files.deleteIfExists(path);
            } catch (IOException cleanup) {
                e.addSuppressed(cleanup);
            }
            throw e;
        }
    }

    @Override
    public void close() throws IOException {
        if (temporaryFile != null) Files.deleteIfExists(temporaryFile);
    }
}

package io.github.yilers.x.file.storage.core;

import io.github.yilers.x.file.storage.core.exception.FileStorageRuntimeException;
import lombok.Getter;

/** 原文件的字节闭区间。下标从零开始，解析时以 FileInfo 中的文件大小为准。 */
@Getter
public final class DownloadRange {
    /** 首字节下标。 */
    private final long start;
    /** 末字节下标，包含该字节。 */
    private final long end;

    DownloadRange(Long size, long start, long end) {
        if (size == null || size < 0) throw new FileStorageRuntimeException("范围下载需要有效的原文件大小");
        if (start < 0 || start >= size || end < start) throw new IllegalArgumentException("下载范围无效或超出文件大小");
        this.start = start;
        this.end = Math.min(end, size - 1);
    }

    /** 返回本次读取的字节数。 */
    public long getLength() {
        return end - start + 1;
    }

    /** 返回单段 HTTP Range 请求头的值。 */
    public String toHttpRange() {
        return "bytes=" + start + "-" + end;
    }

    /** 拒绝忽略范围请求或返回错误长度的存储服务。 */
    public void checkLength(Long length) {
        if (length == null || length != getLength()) throw new FileStorageRuntimeException("存储服务返回的长度与下载范围不符");
    }
}

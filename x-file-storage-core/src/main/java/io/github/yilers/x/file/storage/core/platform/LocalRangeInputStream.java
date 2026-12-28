package io.github.yilers.x.file.storage.core.platform;

import io.github.yilers.x.file.storage.core.DownloadRange;
import java.io.*;

/** 本地文件直接定位起点，限制回调最多读取区间内的字节。 */
final class LocalRangeInputStream extends InputStream {
    private final FileInputStream source;
    private long remaining;

    LocalRangeInputStream(FileInputStream source, DownloadRange range) throws IOException {
        this.source = source;
        if (source.getChannel().size() <= range.getEnd()) throw new EOFException("文件长度已发生变化");
        source.getChannel().position(range.getStart());
        remaining = range.getLength();
    }

    @Override
    public int read() throws IOException {
        if (remaining == 0) return -1;
        int value = source.read();
        if (value == -1) throw new EOFException("文件在下载过程中被截断");
        remaining--;
        return value;
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        if (length == 0) return 0;
        if (remaining == 0) return -1;
        int count = source.read(buffer, offset, (int) Math.min(remaining, length));
        if (count < 0) throw new EOFException("文件在下载过程中被截断");
        remaining -= count;
        return count;
    }

    @Override
    public int available() throws IOException {
        return (int) Math.min(remaining, source.available());
    }
}

package io.github.yilers.x.file.storage.core.aspect;

import io.github.yilers.x.file.storage.core.DownloadRange;
import io.github.yilers.x.file.storage.core.FileInfo;
import io.github.yilers.x.file.storage.core.platform.FileStorage;
import java.io.InputStream;
import java.util.Iterator;
import java.util.function.Consumer;
import lombok.Getter;
import lombok.Setter;

/**
 * 下载的切面调用链
 */
@Getter
@Setter
public class DownloadAspectChain {

    /** 本次原文件读取区间，完整下载时为空。 */
    private final DownloadRange range;

    private DownloadAspectChainCallback callback;
    private Iterator<FileStorageAspect> aspectIterator;

    public DownloadAspectChain(Iterable<FileStorageAspect> aspects, DownloadAspectChainCallback callback) {
        this(aspects, callback, null);
    }

    /** 保留下载切面，并将本次字节区间传给切面。 */
    public DownloadAspectChain(
            Iterable<FileStorageAspect> aspects, DownloadAspectChainCallback callback, DownloadRange range) {
        this.range = range;
        this.aspectIterator = aspects.iterator();
        this.callback = callback;
    }

    /**
     * 调用下一个切面
     */
    public void next(FileInfo fileInfo, FileStorage fileStorage, Consumer<InputStream> consumer) {
        if (aspectIterator.hasNext()) { // 还有下一个
            aspectIterator.next().downloadAround(this, fileInfo, fileStorage, consumer);
        } else {
            callback.run(fileInfo, fileStorage, consumer);
        }
    }
}

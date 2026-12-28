package io.github.yilers.x.file.storage.core;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.io.IoUtil;
import io.github.yilers.x.file.storage.core.aspect.DownloadAspectChain;
import io.github.yilers.x.file.storage.core.aspect.DownloadThAspectChain;
import io.github.yilers.x.file.storage.core.aspect.FileStorageAspect;
import io.github.yilers.x.file.storage.core.exception.FileStorageRuntimeException;
import io.github.yilers.x.file.storage.core.hash.HashCalculator;
import io.github.yilers.x.file.storage.core.hash.HashCalculatorManager;
import io.github.yilers.x.file.storage.core.hash.HashCalculatorSetter;
import io.github.yilers.x.file.storage.core.platform.FileStorage;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.function.Consumer;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

/**
 * 下载器
 */
public class Downloader implements ProgressListenerSetter<Downloader>, HashCalculatorSetter<Downloader> {
    /**
     * 下载目标：文件
     */
    public static final int TARGET_FILE = 1;
    /**
     * 下载目标：缩略图文件
     */
    public static final int TARGET_TH_FILE = 2;

    /** 原文件下载范围，留空读取整个文件。 */
    @Getter
    private DownloadRange range;

    /** 设置原文件的字节闭区间，末端超过文件时自动裁剪。 */
    public Downloader setRange(long start, long end) {
        if (target != TARGET_FILE || !fileStorage.isSupportRangeDownload()) {
            throw new FileStorageRuntimeException("当前下载目标不支持范围读取：" + fileStorage.getPlatform());
        }
        range = new DownloadRange(fileInfo.getSize(), start, end);
        return this;
    }

    /** 从指定字节一直读到文件末尾。 */
    public Downloader setRange(long start) {
        return setRange(start, Long.MAX_VALUE);
    }

    /** 读取末尾指定数量的字节，超过文件长度时读取整个文件。 */
    public Downloader setSuffixLength(long length) {
        if (length <= 0) throw new IllegalArgumentException("末尾字节数必须为正数");
        Long size = fileInfo.getSize();
        if (size == null || size < 0) throw new FileStorageRuntimeException("范围下载需要有效的原文件大小");
        return setRange(Math.max(0L, size - length));
    }

    private final FileStorage fileStorage;
    private final List<FileStorageAspect> aspectList;
    private final FileInfo fileInfo;
    private final Integer target;

    @Setter
    @Accessors(chain = true)
    private ProgressListener progressListener;
    /**
     * 哈希计算器管理器
     */
    @Getter
    @Setter
    @Accessors(chain = true)
    private HashCalculatorManager hashCalculatorManager = new HashCalculatorManager();

    /**
     * 构造下载器
     *
     * @param target 下载目标：{@link Downloader#TARGET_FILE}下载文件，{@link Downloader#TARGET_TH_FILE}下载缩略图文件
     */
    public Downloader(FileInfo fileInfo, List<FileStorageAspect> aspectList, FileStorage fileStorage, Integer target) {
        this.fileStorage = fileStorage;
        this.aspectList = aspectList;
        this.fileInfo = fileInfo;
        this.target = target;
    }

    /**
     * 添加一个哈希计算器
     * @param hashCalculator 哈希计算器
     */
    @Override
    public Downloader setHashCalculator(HashCalculator hashCalculator) {
        hashCalculatorManager.setHashCalculator(hashCalculator);
        return this;
    }

    /**
     * 设置哈希计算器管理器（如果条件为 true）
     * @param flag 条件
     * @param hashCalculatorManager 哈希计算器管理器
     */
    public Downloader setHashCalculatorManager(boolean flag, HashCalculatorManager hashCalculatorManager) {
        if (flag) setHashCalculatorManager(hashCalculatorManager);
        return this;
    }

    /**
     * 获取 InputStream ，在此方法结束后会自动关闭 InputStream
     */
    public void inputStream(Consumer<InputStream> consumer) {
        if (target == TARGET_FILE) { // 下载文件
            DownloadRange requested = range;
            new DownloadAspectChain(
                            aspectList,
                            (info, storage, callback) -> {
                                if (requested == null) storage.download(info, callback);
                                else storage.downloadRange(info, requested, callback);
                            },
                            requested)
                    .next(
                            fileInfo,
                            fileStorage,
                            in -> consumer.accept(new InputStreamPlus(
                                    in,
                                    progressListener,
                                    requested == null ? fileInfo.getSize() : Long.valueOf(requested.getLength()),
                                    hashCalculatorManager)));
        } else if (target == TARGET_TH_FILE) { // 下载缩略图文件
            new DownloadThAspectChain(
                            aspectList,
                            (_fileInfo, _fileStorage, _consumer) -> _fileStorage.downloadTh(_fileInfo, _consumer))
                    .next(
                            fileInfo,
                            fileStorage,
                            in -> consumer.accept(new InputStreamPlus(
                                    in, progressListener, fileInfo.getThSize(), hashCalculatorManager)));
        } else {
            throw new FileStorageRuntimeException("没找到对应的下载目标，请设置 target 参数！");
        }
    }

    /**
     * 下载 byte 数组
     */
    public byte[] bytes() {
        byte[][] bytes = new byte[1][];
        inputStream(in -> bytes[0] = IoUtil.readBytes(in));
        return bytes[0];
    }

    /**
     * 下载到指定文件
     */
    public void file(File file) {
        inputStream(in -> FileUtil.writeFromStream(in, file));
    }

    /**
     * 下载到指定文件
     */
    public void file(String filename) {
        inputStream(in -> FileUtil.writeFromStream(in, filename));
    }

    /**
     * 下载到指定输出流
     */
    public void outputStream(OutputStream out) {
        inputStream(in -> IoUtil.copy(in, out));
    }
}

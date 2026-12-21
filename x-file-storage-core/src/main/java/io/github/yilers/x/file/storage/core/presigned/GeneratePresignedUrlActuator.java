package io.github.yilers.x.file.storage.core.presigned;

import io.github.yilers.x.file.storage.core.FileStorageService;
import io.github.yilers.x.file.storage.core.aspect.FileStorageAspect;
import io.github.yilers.x.file.storage.core.aspect.GeneratePresignedUrlAspectChain;
import io.github.yilers.x.file.storage.core.exception.Check;
import io.github.yilers.x.file.storage.core.exception.FileStorageRuntimeException;
import io.github.yilers.x.file.storage.core.platform.FileStorage;
import java.util.HashMap;
import java.util.List;

/**
 * 生成预签名 URL 执行器
 */
public class GeneratePresignedUrlActuator {
    private final FileStorageService fileStorageService;
    private final GeneratePresignedUrlPretreatment pre;

    public GeneratePresignedUrlActuator(GeneratePresignedUrlPretreatment pre) {
        this.pre = pre;
        this.fileStorageService = pre.getFileStorageService();
    }

    /**
     * 执行生成预签名 URL
     */
    public GeneratePresignedUrlResult execute() {
        Check.generatePresignedUrl(pre);
        return generate(
                fileStorageService.getFileStorageVerify(pre.getPlatform()), fileStorageService.getAspectList(), false);
    }

    /**
     * 执行生成预签名 URL
     */
    public GeneratePresignedUrlResult execute(FileStorage fileStorage, List<FileStorageAspect> aspectList) {
        Check.generatePresignedUrl(pre);
        return generate(fileStorage, aspectList, false);
    }

    /** 兼容原文件及缩略图快捷下载方法约定的空结果。 */
    public String executeDownload() {
        Check.generatePresignedUrl(pre);
        GeneratePresignedUrlResult result = generate(
                fileStorageService.getFileStorageVerify(pre.getPlatform()), fileStorageService.getAspectList(), true);
        return result == null ? null : result.getUrl();
    }

    private GeneratePresignedUrlResult generate(
            FileStorage storage, List<FileStorageAspect> aspects, boolean nullable) {
        GeneratePresignedUrlResult result = new GeneratePresignedUrlAspectChain(aspects, (request, target) -> {
                    GeneratePresignedUrlResult signed = target.generatePresignedUrl(request);
                    return checkResult(signed, target, nullable);
                })
                .next(pre, storage);
        // 自定义切面也可以直接返回签名结果，不能只校验适配器。
        return checkResult(result, storage, nullable);
    }

    private GeneratePresignedUrlResult checkResult(
            GeneratePresignedUrlResult result, FileStorage storage, boolean nullable) {
        if (result == null || result.getUrl() == null || result.getUrl().trim().isEmpty()) {
            if (nullable) return null;
            throw new FileStorageRuntimeException("平台 " + storage.getPlatform()
                    + (storage.isSupportPresignedUrl() ? " 未返回有效的预签名 URL" : " 不支持预签名 URL"));
        }
        if (result.getHeaders() == null) result.setHeaders(new HashMap<>());
        return result;
    }
}

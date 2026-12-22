package io.github.yilers.x.file.storage.core.aspect;

import io.github.yilers.x.file.storage.core.platform.FileStorage;
import io.github.yilers.x.file.storage.core.presigned.PresignedUrlSupportInfo;
import java.util.Iterator;
import lombok.Getter;
import lombok.Setter;

/**
 * 查询预签名能力 的切面调用链
 */
@Getter
@Setter
public class GetPresignedUrlSupportInfoAspectChain {

    private GetPresignedUrlSupportInfoAspectChainCallback callback;
    private Iterator<FileStorageAspect> aspectIterator;

    /** 使用服务的切面顺序和适配器回调创建调用链。 */
    public GetPresignedUrlSupportInfoAspectChain(
            Iterable<FileStorageAspect> aspects, GetPresignedUrlSupportInfoAspectChainCallback callback) {
        this.aspectIterator = aspects.iterator();
        this.callback = callback;
    }

    /**
     * 调用下一个切面
     */
    public PresignedUrlSupportInfo next(FileStorage fileStorage) {
        if (aspectIterator.hasNext()) { // 还有下一个
            return aspectIterator.next().getPresignedUrlSupportInfoAround(this, fileStorage);
        } else {
            return callback.run(fileStorage);
        }
    }
}

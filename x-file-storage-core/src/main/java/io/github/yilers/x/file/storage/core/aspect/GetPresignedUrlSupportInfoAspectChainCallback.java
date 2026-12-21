package io.github.yilers.x.file.storage.core.aspect;

import io.github.yilers.x.file.storage.core.platform.FileStorage;
import io.github.yilers.x.file.storage.core.presigned.PresignedUrlSupportInfo;

/**
 * 查询预签名能力 切面调用链结束回调
 */
public interface GetPresignedUrlSupportInfoAspectChainCallback {
    /** 返回存储平台声明的能力。 */
    PresignedUrlSupportInfo run(FileStorage fileStorage);
}

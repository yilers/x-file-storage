package io.github.yilers.x.file.storage.core.aspect;

import io.github.yilers.x.file.storage.core.platform.FileStorage;
import io.github.yilers.x.file.storage.core.upload.MultipartUploadSupportInfo;

/**
 * 是否支持手动分片上传的切面调用链结束回调
 */
public interface IsSupportMultipartUploadChainCallback {
    MultipartUploadSupportInfo run(FileStorage fileStorage);
}

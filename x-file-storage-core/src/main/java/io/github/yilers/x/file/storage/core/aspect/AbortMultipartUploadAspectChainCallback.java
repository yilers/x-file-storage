package io.github.yilers.x.file.storage.core.aspect;

import io.github.yilers.x.file.storage.core.FileInfo;
import io.github.yilers.x.file.storage.core.platform.FileStorage;
import io.github.yilers.x.file.storage.core.recorder.FileRecorder;
import io.github.yilers.x.file.storage.core.upload.AbortMultipartUploadPretreatment;

/**
 * 手动分片上传-取消切面调用链结束回调
 */
public interface AbortMultipartUploadAspectChainCallback {
    FileInfo run(AbortMultipartUploadPretreatment pre, FileStorage fileStorage, FileRecorder fileRecorder);
}

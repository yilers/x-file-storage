package io.github.yilers.x.file.storage.core.aspect;

import io.github.yilers.x.file.storage.core.FileInfo;
import io.github.yilers.x.file.storage.core.copy.CopyPretreatment;
import io.github.yilers.x.file.storage.core.platform.FileStorage;
import io.github.yilers.x.file.storage.core.recorder.FileRecorder;

/**
 * 同存储平台复制切面调用链结束回调
 */
public interface SameCopyAspectChainCallback {
    FileInfo run(
            FileInfo srcFileInfo,
            FileInfo destFileInfo,
            CopyPretreatment pre,
            FileStorage fileStorage,
            FileRecorder fileRecorder);
}

package io.github.yilers.x.file.storage.core.aspect;

import io.github.yilers.x.file.storage.core.get.GetFilePretreatment;
import io.github.yilers.x.file.storage.core.get.RemoteFileInfo;
import io.github.yilers.x.file.storage.core.platform.FileStorage;

/**
 * 获取文件切面调用链结束回调
 */
public interface GetFileAspectChainCallback {
    RemoteFileInfo run(GetFilePretreatment pre, FileStorage fileStorage);
}

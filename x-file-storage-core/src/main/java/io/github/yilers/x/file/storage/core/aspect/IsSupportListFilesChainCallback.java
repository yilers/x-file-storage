package io.github.yilers.x.file.storage.core.aspect;

import io.github.yilers.x.file.storage.core.get.ListFilesSupportInfo;
import io.github.yilers.x.file.storage.core.platform.FileStorage;

/**
 * 是否支持手动分片上传的切面调用链结束回调
 */
public interface IsSupportListFilesChainCallback {
    ListFilesSupportInfo run(FileStorage fileStorage);
}

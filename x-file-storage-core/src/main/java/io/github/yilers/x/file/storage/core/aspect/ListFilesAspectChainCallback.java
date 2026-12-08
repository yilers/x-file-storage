package io.github.yilers.x.file.storage.core.aspect;

import io.github.yilers.x.file.storage.core.get.ListFilesPretreatment;
import io.github.yilers.x.file.storage.core.get.ListFilesResult;
import io.github.yilers.x.file.storage.core.platform.FileStorage;

/**
 * 列举文件切面调用链结束回调
 */
public interface ListFilesAspectChainCallback {
    ListFilesResult run(ListFilesPretreatment pre, FileStorage fileStorage);
}

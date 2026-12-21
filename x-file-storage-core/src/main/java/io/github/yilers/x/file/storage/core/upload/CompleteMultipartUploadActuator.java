package io.github.yilers.x.file.storage.core.upload;

import cn.hutool.core.io.IoUtil;
import cn.hutool.core.util.StrUtil;
import io.github.yilers.x.file.storage.core.Downloader;
import io.github.yilers.x.file.storage.core.FileInfo;
import io.github.yilers.x.file.storage.core.FileStorageService;
import io.github.yilers.x.file.storage.core.aspect.CompleteMultipartUploadAspectChain;
import io.github.yilers.x.file.storage.core.aspect.FileStorageAspect;
import io.github.yilers.x.file.storage.core.constant.Constant;
import io.github.yilers.x.file.storage.core.exception.Check;
import io.github.yilers.x.file.storage.core.exception.FileStorageRuntimeException;
import io.github.yilers.x.file.storage.core.platform.FileStorage;
import io.github.yilers.x.file.storage.core.recorder.FileRecorder;
import io.github.yilers.x.file.storage.core.tika.ContentTypeDetect;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 手动分片上传-完成执行器
 */
public class CompleteMultipartUploadActuator {
    private final FileStorageService fileStorageService;
    private final CompleteMultipartUploadPretreatment pre;

    public CompleteMultipartUploadActuator(CompleteMultipartUploadPretreatment pre) {
        this.pre = pre;
        this.fileStorageService = pre.getFileStorageService();
    }

    /**
     * 执行完成
     */
    public FileInfo execute() {
        FileInfo fileInfo = pre.getFileInfo();
        Check.completeMultipartUpload(fileInfo);
        FileStorage fileStorage = fileStorageService.getFileStorageVerify(fileInfo.getPlatform());
        CopyOnWriteArrayList<FileStorageAspect> aspectList = fileStorageService.getAspectList();
        FileRecorder fileRecorder = fileStorageService.getFileRecorder();
        ContentTypeDetect contentTypeDetect = fileStorageService.getContentTypeDetect();

        // 处理切面
        return new CompleteMultipartUploadAspectChain(
                        aspectList, (_pre, _fileStorage, _fileRecorder, _contentTypeDetect) -> {
                            FileInfo _fileInfo = _pre.getFileInfo();
                            MultipartUploadSupportInfo supportInfo =
                                    fileStorageService.isSupportMultipartUpload(_fileStorage);

                            // 如果未传入分片信息，则获取全部分片
                            if (_pre.getPartInfoList() == null && supportInfo.getIsSupportListParts()) {
                                FilePartInfoList partInfoList =
                                        fileStorageService.listParts(_fileInfo).listParts(_fileStorage, aspectList);
                                if (Boolean.TRUE.equals(partInfoList.getIsTruncated()))
                                    throw new FileStorageRuntimeException("远程分片列表尚未列举完整，无法自动合并");
                                _pre.setPartInfoList(partInfoList.getList());
                            }

                            _fileStorage.completeMultipartUpload(_pre);
                            // 合并失败时保留任务原状态，便于继续上传或重试。
                            _fileInfo.setUploadStatus(Constant.FileInfoUploadStatus.COMPLETE);
                            if (_fileInfo.getSize() == null) {
                                _fileInfo.setSize(sumPartSizes(_pre.getPartInfoList()));
                            }
                            _fileRecorder.update(_fileInfo);
                            _fileRecorder.deleteFilePartByUploadId(_fileInfo.getUploadId());

                            // 文件上传完成，识别文件 ContentType
                            if (StrUtil.isBlank(_fileInfo.getContentType())) {
                                try {
                                    new Downloader(_fileInfo, aspectList, _fileStorage, Downloader.TARGET_FILE)
                                            .inputStream(in -> {
                                                try {
                                                    _fileInfo.setContentType(_contentTypeDetect.detect(
                                                            in, _fileInfo.getOriginalFilename()));
                                                } catch (IOException e) {
                                                    throw new RuntimeException(e);
                                                } finally {
                                                    // 静默关闭流，防止关闭时的异常覆盖识别结果。
                                                    IoUtil.close(in);
                                                }
                                            });
                                    _fileRecorder.update(_fileInfo);
                                } catch (Exception ignored) {
                                }
                            }
                            return _fileInfo;
                        })
                .next(pre, fileStorage, fileRecorder, contentTypeDetect);
    }

    private static Long sumPartSizes(List<FilePartInfo> parts) {
        if (parts == null || parts.isEmpty()) return null;
        long total = 0;
        for (FilePartInfo part : parts) {
            Long size = part == null ? null : part.getPartSize();
            if (size == null || size < 0 || size > Long.MAX_VALUE - total) return null;
            total += size;
        }
        return total;
    }
}

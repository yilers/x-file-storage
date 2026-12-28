package io.github.yilers.x.file.storage.core.upload;

import io.github.yilers.x.file.storage.core.FileStorageService;
import io.github.yilers.x.file.storage.core.aspect.FileStorageAspect;
import io.github.yilers.x.file.storage.core.aspect.ListPartsAspectChain;
import io.github.yilers.x.file.storage.core.exception.Check;
import io.github.yilers.x.file.storage.core.exception.FileStorageRuntimeException;
import io.github.yilers.x.file.storage.core.platform.FileStorage;
import java.util.ArrayList;
import java.util.List;

/**
 * 手动分片上传-列举已上传的分片执行器
 */
public class ListPartsActuator {
    /** 未声明分页限制时采用常用的对象存储分页大小。 */
    private static final int DEFAULT_PAGE_SIZE = 1000;

    private final FileStorageService fileStorageService;
    private final ListPartsPretreatment pre;

    public ListPartsActuator(ListPartsPretreatment pre) {
        this.pre = pre;
        this.fileStorageService = pre.getFileStorageService();
    }

    /**
     * 执行列举已上传的分片
     */
    public FilePartInfoList execute() {
        return execute(
                fileStorageService.getFileStorageVerify(pre.getFileInfo().getPlatform()),
                fileStorageService.getAspectList());
    }

    /**
     * 执行列举已上传的分片
     */
    public FilePartInfoList execute(FileStorage fileStorage, List<FileStorageAspect> aspectList) {
        return execute(fileStorage, aspectList, false);
    }

    /** 完整查询由原有切面包围，切面返回的清单也必须完整。 */
    FilePartInfoList executeAll() {
        Check.listParts(pre.getFileInfo());
        FilePartInfoList result = execute(
                fileStorageService.getFileStorageVerify(pre.getFileInfo().getPlatform()),
                fileStorageService.getAspectList(),
                true);
        if (result == null || result.getList() == null || !Boolean.FALSE.equals(result.getIsTruncated())) {
            throw new FileStorageRuntimeException("平台未返回完整分片清单");
        }
        return result;
    }

    private FilePartInfoList execute(FileStorage fileStorage, List<FileStorageAspect> aspectList, boolean all) {
        Check.listParts(pre.getFileInfo());
        return new ListPartsAspectChain(aspectList, (_pre, _fileStorage) -> {
                    MultipartUploadSupportInfo supportInfo = fileStorageService.isSupportMultipartUpload(_fileStorage);

                    // 获取对应存储平台每次获取的最大分片数，对象存储一般是 1000
                    Integer supportMaxParts = supportInfo.getListPartsSupportMaxParts();

                    // 如果要返回的最大分片数量为 null 或小于等于支持的最大分片数量，则直接调用，否则分多次调用后拼接成一个结果
                    if (all) {
                        if (!Boolean.TRUE.equals(supportInfo.getIsSupportListParts())) {
                            throw new FileStorageRuntimeException("当前平台不支持列举已上传分片");
                        }
                        if (supportMaxParts == null) supportMaxParts = DEFAULT_PAGE_SIZE;
                        if (supportMaxParts <= 0) throw new FileStorageRuntimeException("分片分页上限无效");
                    }
                    if (!all && (supportMaxParts == null || _pre.getMaxParts() <= supportMaxParts)) {
                        return _fileStorage.listParts(_pre);
                    } else {
                        FilePartInfoList list = new FilePartInfoList();
                        list.setFileInfo(_pre.getFileInfo());
                        list.setList(new ArrayList<>());
                        list.setMaxParts(_pre.getMaxParts());
                        list.setPartNumberMarker(_pre.getPartNumberMarker());

                        Integer residuePartNum = _pre.getMaxParts();
                        Integer partNumberMarker = _pre.getPartNumberMarker();
                        while (true) {
                            ListPartsPretreatment tempPre = new ListPartsPretreatment(_pre);
                            tempPre.setMaxParts(residuePartNum <= supportMaxParts ? residuePartNum : supportMaxParts);
                            tempPre.setPartNumberMarker(partNumberMarker);
                            FilePartInfoList tempList = _fileStorage.listParts(tempPre);
                            if (all
                                    && (tempList == null
                                            || tempList.getList() == null
                                            || tempList.getIsTruncated() == null)) {
                                throw new FileStorageRuntimeException("分片响应缺少列表或截断标识");
                            }
                            list.getList().addAll(tempList.getList());
                            // 服务端可能少返回分片。按实际条数扣减，防止把部分清单当作完整结果。
                            residuePartNum -= tempList.getList().size();
                            Integer next = tempList.getNextPartNumberMarker();
                            if (residuePartNum <= 0 || !Boolean.TRUE.equals(tempList.getIsTruncated())) {
                                list.setNextPartNumberMarker(tempList.getNextPartNumberMarker());
                                list.setIsTruncated(tempList.getIsTruncated());
                                break;
                            }
                            if (next == null || (partNumberMarker != null && next <= partNumberMarker))
                                throw new FileStorageRuntimeException("分片列表已截断，但平台未返回有效的下一页标记");
                            partNumberMarker = next;
                        }
                        return list;
                    }
                })
                .next(pre, fileStorage);
    }
}

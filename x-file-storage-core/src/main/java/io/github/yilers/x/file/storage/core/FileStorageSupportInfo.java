package io.github.yilers.x.file.storage.core;

import io.github.yilers.x.file.storage.core.get.ListFilesSupportInfo;
import io.github.yilers.x.file.storage.core.presigned.PresignedUrlSupportInfo;
import io.github.yilers.x.file.storage.core.upload.MultipartUploadSupportInfo;
import lombok.Value;

/** 一次查询得到的平台能力快照。实际操作仍受服务端配置和账号权限限制。 */
@Value
public class FileStorageSupportInfo {
    /** 已注册的平台标识。 */
    String platform;
    /** 原文件范围下载。 */
    boolean rangeDownload;
    /** 文件访问控制。 */
    boolean acl;
    /** 自定义元数据。 */
    boolean metadata;
    /** 平台内复制。 */
    boolean sameCopy;
    /** 平台内移动。 */
    boolean sameMove;
    /** 旧版预签名总开关，兼容没有细分声明的自定义适配器。 */
    boolean presignedUrl;
    /** 按请求类型细分的预签名能力。 */
    PresignedUrlSupportInfo presignedUrlSupportInfo;
    /** 手动分片上传及列举限制。 */
    MultipartUploadSupportInfo multipartUpload;
    /** 目录列举能力。 */
    ListFilesSupportInfo listFiles;
}

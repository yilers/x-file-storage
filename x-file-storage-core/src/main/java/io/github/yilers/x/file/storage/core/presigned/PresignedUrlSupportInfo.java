package io.github.yilers.x.file.storage.core.presigned;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 适配器明确声明的预签名能力。未声明的能力默认为 false，实际访问还受凭证、桶策略和服务端配置限制。
 * 每次查询返回独立对象，便于切面按需调整。
 */
@Data
@Accessors(chain = true)
public class PresignedUrlSupportInfo {
    /** 是否支持下载对象（GET）。 */
    private Boolean isSupportDownload = false;
    /** 是否支持直接上传完整对象（PUT）。 */
    private Boolean isSupportUpload = false;
    /** 是否支持指定任务和分片编号的 PUT 上传。 */
    private Boolean isSupportUploadPart = false;
    /** 是否支持删除对象（DELETE）。 */
    private Boolean isSupportDelete = false;
    /** 是否支持 POST Policy 表单上传，普通 POST 签名不代表此能力。 */
    private Boolean isSupportPostForm = false;

    /** 未声明任何预签名能力。 */
    public static PresignedUrlSupportInfo notSupport() {
        return new PresignedUrlSupportInfo();
    }
}

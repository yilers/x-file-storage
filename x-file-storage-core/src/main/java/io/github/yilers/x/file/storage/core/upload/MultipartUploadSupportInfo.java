package io.github.yilers.x.file.storage.core.upload;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

/**
 * 手动分片上传支持信息
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
public class MultipartUploadSupportInfo {
    /**
     * 是否支持手动分片上传，正常情况下判断此参数就行了
     */
    private Boolean isSupport;

    /**
     * 是否支持列举已上传的分片，又拍云 USS 不支持，建议将上传完成的分片信息通过 FileRecorder 接口保存到数据库，
     * 详情：https://x-file-storage.xuyanwu.cn/2.3.0/#/%E5%9F%BA%E7%A1%80%E5%8A%9F%E8%83%BD?id=%E4%BF%9D%E5%AD%98%E4%B8%8A%E4%BC%A0%E8%AE%B0%E5%BD%95
     */
    private Boolean isSupportListParts;

    /**
     * 是否支持取消上传，
     * 又拍云 USS 不支持手动取消，未完成上传的文件信息及分片默认 24 小时后自动删除
     */
    private Boolean isSupportAbort;

    /**
     * 手动分片上传-列举已上传的分片-每次获取的最大分片数，对象存储一般是 1000
     */
    private Integer listPartsSupportMaxParts;

    /** 非末片的最小字节数，未知时为空。 */
    private Long minPartSize;
    /** 单片最大字节数，未知时为空。 */
    private Long maxPartSize;
    /** 单个任务允许的总片数，与分页条数分别计算。 */
    private Integer maxPartCount;
    /** 对象最大字节数，未知时为空。 */
    private Long maxFileSize;
    /** 首个有效分片编号。 */
    private Integer minPartNumber;
    /** 最大有效分片编号。 */
    private Integer maxPartNumber;
    /** 末片能否小于普通分片下限，未知时为空。 */
    private Boolean lastPartAllowSmaller;

    /** 保留原有四参数构造器，第三方适配器未声明的限制均为空。 */
    public MultipartUploadSupportInfo(
            Boolean isSupport, Boolean isSupportListParts, Boolean isSupportAbort, Integer listPartsSupportMaxParts) {
        this.isSupport = isSupport;
        this.isSupportListParts = isSupportListParts;
        this.isSupportAbort = isSupportAbort;
        this.listPartsSupportMaxParts = listPartsSupportMaxParts;
    }

    /** Amazon S3 协议基准值。兼容服务可能施加额外限制。 */
    public static MultipartUploadSupportInfo amazonS3() {
        final long maxBytes = 5L << 30;
        final int maxParts = 10000;
        return supportAll()
                .setMinPartSize(5L << 20)
                .setMaxPartSize(maxBytes)
                .setMaxPartCount(maxParts)
                .setMinPartNumber(1)
                .setMaxPartNumber(maxParts)
                .setLastPartAllowSmaller(true)
                .setMaxFileSize(maxBytes * maxParts);
    }

    /**
     * 不支持手动分片上传
     */
    public static MultipartUploadSupportInfo notSupport() {
        return new MultipartUploadSupportInfo(false, false, false, null);
    }

    /**
     * 支持全部的手动分片上传功能
     */
    public static MultipartUploadSupportInfo supportAll() {
        return new MultipartUploadSupportInfo(true, true, true, 1000);
    }
}

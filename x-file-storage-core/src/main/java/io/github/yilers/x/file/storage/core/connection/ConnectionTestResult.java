package io.github.yilers.x.file.storage.core.connection;

import lombok.Value;

/** 只读目标探测结果。仅返回固定分类，避免把 SDK 请求和凭证写入业务响应。 */
@Value
public class ConnectionTestResult {
    /** 已注册的平台标识。 */
    String platform;
    /** 探测耗时，单位毫秒，含 SDK 初始化及重试。 */
    long elapsedMillis;
    /** 本次探测结论。 */
    Status status;

    /** 目标可访问时返回 true。 */
    public boolean isSuccess() {
        return status == Status.SUCCESS;
    }

    /** 仅根据平台明确提供的信息分类。 */
    public enum Status {
        /** 只读检查成功。 */
        SUCCESS,
        /** 适配器未提供探测。 */
        UNSUPPORTED,
        /** 未配置目标。 */
        INVALID_CONFIGURATION,
        /** 目标桶或目录未找到。 */
        NOT_FOUND,
        /** 服务拒绝访问，可能与凭证或权限有关。 */
        ACCESS_DENIED,
        /** 网络连接失败。 */
        NETWORK_ERROR,
        /** 连接或读取超时。 */
        TIMEOUT,
        /** 无法进一步区分的失败。 */
        UNKNOWN
    }

    /** 根据服务返回的 HTTP 状态分类。 */
    public static Status fromHttpStatus(int code) {
        if (code == 401 || code == 403) return Status.ACCESS_DENIED;
        if (code == 404) return Status.NOT_FOUND;
        return Status.UNKNOWN;
    }

    /** 检查已有本地目录，不会创建目录或测试文件。 */
    public static Status checkDirectory(String directory) {
        if (directory == null || directory.trim().isEmpty()) return Status.INVALID_CONFIGURATION;
        java.nio.file.Path path = java.nio.file.Paths.get(directory);
        if (java.nio.file.Files.notExists(path)) return Status.NOT_FOUND;
        if (!java.nio.file.Files.isReadable(path)) return Status.ACCESS_DENIED;
        return java.nio.file.Files.isDirectory(path) ? Status.SUCCESS : Status.INVALID_CONFIGURATION;
    }
}

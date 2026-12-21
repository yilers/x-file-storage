package io.github.yilers.x.file.storage.core.presigned;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.Accessors;

/**
 * 生成预签名 URL 结果
 */
@Data
@ToString(onlyExplicitlyIncluded = true)
@NoArgsConstructor
@Accessors(chain = true)
public class GeneratePresignedUrlResult {
    /**
     * 存储平台
     */
    @ToString.Include
    private String platform;
    /**
     * 基础存储路径
     */
    private String basePath;
    /**
     * 存储路径
     */
    private String path;
    /**
     * 文件名称
     */
    private String filename;
    /**
     * URL
     */
    private String url;
    /**
     * 访问 URL 时需要附带的请求头
     */
    private Map<String, String> headers;

    /** 实际 HTTP 动词。厂商自定义权限无法映射为唯一动词时为空。 */
    private String method;
    /** 签名到期时间。临时凭证失效或服务端策略可能使签名提前失效。 */
    private Date expiration;
    /** 分片任务 ID，仅分片签名返回。 */
    private String uploadId;
    /** 分片编号，从 1 开始，仅分片签名返回。 */
    private Integer partNumber;

    /**
     * 获取浏览器应主动设置的请求头副本。Host 和 Content-Length 必须由浏览器按 URL 和实际请求体生成。
     * 不修改原始签名头，无法由浏览器复现的头应改用原生 HTTP 客户端。
     */
    public Map<String, String> getClientHeaders() {
        Map<String, String> client = new LinkedHashMap<>();
        if (headers == null) return client;
        headers.forEach((key, value) -> {
            String name = key.toLowerCase(Locale.ROOT);
            if (name.startsWith("proxy-") || name.startsWith("sec-")) return;
            switch (name) {
                case "host":
                case "content-length":
                case "connection":
                case "transfer-encoding":
                case "origin":
                case "referer":
                case "cookie":
                case "cookie2":
                case "authorization":
                case "date":
                case "accept-encoding":
                case "accept-charset":
                case "access-control-request-headers":
                case "access-control-request-method":
                case "expect":
                case "keep-alive":
                case "te":
                case "trailer":
                case "upgrade":
                case "via":
                    return;
                default:
                    client.put(key, value);
            }
        });
        return client;
    }

    /**
     * 检查浏览器能否按签名要求构造请求头。仅允许浏览器自动补齐与地址一致的 Host。
     * 签入了固定 Content-Length 时保守返回 false，避免浏览器以不同长度发送请求。
     * 此判断不涵盖服务端 CORS、权限和有效期。
     */
    public boolean isBrowserCompatible() {
        if (method == null || url == null) return false;
        if (headers == null || headers.isEmpty()) return true;
        Map<String, String> client = getClientHeaders();
        for (Map.Entry<String, String> header : headers.entrySet()) {
            String name = header.getKey();
            if ("host".equalsIgnoreCase(name)) {
                if (!header.getValue().equalsIgnoreCase(java.net.URI.create(url).getRawAuthority())) return false;
            } else if (!client.containsKey(name)) return false;
        }
        return true;
    }

    public GeneratePresignedUrlResult(String platform, String basePath, GeneratePresignedUrlPretreatment pre) {
        this.platform = platform;
        this.basePath = basePath;
        this.path = pre.getPath();
        this.filename = pre.getFilename();
        this.method = pre.httpMethod();
        this.expiration = pre.getExpiration();
        this.uploadId = pre.getUploadId();
        this.partNumber = pre.getPartNumber();
    }
}

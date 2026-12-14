package io.github.yilers.x.file.storage.core.get;

import cn.hutool.core.map.MapProxy;
import io.github.yilers.x.file.storage.core.FileInfo;
import io.github.yilers.x.file.storage.core.util.KebabCaseInsensitiveMap;
import io.github.yilers.x.file.storage.core.util.Tools;
import java.util.Date;
import java.util.Map;
import lombok.AccessLevel;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.Accessors;

/**
 * 远程文件信息
 */
@Data
@NoArgsConstructor
@Accessors(chain = true)
public class RemoteFileInfo {
    /**
     * 存储平台
     */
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
     * 文件访问地址
     */
    private String url;
    /**
     * 文件大小，单位字节
     */
    private Long size;
    /**
     * 文件扩展名
     */
    private String ext;
    /**
     * 文件 ETag，仅部分存储平台支持
     */
    private String eTag;
    /**
     * Content-Disposition，仅部分存储平台支持
     */
    private String contentDisposition;
    /**
     * MIME 类型，仅部分存储平台支持
     */
    private String contentType;
    /**
     * MD5，仅部分存储平台支持
     */
    private String contentMd5;
    /**
     * 最后修改时间
     */
    private Date lastModified;
    /**
     * 文件元数据，仅部分存储平台支持
     */
    private Map<String, Object> metadata;
    /**
     * 文件用户元数据，仅部分存储平台支持
     */
    private Map<String, Object> userMetadata;
    /**
     * 原始对象仅供当前进程使用。禁用无参 getter，避免 JSON 序列化时遍历 SDK 对象。
     */
    @Getter(AccessLevel.NONE)
    @ToString.Exclude
    private transient Object original;

    /**
     * 获取短横命名风格且不区分大小写的文件元数据，以下方式都获得的值相同，put进入的值也会被覆盖<br>
     * get("ContentType")<br>
     * get("Content_Type")<br>
     * get("Content-Type")<br>
     * get("contentType")<br>
     */
    public MapProxy getKebabCaseInsensitiveMetadata() {
        if (metadata == null) return null;
        return new MapProxy(new KebabCaseInsensitiveMap<>(metadata));
    }

    /**
     * 获取短横命名风格的文件用户元数据，以下方式都获得的值相同，put进入的值也会被覆盖<br>
     * get("ContentType")<br>
     * get("Content_Type")<br>
     * get("Content-Type")<br>
     * get("contentType")<br>
     */
    public MapProxy getKebabCaseInsensitiveUserMetadata() {
        if (userMetadata == null) return null;
        return new MapProxy(new KebabCaseInsensitiveMap<>(userMetadata));
    }

    /**
     * 按实际类型读取平台原始对象。对象不存在或类型不匹配时返回 null。
     * 仅在调用方引用 SDK 类型，避免反射枚举方法时加载其他平台的可选依赖。
     */
    public <T> T getOriginal(Class<T> clazz) {
        return clazz.isInstance(original) ? clazz.cast(original) : null;
    }

    /**
     * 转换成 FileInfo，注意 createTime 、metadata 及 userMetadata 可能需要自行处理，详情查看下方源码注释
     * @return 文件信息
     */
    public FileInfo toFileInfo() {
        return toFileInfo(new FileInfo());
    }

    /**
     * 转换成 FileInfo，注意 createTime 、metadata 及 userMetadata 可能需要自行处理，详情查看下方源码注释
     * @param fileInfo 文件信息
     * @return 文件信息
     */
    public FileInfo toFileInfo(FileInfo fileInfo) {
        fileInfo.setPlatform(platform).setBasePath(basePath).setPath(path).setFilename(filename);
        fileInfo.setUrl(url).setSize(size).setExt(ext).setContentType(contentType);
        // 一般情况下 FileInfo 中的 createTime（创建时间）就是 RemoteFileInfo 中的 lastModified（最后修改时间），
        // 如果有误，可以自行设置
        fileInfo.setCreateTime(lastModified);
        // RemoteFileInfo 中的 metadata 元数据值为 Object 类型，FileInfo 中的元数据值为 String 类型，
        // 目前是将 Object 类型使用 toString() 方法转为 String 类型，应该可以满足大部分情况，如有需要可以自行转换
        fileInfo.setMetadata(Tools.toStringMap(metadata));
        fileInfo.setUserMetadata(Tools.toStringMap(userMetadata));
        return fileInfo;
    }

    /**
     * 转换成缩略图 FileInfo，注意 metadata 及 userMetadata 可能需要自行处理，详情查看下方源码注释
     * @return 文件信息
     */
    public FileInfo toFileInfoTh() {
        return toFileInfoTh(new FileInfo());
    }

    /**
     * 转换成缩略图 FileInfo，注意不含 platform 、 basePath 及 path，如果需要，请使用 toFileInfoThAll() 方法，
     * 注意 metadata 及 userMetadata 可能需要自行处理，详情查看下方源码注释
     * @param fileInfo 文件信息
     * @return 文件信息
     */
    public FileInfo toFileInfoTh(FileInfo fileInfo) {
        fileInfo.setThFilename(filename).setThUrl(url).setThSize(size).setThContentType(contentType);
        // RemoteFileInfo 中的 metadata 元数据值为 Object 类型，FileInfo 中的元数据值为 String 类型，
        // 目前是将 Object 类型使用 toString() 方法转为 String 类型，应该可以满足大部分情况，如有需要可以自行转换
        fileInfo.setThMetadata(Tools.toStringMap(metadata));
        fileInfo.setThUserMetadata(Tools.toStringMap(userMetadata));
        return fileInfo;
    }

    /**
     * 转换成缩略图 FileInfo，注意 metadata 及 userMetadata 可能需要自行处理，详情查看下方源码注释
     * @return 文件信息
     */
    public FileInfo toFileInfoThAll() {
        return toFileInfoThAll(new FileInfo());
    }

    /**
     * 转换成缩略图 FileInfo，注意 metadata 及 userMetadata 可能需要自行处理，详情查看下方源码注释
     * @param fileInfo 文件信息
     * @return 文件信息
     */
    public FileInfo toFileInfoThAll(FileInfo fileInfo) {
        return toFileInfoTh(fileInfo)
                .setPlatform(platform)
                .setBasePath(basePath)
                .setPath(path);
    }
}

package io.github.yilers.x.file.storage.core.get;

import lombok.AccessLevel;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.Accessors;

/**
 * 远程目录信息
 */
@Data
@NoArgsConstructor
@Accessors(chain = true)
public class RemoteDirInfo {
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
     * 目录名称
     */
    private String name;
    /**
     * 原始对象仅供当前进程使用。禁用无参 getter，避免 JSON 序列化时遍历 SDK 对象。
     */
    @Getter(AccessLevel.NONE)
    @ToString.Exclude
    private transient Object original;

    /**
     * 按实际类型读取平台原始对象。对象不存在或类型不匹配时返回 null。
     * 仅在调用方引用 SDK 类型，避免反射枚举方法时加载其他平台的可选依赖。
     */
    public <T> T getOriginal(Class<T> clazz) {
        return clazz.isInstance(original) ? clazz.cast(original) : null;
    }
}

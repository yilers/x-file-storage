package io.github.yilers.x.file.storage.spring;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.DeferredImportSelector;
import org.springframework.core.type.AnnotationMetadata;

/**
 * 仅通过 {@link EnableFileStorage} 启用。延迟导入，使默认 Bean 的条件判断能看到宿主声明的 Bean。
 */
class FileStorageImportSelector implements DeferredImportSelector {
    @Override
    public String[] selectImports(AnnotationMetadata importingClassMetadata) {
        return new String[] {PropertiesConfiguration.class.getName(), FileStorageAutoConfiguration.class.getName()};
    }

    // 独立注册属性，宿主提供自己的 FileStorageService 时也可以注入配置。
    @ConditionalOnMissingBean(SpringFileStorageProperties.class)
    @EnableConfigurationProperties(SpringFileStorageProperties.class)
    static class PropertiesConfiguration {}
}

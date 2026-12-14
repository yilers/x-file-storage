package example;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.yilers.x.file.storage.core.FileStorageProperties;
import io.github.yilers.x.file.storage.core.FileStorageService;
import io.github.yilers.x.file.storage.core.FileStorageServiceBuilder;
import io.github.yilers.x.file.storage.core.recorder.DefaultFileRecorder;
import io.github.yilers.x.file.storage.core.recorder.FileRecorder;
import io.github.yilers.x.file.storage.spring.EnableFileStorage;
import io.github.yilers.x.file.storage.spring.SpringFileStorageProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

class FileStorageComponentScanTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner();

    // 排除测试模块自身的示例应用，避免示例上的 @EnableFileStorage 干扰宿主的启用选择。
    @ComponentScan(
            basePackages = "io.github.yilers",
            excludeFilters =
                    @ComponentScan.Filter(
                            type = FilterType.REGEX,
                            pattern = "io[.]github[.]yilers[.]x[.]file[.]storage[.]test[.].*"))
    static class RootScan {}

    @ComponentScan("example.business")
    static class BusinessScan {}

    @EnableFileStorage
    static class Enabled {}

    @Test
    void scanningAloneDoesNotEnableStorage() {
        for (Class<?> scan : new Class<?>[] {BusinessScan.class, RootScan.class}) {
            runner.withUserConfiguration(scan).run(context -> assertThat(context)
                    .hasNotFailed()
                    .doesNotHaveBean(SpringFileStorageProperties.class)
                    .doesNotHaveBean(FileStorageService.class)
                    .doesNotHaveBean(WebMvcConfigurer.class));
        }
    }

    @Test
    void explicitEnablementWorksWithoutPlatforms() {
        for (Class<?> scan : new Class<?>[] {BusinessScan.class, RootScan.class}) {
            runner.withUserConfiguration(scan, Enabled.class).run(context -> {
                assertThat(context)
                        .hasSingleBean(SpringFileStorageProperties.class)
                        .hasSingleBean(FileStorageService.class);
                assertThat(context.getBean(FileStorageService.class).getFileStorageList())
                        .isEmpty();
            });
        }
    }

    @Test
    void bindsLocalStorageWithMvc() {
        runner.withUserConfiguration(RootScan.class, Enabled.class)
                .withPropertyValues(
                        "dromara.x-file-storage.local-plus[0].platform=disk",
                        "dromara.x-file-storage.local-plus[0].enable-storage=true",
                        "dromara.x-file-storage.local-plus[0].enable-access=true",
                        "dromara.x-file-storage.local-plus[0].path-patterns[0]=/files/**",
                        "dromara.x-file-storage.local-plus[0].storage-path=target/files/")
                .run(context -> {
                    assertThat(context).hasSingleBean(WebMvcConfigurer.class);
                    assertThat(context.getBean(FileStorageService.class)
                                    .getFileStorage("disk")
                                    .getPlatform())
                            .isEqualTo("disk");
                });
    }

    @Test
    void skipsLocalAccessWithoutMvc() {
        runner.withClassLoader(new FilteredClassLoader("org.springframework.web.servlet"))
                .withUserConfiguration(RootScan.class, Enabled.class)
                .run(context -> assertThat(context)
                        .hasSingleBean(FileStorageService.class)
                        .doesNotHaveBean("fileStorageWebMvcConfigurer"));
    }

    @EnableFileStorage
    static class CustomRecorder {
        @Bean
        FileRecorder customRecorder() {
            return new DefaultFileRecorder();
        }
    }

    @Test
    void usesRecorderDeclaredOnEnablingClass() {
        runner.withUserConfiguration(RootScan.class, CustomRecorder.class).run(context -> {
            assertThat(context).hasSingleBean(FileRecorder.class);
            assertThat(context.getBean(FileStorageService.class).getFileRecorder())
                    .isSameAs(context.getBean("customRecorder"));
        });
    }

    @Test
    void respectsCustomProperties() {
        SpringFileStorageProperties properties = new SpringFileStorageProperties().setDefaultPlatform("custom");
        runner.withUserConfiguration(RootScan.class, Enabled.class)
                .withBean(SpringFileStorageProperties.class, () -> properties)
                .run(context -> {
                    assertThat(context).hasSingleBean(SpringFileStorageProperties.class);
                    assertThat(context.getBean(SpringFileStorageProperties.class))
                            .isSameAs(properties);
                    assertThat(context.getBean(FileStorageService.class)
                                    .getProperties()
                                    .getDefaultPlatform())
                            .isEqualTo("custom");
                });
    }

    @EnableFileStorage
    static class CustomService {
        @Bean
        FileStorageService customService() {
            return FileStorageServiceBuilder.create(new FileStorageProperties())
                    .useDefault()
                    .build();
        }
    }

    @Test
    void backsOffForUserService() {
        runner.withUserConfiguration(RootScan.class, CustomService.class).run(context -> {
            assertThat(context)
                    .hasSingleBean(FileStorageService.class)
                    .hasSingleBean(SpringFileStorageProperties.class);
            assertThat(context.getBean(FileStorageService.class)).isSameAs(context.getBean("customService"));
        });
    }
}

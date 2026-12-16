import io.github.yilers.x.file.storage.core.FileInfo;
import io.github.yilers.x.file.storage.core.FileStorageProperties;
import io.github.yilers.x.file.storage.core.FileStorageService;
import io.github.yilers.x.file.storage.core.FileStorageServiceBuilder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;

/** 用实际 Java 8 运行打包后的 Core，仅使用默认运行时依赖。 */
public class CoreJava8Smoke {
    public static void main(String[] args) throws Exception {
        if (!"1.8".equals(System.getProperty("java.specification.version"))) {
            throw new IllegalStateException("Expected a Java 8 runtime");
        }
        Path directory = Files.createTempDirectory("xfs-java8-");
        FileStorageProperties.LocalPlusConfig local = new FileStorageProperties.LocalPlusConfig();
        local.setPlatform("local");
        local.setStoragePath(directory + "/");
        FileStorageProperties properties = new FileStorageProperties();
        properties.setDefaultPlatform("local");
        properties.setLocalPlus(Collections.singletonList(local));

        FileStorageService service = FileStorageServiceBuilder.create(properties).useDefault().build();
        try {
            byte[] data = "Java 8 文件上传".getBytes(StandardCharsets.UTF_8);
            FileInfo file = service.of(data, "sample.txt").upload();
            if (!Arrays.equals(data, service.download(file).bytes())) {
                throw new AssertionError("Downloaded bytes differ from the upload");
            }
            if (!service.delete(file) || service.exists(file)) {
                throw new AssertionError("Local file was not deleted");
            }
        } finally {
            service.destroy();
        }
        Files.delete(directory);
        System.out.println("Core upload, download and delete passed on " + System.getProperty("java.version"));
    }
}

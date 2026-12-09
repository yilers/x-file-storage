package io.github.yilers.x.file.storage.test.boot4;

import io.github.yilers.x.file.storage.core.FileStorageService;
import io.github.yilers.x.file.storage.spring.EnableFileStorage;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@SpringBootApplication
@EnableFileStorage
@RestController
public class SpringFileStorageBoot4Application {
    private final FileStorageService storage;

    public SpringFileStorageBoot4Application(FileStorageService storage) {
        this.storage = storage;
    }

    public static void main(String[] args) {
        SpringApplication.run(SpringFileStorageBoot4Application.class, args);
    }

    @PostMapping("/upload")
    public String upload(@RequestParam("file") MultipartFile file) {
        return storage.of(file).upload().getUrl();
    }

    @PostMapping("/upload-request")
    public String uploadRequest(HttpServletRequest request) {
        return storage.of(request).upload().getUrl();
    }
}

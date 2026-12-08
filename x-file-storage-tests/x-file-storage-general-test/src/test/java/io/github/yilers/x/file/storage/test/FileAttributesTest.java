package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.github.yilers.x.file.storage.core.FileInfo;
import io.github.yilers.x.file.storage.core.FileStorageProperties;
import io.github.yilers.x.file.storage.core.FileStorageProperties.LocalPlusConfig;
import io.github.yilers.x.file.storage.core.FileStorageService;
import io.github.yilers.x.file.storage.core.FileStorageServiceBuilder;
import io.github.yilers.x.file.storage.test.model.FileDetail;
import io.github.yilers.x.file.storage.test.service.FileDetailService;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FileAttributesTest {
    @TempDir
    Path directory;

    private FileStorageService storage;

    @BeforeEach
    void setUp() {
        LocalPlusConfig local = new LocalPlusConfig();
        local.setPlatform("local");
        local.setStoragePath(directory.toString() + "/");
        FileStorageProperties properties = new FileStorageProperties();
        properties.setDefaultPlatform("local");
        properties.setLocalPlus(Collections.singletonList(local));
        storage = FileStorageServiceBuilder.create(properties).useDefault().build();
    }

    @AfterEach
    void tearDown() {
        storage.destroy();
    }

    @Test
    void preservesAttributesWhenUploadingCopyingAndMoving() {
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put("owner", "admin");
        attributes.put("count", 3);

        FileInfo uploaded = storage.of(new byte[] {1, 2, 3}, "file.bin")
                .setAttr(attributes)
                .putAttr("note", null)
                .putAttr(false, "ignored", true)
                .upload();
        FileInfo copied = storage.copy(uploaded).setPath("copy/").copy();
        FileInfo moved = storage.move(copied).setPath("move/").move();

        assertEquals(
                Arrays.asList("owner", "count", "note"),
                new ArrayList<>(uploaded.getAttr().keySet()));
        assertEquals(attributes, copied.getAttr());
        assertEquals(attributes, moved.getAttr());
        assertNotSame(uploaded.getAttr(), copied.getAttr());
        assertNotSame(copied.getAttr(), moved.getAttr());
    }

    @Test
    void preservesAttributesWhenInitializingMultipartUpload() {
        FileInfo info = storage.initiateMultipartUpload()
                .setOriginalFilename("file.bin")
                .putAttrAll(Collections.singletonMap("count", 3))
                .init();

        assertEquals(Collections.singletonMap("count", 3), info.getAttr());
    }

    @Test
    void readsExistingJsonAttributesWithoutChangingTheirShape() throws Exception {
        FileDetailService recorder = new FileDetailService();
        FileDetail detail = new FileDetail();
        detail.setAttr("{\"owner\":\"admin\",\"count\":3,\"note\":null,\"nested\":{\"enabled\":true}}");

        FileInfo info = recorder.toFileInfo(detail);
        FileDetail recorded = recorder.toFileDetail(info);

        assertEquals("admin", info.getAttr().get("owner"));
        assertEquals(3, info.getAttr().get("count"));
        assertNull(info.getAttr().get("note"));
        assertEquals(Collections.singletonMap("enabled", true), info.getAttr().get("nested"));
        assertEquals(detail.getAttr(), recorded.getAttr());
        assertNull(recorder.toFileInfo(new FileDetail()).getAttr());
    }
}

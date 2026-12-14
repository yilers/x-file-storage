package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.*;

import cn.hutool.core.map.MapProxy;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.yilers.x.file.storage.core.get.ListFilesResult;
import io.github.yilers.x.file.storage.core.get.RemoteDirInfo;
import io.github.yilers.x.file.storage.core.get.RemoteFileInfo;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.Collections;
import org.junit.jupiter.api.Test;

class RemoteInfoTest {
    @Test
    void reflectsOnResultsWithoutAnyPlatformSdk() throws Exception {
        // 通用测试模块包含多个 SDK。只加载 Core 和元数据视图依赖，防止测试类路径掩盖缺失依赖。
        URL core = ListFilesResult.class.getProtectionDomain().getCodeSource().getLocation();
        URL hutool = MapProxy.class.getProtectionDomain().getCodeSource().getLocation();
        try (URLClassLoader loader = new URLClassLoader(new URL[] {core, hutool}, null)) {
            assertThrows(ClassNotFoundException.class, () -> loader.loadClass("org.apache.commons.net.ftp.FTPFile"));
            for (Class<?> type : new Class<?>[] {ListFilesResult.class, RemoteFileInfo.class, RemoteDirInfo.class}) {
                Class<?> isolated = loader.loadClass(type.getName());
                isolated.getMethods();
                isolated.getDeclaredMethods();
            }
        }
    }

    @Test
    void returnsOnlyMatchingOriginals() {
        Object original = new Object();
        RemoteFileInfo file = new RemoteFileInfo();
        RemoteDirInfo dir = new RemoteDirInfo();
        assertNull(file.getOriginal(Object.class));
        assertNull(dir.getOriginal(Object.class));
        assertSame(original, file.setOriginal(original).getOriginal(Object.class));
        assertSame(original, dir.setOriginal(original).getOriginal(Object.class));
        assertNull(file.getOriginal(String.class));
        assertNull(dir.getOriginal(String.class));
    }

    @Test
    void serializesFilesDirectoriesAndPaginationWithoutOriginals() throws Exception {
        RemoteFileInfo file = new RemoteFileInfo()
                .setFilename("sample.txt")
                .setSize(5L)
                .setMetadata(Collections.singletonMap("owner", "demo"))
                .setOriginal(new Object());
        RemoteDirInfo dir = new RemoteDirInfo().setName("child").setOriginal(new Object());
        ListFilesResult listing = new ListFilesResult()
                .setFileList(Collections.singletonList(file))
                .setDirList(Collections.singletonList(dir))
                .setIsTruncated(true)
                .setNextMarker("next");
        ObjectMapper mapper = new ObjectMapper();
        JsonNode json = mapper.readTree(mapper.writeValueAsBytes(listing));
        assertEquals("sample.txt", json.at("/fileList/0/filename").asText());
        assertEquals(5L, json.at("/fileList/0/size").asLong());
        assertEquals("demo", json.at("/fileList/0/metadata/owner").asText());
        assertEquals("child", json.at("/dirList/0/name").asText());
        assertTrue(json.get("isTruncated").asBoolean());
        assertEquals("next", json.get("nextMarker").asText());
        assertFalse(json.at("/fileList/0").has("original"));
        assertFalse(json.at("/dirList/0").has("original"));
    }
}

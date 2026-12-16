package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.*;

import io.github.yilers.x.file.storage.core.FileInfo;
import io.github.yilers.x.file.storage.core.FileStorageProperties;
import io.github.yilers.x.file.storage.core.FileStorageService;
import io.github.yilers.x.file.storage.core.FileStorageServiceBuilder;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ThumbnailOutputFormatTest {
    @TempDir
    Path directory;

    private FileStorageService service;
    private byte[] png;

    @BeforeEach
    void setUp() throws Exception {
        FileStorageProperties.LocalPlusConfig local = new FileStorageProperties.LocalPlusConfig();
        local.setPlatform("local");
        local.setStoragePath(directory + "/");
        FileStorageProperties properties = new FileStorageProperties();
        properties.setLocalPlus(Collections.singletonList(local));
        service = FileStorageServiceBuilder.create(properties).useDefault().build();

        BufferedImage image = new BufferedImage(240, 180, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, 0xffff0000);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        png = out.toByteArray();
    }

    @AfterEach
    void tearDown() {
        service.destroy();
    }

    @Test
    void callbackOverridesDefaultJpegAndKeepsTransparency() throws Exception {
        FileInfo file = service.of(png, "sample.png")
                .thumbnail(th -> th.size(120, 120).outputFormat("png"))
                .upload();
        assertArrayEquals(png, service.download(file).bytes());
        assertPng(file, ".min.png");
    }

    @Test
    void thumbnailOfKeepsCustomNameAndSuffixPrefix() throws Exception {
        FileInfo file = service.of(png, "sample.png")
                .setSaveThFilename("preview")
                .setThumbnailSuffix(".small.jpg")
                .thumbnailOf(png, th -> th.size(120, 120).outputFormat("png"))
                .upload();
        assertEquals("preview.small.png", file.getThFilename());
        assertPng(file, ".small.png");
    }

    @Test
    void acceptsBareExtension() throws Exception {
        FileInfo file = service.of(png, "sample.png")
                .setThumbnailSuffix("png")
                .thumbnail(120, 120)
                .upload();
        assertPng(file, ".png");
    }

    @Test
    void keepsDefaultJpegWhenCallbackOnlySetsSize() throws Exception {
        FileInfo file = service.of(png, "sample.png").thumbnail().upload();
        assertTrue(file.getThFilename().endsWith(".min.jpg"));
        assertEquals("image/jpeg", file.getThContentType());
        byte[] bytes = Files.readAllBytes(directory.resolve(file.getThFilename()));
        assertEquals(0xff, bytes[0] & 0xff);
        assertEquals(0xd8, bytes[1] & 0xff);
    }

    @Test
    void updatesSuffixWhenConvertingBackToJpeg() throws Exception {
        FileInfo file = service.of(png, "sample.png")
                .setThumbnailSuffix(".preview.png")
                .thumbnail(th -> th.size(120, 120).outputFormat("jpeg"))
                .upload();
        assertTrue(file.getThFilename().endsWith(".preview.jpg"));
        assertEquals("image/jpeg", file.getThContentType());
    }

    @Test
    void keepsExplicitMimeTypeAndUsesOriginalFormat() {
        FileInfo file = service.of(png, "sample.png")
                .setThContentType("application/octet-stream")
                .thumbnail(th -> th.size(120, 120).useOriginalFormat())
                .upload();
        assertTrue(file.getThFilename().endsWith(".min.png"));
        assertEquals("application/octet-stream", file.getThContentType());
    }

    @Test
    void propagatesCallbackErrors() {
        IllegalStateException error = new IllegalStateException("outputFormat is already set.");
        assertSame(error, assertThrows(IllegalStateException.class, () -> service.of(png, "sample.png")
                .thumbnail(th -> {
                    throw error;
                })));
    }

    private void assertPng(FileInfo file, String suffix) throws Exception {
        assertTrue(file.getThFilename().endsWith(suffix));
        assertEquals("image/png", file.getThContentType());
        Path path = directory.resolve(file.getThFilename());
        byte[] bytes = Files.readAllBytes(path);
        assertEquals(0x89, bytes[0] & 0xff);
        assertEquals('P', bytes[1]);
        BufferedImage image = ImageIO.read(path.toFile());
        assertEquals(120, image.getWidth());
        assertEquals(90, image.getHeight());
        assertEquals(0, image.getRGB(60, 45) >>> 24);
    }
}

package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import io.github.yilers.x.file.storage.core.*;
import io.github.yilers.x.file.storage.core.exception.FileStorageRuntimeException;
import io.github.yilers.x.file.storage.core.platform.*;
import java.nio.file.*;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RangeDownloadTest {
    @TempDir
    Path root;

    @Test
    void readsClosedOpenAndSuffixRangesOnBothLocalAdapters() throws Exception {
        byte[] bytes = {1, 2, 3, 4, 5};
        Files.write(root.resolve("test.bin"), bytes);
        LocalFileStorage local = new LocalFileStorage();
        local.setBasePath(root + "/");
        LocalPlusFileStorage plus = new LocalPlusFileStorage();
        plus.setStoragePath(root + "/");
        for (FileStorage storage : new FileStorage[] {local, plus}) {
            FileInfo info = new FileInfo()
                    .setBasePath("")
                    .setPath("")
                    .setFilename("test.bin")
                    .setSize(5L);
            Downloader download = new Downloader(info, Collections.emptyList(), storage, Downloader.TARGET_FILE);
            assertArrayEquals(bytes, download.bytes());
            ProgressListener progress = mock(ProgressListener.class);
            assertArrayEquals(
                    new byte[] {2, 3},
                    download.setRange(1, 2).setProgressListener(progress).bytes());
            verify(progress).progress(2L, 2L);
            assertArrayEquals(new byte[] {5}, download.setRange(4).bytes());
            assertArrayEquals(new byte[] {4, 5}, download.setSuffixLength(2).bytes());
            assertArrayEquals(bytes, download.setRange(0, Long.MAX_VALUE).bytes());
            assertThrows(IllegalArgumentException.class, () -> download.setRange(5));
            assertThrows(IllegalArgumentException.class, () -> download.setRange(2, 1));
            assertThrows(IllegalArgumentException.class, () -> download.setSuffixLength(0));
            info.setSize(0L);
            assertThrows(IllegalArgumentException.class, () -> download.setRange(0));
        }
    }

    @Test
    void refusesUnsupportedAdaptersWithoutReadingTheFile() {
        Downloader download = new Downloader(
                new FileInfo().setSize(1L), Collections.emptyList(), mock(FileStorage.class), Downloader.TARGET_FILE);
        assertThrows(FileStorageRuntimeException.class, () -> download.setRange(0));
    }
}

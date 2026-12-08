package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.github.sardine.DavResource;
import com.github.sardine.Sardine;
import com.github.sardine.impl.SardineException;
import io.github.yilers.x.file.storage.core.FileInfo;
import io.github.yilers.x.file.storage.core.FileStorageProperties;
import io.github.yilers.x.file.storage.core.FileStorageService;
import io.github.yilers.x.file.storage.core.FileStorageServiceBuilder;
import io.github.yilers.x.file.storage.core.exception.FileStorageRuntimeException;
import io.github.yilers.x.file.storage.core.platform.FileStorage;
import io.github.yilers.x.file.storage.core.platform.LocalFileStorage;
import io.github.yilers.x.file.storage.core.platform.LocalPlusFileStorage;
import io.github.yilers.x.file.storage.core.platform.WebDavFileStorage;
import io.github.yilers.x.file.storage.core.recorder.DefaultFileRecorder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class FileDeleteSafetyTest {
    @TempDir
    Path root;

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void refusesMissingFilenamesAndDirectoryTargetsWithoutDeletingFilesOrRecords(boolean localPlus) throws IOException {
        FileStorage storage = localStorage(localPlus);
        DefaultFileRecorder recorder = spy(new DefaultFileRecorder());
        FileStorageService service = new FileStorageServiceBuilder(new FileStorageProperties())
                .setFileRecorder(recorder)
                .addFileStorage(storage)
                .build();
        Path file = Files.createFile(root.resolve("file.txt"));
        Path directory = Files.createDirectory(root.resolve("directory"));
        Path other = Files.createFile(directory.resolve("other.txt"));
        FileInfo info = new FileInfo().setPlatform(storage.getPlatform()).setUrl("https://example.invalid/file.txt");

        assertFalse(service.delete(info));
        assertFalse(storage.delete(info.setFilename("   ")));
        assertFalse(service.delete(info.setFilename("directory").setThFilename("file.txt")));
        assertFalse(service.delete(info.setFilename("file.txt").setThFilename("directory")));

        assertTrue(Files.exists(file));
        assertTrue(Files.exists(other));
        verify(recorder, never()).delete(anyString());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void deletesOnlyTheLocalFileAndThumbnailAndCanBeRetried(boolean localPlus) throws IOException {
        FileStorage storage = localStorage(localPlus);
        Path file = Files.createFile(root.resolve("file.txt"));
        Path thumbnail = Files.createFile(root.resolve("thumb.txt"));
        Path other = Files.createFile(root.resolve("other.txt"));
        FileInfo info = new FileInfo().setFilename("file.txt").setThFilename("thumb.txt");

        assertTrue(storage.delete(info));
        assertTrue(storage.delete(info));
        assertFalse(Files.exists(file));
        assertFalse(Files.exists(thumbnail));
        assertTrue(Files.exists(other));
    }

    @Test
    void webDavRefusesMissingFilenamesBeforeAnyRequest() {
        Sardine client = mock(Sardine.class);
        assertFalse(webDavStorage(client)
                .delete(new FileInfo().setUrl(url("file.txt")).setThFilename("thumb.txt")));
        verifyNoInteractions(client);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void webDavRefusesDirectoryTargetsBeforeDeletingEitherResource(boolean thumbnailIsDirectory) throws IOException {
        Sardine client = mock(Sardine.class);
        stubDavResource(client, "file.txt", !thumbnailIsDirectory);
        if (thumbnailIsDirectory) stubDavResource(client, "thumb.txt", true);

        assertFalse(webDavStorage(client)
                .delete(new FileInfo().setFilename("file.txt").setThFilename("thumb.txt")));
        verify(client, never()).delete(anyString());
    }

    @Test
    void webDavDeletesFilesAndTreatsMissingFilesAsAlreadyDeleted() throws IOException {
        Sardine client = mock(Sardine.class);
        stubDavResource(client, "file.txt", false);
        stubDavResource(client, "thumb.txt", false);
        when(client.list(url("missing.txt"), 0, false)).thenThrow(new SardineException("missing", 404, "Not Found"));
        WebDavFileStorage storage = webDavStorage(client);

        assertTrue(storage.delete(new FileInfo().setFilename("file.txt").setThFilename("thumb.txt")));
        assertTrue(storage.delete(new FileInfo().setFilename("missing.txt")));
        verify(client).delete(url("file.txt"));
        verify(client).delete(url("thumb.txt"));
        verify(client, never()).delete(url("missing.txt"));
    }

    @Test
    void webDavDoesNotDeleteIfResourceTypeCannotBeDetermined() throws IOException {
        Sardine client = mock(Sardine.class);
        when(client.list(url("file.txt"), 0, false)).thenReturn(Collections.emptyList());

        assertThrows(FileStorageRuntimeException.class, () -> webDavStorage(client)
                .delete(new FileInfo().setFilename("file.txt")));
        verify(client, never()).delete(anyString());
    }

    private FileStorage localStorage(boolean localPlus) {
        if (localPlus) {
            LocalPlusFileStorage storage = new LocalPlusFileStorage();
            storage.setStoragePath(root + "/");
            storage.setPlatform("local-plus");
            return storage;
        }
        LocalFileStorage storage = new LocalFileStorage();
        storage.setBasePath(root + "/");
        storage.setPlatform("local");
        return storage;
    }

    private WebDavFileStorage webDavStorage(Sardine client) {
        WebDavFileStorage storage = new WebDavFileStorage() {
            @Override
            public Sardine getClient() {
                return client;
            }
        };
        storage.setServer("https://example.invalid/");
        storage.setStoragePath("files/");
        return storage;
    }

    private void stubDavResource(Sardine client, String filename, boolean directory) throws IOException {
        DavResource resource = mock(DavResource.class);
        when(resource.getStatusCode()).thenReturn(200);
        when(resource.isDirectory()).thenReturn(directory);
        when(client.list(url(filename), 0, false)).thenReturn(Collections.singletonList(resource));
    }

    private String url(String filename) {
        return "https://example.invalid/files/" + filename;
    }
}

package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.yilers.x.file.storage.core.FileInfo;
import io.github.yilers.x.file.storage.core.FileStorageProperties;
import io.github.yilers.x.file.storage.core.FileStorageService;
import io.github.yilers.x.file.storage.core.FileStorageServiceBuilder;
import io.github.yilers.x.file.storage.core.constant.Constant;
import io.github.yilers.x.file.storage.core.exception.FileStorageRuntimeException;
import io.github.yilers.x.file.storage.core.platform.FileStorage;
import io.github.yilers.x.file.storage.core.recorder.FileRecorder;
import io.github.yilers.x.file.storage.core.tika.ContentTypeDetect;
import io.github.yilers.x.file.storage.core.upload.FilePartInfo;
import io.github.yilers.x.file.storage.core.upload.FilePartInfoList;
import io.github.yilers.x.file.storage.core.upload.MultipartUploadSupportInfo;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CompleteMultipartUploadMetadataTest {
    private final FileStorage platform = mock(FileStorage.class);
    private final FileRecorder recorder = mock(FileRecorder.class);
    private final ContentTypeDetect detector = mock(ContentTypeDetect.class);
    private FileStorageService service;

    @BeforeEach
    void setUp() {
        when(platform.getPlatform()).thenReturn("test");
        when(platform.isSupportMultipartUpload())
                .thenReturn(MultipartUploadSupportInfo.supportAll().setIsSupportListParts(false));
        service = FileStorageServiceBuilder.create(new FileStorageProperties())
                .addFileStorage(platform)
                .setFileRecorder(recorder)
                .setContentTypeDetect(detector)
                .build();
    }

    @Test
    void fillsInSizeAndDetectsMissingContentType() throws Exception {
        FileInfo info = fileInfo();
        when(detector.detect(any(InputStream.class), eq("file.txt"))).thenReturn("text/plain");
        doAnswer(call -> {
                    Consumer<InputStream> consumer = call.getArgument(1);
                    consumer.accept(new ByteArrayInputStream(new byte[7]));
                    return null;
                })
                .when(platform)
                .download(same(info), any());

        service.completeMultipartUpload(info)
                .setPartInfoList(Arrays.asList(part(3L), part(4L)))
                .complete();

        assertEquals(7L, info.getSize());
        assertEquals("text/plain", info.getContentType());
        verify(detector).detect(any(InputStream.class), eq("file.txt"));
    }

    @Test
    void preservesPlatformSizeAndExplicitContentType() {
        FileInfo info = fileInfo().setContentType("application/custom");
        doAnswer(call -> {
                    info.setSize(10L);
                    return null;
                })
                .when(platform)
                .completeMultipartUpload(any());

        service.completeMultipartUpload(info)
                .setPartInfoList(Collections.singletonList(part(7L)))
                .complete();

        assertEquals(10L, info.getSize());
        assertEquals("application/custom", info.getContentType());
        verify(platform, never()).download(any(), any());
        verify(recorder).update(same(info));
    }

    @Test
    void leavesSizeUnknownWhenPartSizesOrTheListAreMissing() {
        FileInfo withoutList = fileInfo().setContentType("text/plain");
        service.completeMultipartUpload(withoutList).complete();
        assertNull(withoutList.getSize());

        FileInfo withMissingSize = fileInfo().setContentType("text/plain");
        service.completeMultipartUpload(withMissingSize)
                .setPartInfoList(Arrays.asList(part(3L), part(null)))
                .complete();
        assertNull(withMissingSize.getSize());
    }

    @Test
    void refusesToMergeTruncatedRemoteList() {
        when(platform.isSupportMultipartUpload())
                .thenReturn(MultipartUploadSupportInfo.supportAll().setListPartsSupportMaxParts(null));
        when(platform.listParts(any()))
                .thenReturn(new FilePartInfoList()
                        .setList(Collections.singletonList(part(3L)))
                        .setIsTruncated(true));
        FileInfo info = fileInfo().setContentType("text/plain");

        assertThrows(FileStorageRuntimeException.class, () -> service.completeMultipartUpload(info)
                .complete());
        verify(platform, never()).completeMultipartUpload(any());
        assertNull(info.getSize());
    }

    @Test
    void retainsInitiatedStatusOnFailureAndAllowsRetry() {
        FileInfo info = fileInfo().setContentType("text/plain").setUploadStatus(Constant.FileInfoUploadStatus.INITIATE);
        doThrow(new IllegalStateException()).doNothing().when(platform).completeMultipartUpload(any());
        assertThrows(IllegalStateException.class, () -> service.completeMultipartUpload(info)
                .complete());
        assertEquals(Constant.FileInfoUploadStatus.INITIATE, info.getUploadStatus());
        verify(recorder, never()).update(any());
        service.completeMultipartUpload(info).complete();
        assertEquals(Constant.FileInfoUploadStatus.COMPLETE, info.getUploadStatus());
    }

    @Test
    void followsShortPagesAndStopsIfMarkerDoesNotAdvance() {
        when(platform.isSupportMultipartUpload()).thenReturn(MultipartUploadSupportInfo.supportAll());
        FilePartInfoList first = new FilePartInfoList()
                .setList(Collections.singletonList(part(3L)))
                .setIsTruncated(true)
                .setNextPartNumberMarker(1);
        FilePartInfoList second = new FilePartInfoList()
                .setList(Collections.singletonList(part(4L)))
                .setIsTruncated(true)
                .setNextPartNumberMarker(2);
        FilePartInfoList last = new FilePartInfoList()
                .setList(Collections.singletonList(part(5L)))
                .setIsTruncated(false);
        when(platform.listParts(any())).thenReturn(first, second, last, first, first);
        FileInfo info = fileInfo().setContentType("text/plain");
        assertEquals(
                3,
                service.listParts(info).setMaxParts(1001).listParts().getList().size());
        assertThrows(FileStorageRuntimeException.class, () -> service.completeMultipartUpload(info)
                .complete());
        verify(platform, never()).completeMultipartUpload(any());
    }

    @Test
    void listsAllPartsFromTheBeginningAndRejectsIncompletePages() {
        when(platform.isSupportMultipartUpload()).thenReturn(MultipartUploadSupportInfo.supportAll());
        FilePartInfoList first = new FilePartInfoList()
                .setList(Collections.singletonList(part(3L)))
                .setIsTruncated(true)
                .setNextPartNumberMarker(1);
        FilePartInfoList last = new FilePartInfoList()
                .setList(Collections.singletonList(part(4L)))
                .setIsTruncated(false);
        when(platform.listParts(any())).thenReturn(first, last, first, first, new FilePartInfoList());
        io.github.yilers.x.file.storage.core.upload.ListPartsPretreatment pre =
                service.listParts(fileInfo()).setMaxParts(1).setPartNumberMarker(20);
        assertEquals(2, pre.listAllParts().getList().size());
        assertEquals(20, pre.getPartNumberMarker());
        assertEquals(1, pre.getMaxParts());
        assertThrows(FileStorageRuntimeException.class, pre::listAllParts);
        assertThrows(FileStorageRuntimeException.class, pre::listAllParts);
        when(platform.isSupportMultipartUpload()).thenReturn(MultipartUploadSupportInfo.notSupport());
        assertThrows(FileStorageRuntimeException.class, pre::listAllParts);
    }

    private static FilePartInfo part(Long size) {
        return new FilePartInfo().setPartSize(size);
    }

    private static FileInfo fileInfo() {
        return new FileInfo("", "", "file.txt")
                .setPlatform("test")
                .setUrl("/file.txt")
                .setUploadId("upload-id")
                .setOriginalFilename("file.txt");
    }
}

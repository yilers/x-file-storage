package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.qcloud.cos.COSClient;
import com.qcloud.cos.exception.CosServiceException;
import com.qcloud.cos.model.COSObject;
import com.qcloud.cos.model.ObjectMetadata;
import io.github.yilers.x.file.storage.core.get.GetFilePretreatment;
import io.github.yilers.x.file.storage.core.get.RemoteFileInfo;
import io.github.yilers.x.file.storage.core.platform.TencentCosFileStorage;
import java.util.Collections;
import java.util.Date;
import org.junit.jupiter.api.Test;

class TencentCosGetFileTest {
    private static final String BUCKET = "files-1234567890";
    private static final String KEY = "base/docs/report.txt";
    private final COSClient client = mock(COSClient.class);
    private final TencentCosFileStorage storage = new TencentCosFileStorage() {
        @Override
        public COSClient getClient() {
            return client;
        }
    };

    @Test
    void queriesOnlyMetadataAndPreservesTheOriginalCosObjectType() {
        Date lastModified = new Date(1700000000000L);
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentLength(42);
        metadata.setContentType("text/plain");
        metadata.setLastModified(lastModified);
        metadata.setHeader("ETag", "example-etag");
        metadata.setHeader("x-cos-storage-class", "STANDARD");
        metadata.setUserMetadata(Collections.singletonMap("owner", "test"));
        when(client.getObjectMetadata(BUCKET, KEY)).thenReturn(metadata);

        RemoteFileInfo info = getFile();

        assertEquals("https://files.example.test/" + KEY, info.getUrl());
        assertEquals("report.txt", info.getFilename());
        assertEquals(42L, info.getSize());
        assertEquals("text/plain", info.getContentType());
        assertEquals("example-etag", info.getETag());
        assertEquals(lastModified, info.getLastModified());
        assertEquals("STANDARD", info.getMetadata().get("x-cos-storage-class"));
        assertEquals("test", info.getUserMetadata().get("owner"));

        COSObject original = info.getOriginalTencentCosObject();
        assertEquals(BUCKET, original.getBucketName());
        assertEquals(KEY, original.getKey());
        assertSame(metadata, original.getObjectMetadata());
        assertNull(original.getObjectContent());
        verify(client).getObjectMetadata(BUCKET, KEY);
        verifyNoMoreInteractions(client);
    }

    @Test
    void returnsNullWhenTheObjectIsMissing() {
        CosServiceException missing = new CosServiceException("No such key");
        missing.setStatusCode(404);
        when(client.getObjectMetadata(BUCKET, KEY)).thenThrow(missing);

        assertNull(getFile());
        verify(client).getObjectMetadata(BUCKET, KEY);
        verifyNoMoreInteractions(client);
    }

    @Test
    void fallsBackToGetAndClosesTheObjectWhenHeadIsForbidden() throws Exception {
        CosServiceException forbidden = new CosServiceException("HeadObject forbidden");
        forbidden.setStatusCode(403);
        when(client.getObjectMetadata(BUCKET, KEY)).thenThrow(forbidden);
        COSObject original = mock(COSObject.class);
        when(original.getKey()).thenReturn(KEY);
        when(original.getObjectMetadata()).thenReturn(new ObjectMetadata());
        when(client.getObject(BUCKET, KEY)).thenReturn(original);

        RemoteFileInfo info = getFile();

        assertSame(original, info.getOriginalTencentCosObject());
        verify(original).close();
    }

    private RemoteFileInfo getFile() {
        storage.setPlatform("cos");
        storage.setBucketName(BUCKET);
        storage.setBasePath("base/");
        storage.setDomain("https://files.example.test/");
        return storage.getFile(
                new GetFilePretreatment().setPlatform("cos").setPath("docs/").setFilename("report.txt"));
    }
}

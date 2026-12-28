package io.github.yilers.x.file.storage.test;

import static org.junit.jupiter.api.Assertions.*;

import io.github.yilers.x.file.storage.core.*;
import io.github.yilers.x.file.storage.core.platform.AmazonS3FileStorage;
import io.github.yilers.x.file.storage.core.platform.AmazonS3V2FileStorage;
import io.github.yilers.x.file.storage.core.upload.MultipartUploadSupportInfo;
import org.junit.jupiter.api.Test;

class MultipartLimitsTest {
    @Test
    void reportsPageAndTaskLimitsSeparately() {
        MultipartUploadSupportInfo info = new AmazonS3V2FileStorage().isSupportMultipartUpload();
        assertEquals(1000, info.getListPartsSupportMaxParts());
        assertEquals(10000, info.getMaxPartCount());
        assertEquals(5L << 20, info.getMinPartSize());
        assertEquals(5L << 30, info.getMaxPartSize());
        assertEquals(10000L * (5L << 30), info.getMaxFileSize());
        assertEquals(info, new AmazonS3FileStorage().isSupportMultipartUpload());
    }

    @Test
    void legacyAdapterLeavesLimitsUnknown() {
        MultipartUploadSupportInfo info = new MultipartUploadSupportInfo(true, true, true, 500);
        assertNull(info.getMaxPartCount());
        assertNull(info.getMinPartSize());
        assertNull(info.getLastPartAllowSmaller());
    }
}

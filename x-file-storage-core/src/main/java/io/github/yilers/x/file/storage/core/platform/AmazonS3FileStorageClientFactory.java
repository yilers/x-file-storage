package io.github.yilers.x.file.storage.core.platform;

import cn.hutool.core.util.StrUtil;
import com.amazonaws.auth.AWSStaticCredentialsProvider;
import com.amazonaws.auth.BasicAWSCredentials;
import com.amazonaws.client.builder.AwsClientBuilder;
import com.amazonaws.services.s3.AmazonS3;
import com.amazonaws.services.s3.AmazonS3ClientBuilder;
import io.github.yilers.x.file.storage.core.FileStorageProperties.AmazonS3Config;
import io.github.yilers.x.file.storage.core.exception.Check;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Amazon S3 存储平台的 Client 工厂
 */
@Getter
@Setter
@NoArgsConstructor
public class AmazonS3FileStorageClientFactory implements FileStorageClientFactory<AmazonS3> {
    private String platform;
    private String accessKey;
    private String secretKey;
    private String region;
    private String endPoint;
    private Boolean pathStyleAccess;
    private Boolean chunkedEncoding;
    private Boolean accelerate;
    private volatile AmazonS3 client;

    public AmazonS3FileStorageClientFactory(AmazonS3Config config) {
        platform = config.getPlatform();
        accessKey = config.getAccessKey();
        secretKey = config.getSecretKey();
        region = config.getRegion();
        endPoint = config.getEndPoint();
        pathStyleAccess = config.getPathStyleAccess();
        chunkedEncoding = config.getChunkedEncoding();
        accelerate = config.getAccelerate();
    }

    @Override
    public AmazonS3 getClient() {
        if (client == null) {
            synchronized (this) {
                if (client == null) {
                    Check.s3AddressingOptions(pathStyleAccess, accelerate);
                    AmazonS3ClientBuilder builder = AmazonS3ClientBuilder.standard()
                            .withCredentials(
                                    new AWSStaticCredentialsProvider(new BasicAWSCredentials(accessKey, secretKey)))
                            .withPathStyleAccessEnabled(pathStyleAccess)
                            .withChunkedEncodingDisabled(chunkedEncoding == null ? null : !chunkedEncoding)
                            .withAccelerateModeEnabled(accelerate);
                    if (StrUtil.isNotBlank(endPoint)) {
                        builder.withEndpointConfiguration(new AwsClientBuilder.EndpointConfiguration(endPoint, region));
                    } else if (StrUtil.isNotBlank(region)) {
                        builder.withRegion(region);
                    }
                    client = builder.build();
                }
            }
        }
        return client;
    }

    @Override
    public void close() {
        if (client != null) {
            client.shutdown();
            client = null;
        }
    }
}

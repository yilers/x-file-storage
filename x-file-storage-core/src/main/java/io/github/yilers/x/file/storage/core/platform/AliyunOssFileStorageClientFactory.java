package io.github.yilers.x.file.storage.core.platform;

import cn.hutool.core.util.StrUtil;
import com.aliyun.oss.ClientBuilderConfiguration;
import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.common.auth.DefaultCredentialProvider;
import com.aliyun.oss.common.comm.SignVersion;
import io.github.yilers.x.file.storage.core.FileStorageProperties.AliyunOssConfig;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Locale;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 阿里云 OSS 存储平台的 Client 工厂
 */
@Getter
@Setter
@NoArgsConstructor
public class AliyunOssFileStorageClientFactory implements FileStorageClientFactory<OSS> {
    private String platform;
    private String accessKey;
    private String secretKey;
    private String endPoint;
    private String signatureVersion;
    private String region;
    private boolean supportCname;
    private volatile Client client;

    public AliyunOssFileStorageClientFactory(AliyunOssConfig config) {
        platform = config.getPlatform();
        accessKey = config.getAccessKey();
        secretKey = config.getSecretKey();
        endPoint = config.getEndPoint();
        signatureVersion = config.getSignatureVersion();
        region = config.getRegion();
        supportCname = config.isSupportCname();
    }

    @Override
    public OSS getClient() {
        Client current = client;
        if (current == null) {
            synchronized (this) {
                current = client;
                if (current == null) {
                    current = new Client(createClient());
                    client = current;
                }
            }
        }
        return current.proxy;
    }

    private OSS createClient() {
        SignVersion version = SignVersion.V1;
        if (StrUtil.isNotBlank(signatureVersion)) {
            try {
                version = SignVersion.valueOf(signatureVersion.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("阿里云 OSS signature-version 必须是 V1、V2 或 V4", e);
            }
        }

        ClientBuilderConfiguration configuration = new ClientBuilderConfiguration();
        configuration.setSupportCname(supportCname);
        configuration.setSignatureVersion(version);
        if (version != SignVersion.V4) {
            return new OSSClientBuilder().build(endPoint, accessKey, secretKey, configuration);
        }
        if (StrUtil.isBlank(region)) {
            throw new IllegalArgumentException("阿里云 OSS 使用 V4 签名时必须配置 region");
        }
        return OSSClientBuilder.create()
                .endpoint(endPoint)
                .region(region.trim())
                .credentialsProvider(new DefaultCredentialProvider(accessKey, secretKey))
                .clientConfiguration(configuration)
                .build();
    }

    public synchronized void setClient(OSS client) {
        if (this.client != null && (client == this.client.delegate || client == this.client.proxy)) return;
        this.client = client == null ? null : new Client(client);
    }

    @Override
    public void close() {
        Client current;
        synchronized (this) {
            current = client;
            client = null;
        }
        if (current != null) current.delegate.shutdown();
    }

    private void invalidate(Client failed, Throwable failure) {
        synchronized (this) {
            // 慢请求的失败不能清除已被其他请求刷新过的客户端。
            if (client != failed) return;
            client = null;
        }
        try {
            failed.delegate.shutdown();
        } catch (RuntimeException closeFailure) {
            if (closeFailure != failure) failure.addSuppressed(closeFailure);
        }
    }

    private boolean isPoolShutDown(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof IllegalStateException && "Connection pool shut down".equals(cause.getMessage())) {
                return true;
            }
        }
        return false;
    }

    private final class Client {
        private final OSS delegate;
        private final OSS proxy;

        private Client(OSS delegate) {
            this.delegate = delegate;
            proxy = (OSS) Proxy.newProxyInstance(OSS.class.getClassLoader(), new Class<?>[] {OSS.class}, this::invoke);
        }

        private Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            if (method.getDeclaringClass() == Object.class && "equals".equals(method.getName()))
                return proxy == args[0];
            if (method.getDeclaringClass() == Object.class && "hashCode".equals(method.getName())) {
                return System.identityHashCode(proxy);
            }
            try {
                return method.invoke(delegate, args);
            } catch (InvocationTargetException e) {
                Throwable failure = e.getCause();
                if (isPoolShutDown(failure)) invalidate(this, failure);
                throw failure;
            }
        }
    }
}

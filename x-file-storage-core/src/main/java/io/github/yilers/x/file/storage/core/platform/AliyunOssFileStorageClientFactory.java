package io.github.yilers.x.file.storage.core.platform;

import com.aliyun.oss.ClientBuilderConfiguration;
import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import io.github.yilers.x.file.storage.core.FileStorageProperties.AliyunOssConfig;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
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
    private boolean supportCname;
    private volatile Client client;

    public AliyunOssFileStorageClientFactory(AliyunOssConfig config) {
        platform = config.getPlatform();
        accessKey = config.getAccessKey();
        secretKey = config.getSecretKey();
        endPoint = config.getEndPoint();
        supportCname = config.isSupportCname();
    }

    @Override
    public OSS getClient() {
        Client current = client;
        if (current == null) {
            synchronized (this) {
                current = client;
                if (current == null) {
                    ClientBuilderConfiguration clientConfiguration = new ClientBuilderConfiguration();
                    clientConfiguration.setSupportCname(supportCname);
                    current = new Client(
                            new OSSClientBuilder().build(endPoint, accessKey, secretKey, clientConfiguration));
                    client = current;
                }
            }
        }
        return current.proxy;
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

package io.github.yilers.x.file.storage.core.platform;

import cn.hutool.core.io.IORuntimeException;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.ftp.Ftp;
import cn.hutool.extra.ftp.FtpException;
import cn.hutool.extra.ftp.FtpMode;
import io.github.yilers.x.file.storage.core.FileStorageProperties.FtpConfig;
import io.github.yilers.x.file.storage.core.exception.FileStorageRuntimeException;
import java.io.IOException;
import java.nio.charset.Charset;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.pool2.BasePooledObjectFactory;
import org.apache.commons.pool2.PooledObject;
import org.apache.commons.pool2.impl.DefaultPooledObject;
import org.apache.commons.pool2.impl.GenericObjectPool;
import org.apache.commons.pool2.impl.GenericObjectPoolConfig;

/**
 * FTP 存储平台的 Client 工厂，使用了对象池缓存，性能更高
 */
@Slf4j
@Getter
@Setter
@NoArgsConstructor
public class FtpFileStorageClientFactory implements FileStorageClientFactory<Ftp> {
    private String platform;
    private String host;
    private Integer port;
    private String user;
    private String password;
    private Charset charset;
    private Long connectionTimeout;
    private Long soTimeout;
    private String serverLanguageCode;
    private String systemKey;
    private Boolean isActive;
    private boolean relativeStoragePath;
    private GenericObjectPoolConfig<Ftp> poolConfig;
    private volatile GenericObjectPool<Ftp> pool;

    public FtpFileStorageClientFactory(FtpConfig config) {
        platform = config.getPlatform();
        host = config.getHost();
        port = config.getPort();
        user = config.getUser();
        password = config.getPassword();
        charset = config.getCharset();
        connectionTimeout = config.getConnectionTimeout();
        soTimeout = config.getSoTimeout();
        serverLanguageCode = config.getServerLanguageCode();
        systemKey = config.getSystemKey();
        isActive = config.getIsActive();
        relativeStoragePath = !StrUtil.startWith(config.getStoragePath(), "/");
        poolConfig = config.getPool().toGenericObjectPoolConfig();
    }

    @Override
    public Ftp getClient() {
        try {
            if (pool == null) {
                synchronized (this) {
                    if (pool == null) {
                        pool = new GenericObjectPool<>(new FtpPooledObjectFactory(this), poolConfig);
                    }
                }
            }
            return pool.borrowObject();
        } catch (Exception e) {
            throw new FileStorageRuntimeException("获取 FTP Client 失败！", e);
        }
    }

    @Override
    public void returnClient(Ftp client) {
        try {
            FTPClient ftpClient = client.getClient();
            if (ftpClient != null && ftpClient.isConnected()) {
                pool.returnObject(client);
            } else {
                pool.invalidateObject(client);
            }
        } catch (Exception e) {
            throw new FileStorageRuntimeException("归还 FTP Client 失败！", e);
        }
    }

    @Override
    public void close() {
        if (pool != null) {
            pool.close();
            pool = null;
        }
    }

    /**
     * Ftp 的对象池包装的工厂
     */
    @Slf4j
    @AllArgsConstructor
    public static class FtpPooledObjectFactory extends BasePooledObjectFactory<Ftp> {
        private FtpFileStorageClientFactory factory;

        @Override
        public Ftp create() {
            if (factory == null) throw new FileStorageRuntimeException("FTP 连接失败！config 不能为空");
            try {
                return new Ftp(
                        cn.hutool.extra.ftp.FtpConfig.create()
                                .setHost(factory.getHost())
                                .setPort(factory.getPort())
                                .setUser(factory.getUser())
                                .setPassword(factory.getPassword())
                                .setCharset(factory.getCharset())
                                .setConnectionTimeout(factory.getConnectionTimeout())
                                .setSoTimeout(factory.getSoTimeout())
                                .setServerLanguageCode(factory.getServerLanguageCode())
                                .setSystemKey(factory.getSystemKey()),
                        factory.getIsActive() ? FtpMode.Active : FtpMode.Passive);
            } catch (Exception e) {
                throw new FileStorageRuntimeException("FTP 连接失败！platform：" + factory.getPlatform(), e);
            }
        }

        @Override
        public PooledObject<Ftp> wrap(Ftp sftp) {
            return new PooledFtp(sftp);
        }

        @Override
        public void activateObject(PooledObject<Ftp> p) throws IOException {
            if (!factory.relativeStoragePath) return;
            PooledFtp pooled = (PooledFtp) p;
            Ftp ftp = pooled.getObject();
            if (pooled.loginDirectory == null) {
                String loginDirectory = ftp.pwd();
                if (StrUtil.isBlank(loginDirectory)) throw new IOException("FTP 无法获取登录目录");
                pooled.loginDirectory = loginDirectory;
            } else if (!ftp.cd(pooled.loginDirectory)) {
                // 恢复失败时让连接池淘汰该连接，避免相对路径落到上一次的工作目录。
                throw new IOException("FTP 无法恢复到登录目录：" + pooled.loginDirectory);
            }
        }

        @Override
        public boolean validateObject(PooledObject<Ftp> p) {
            try {
                // PWD 必须返回有效的目录，避免仅凭成功应答放行状态异常的控制连接。
                return StrUtil.isNotBlank(p.getObject().pwd());
            } catch (FtpException | IORuntimeException e) {
                log.warn("验证 Ftp 对象失败", e);
                return false;
            }
        }

        @Override
        public void destroyObject(PooledObject<Ftp> p) {
            try {
                Ftp ftp = p.getObject();
                FTPClient ftpClient = ftp.getClient();
                // 已断开的客户端不能再发送 QUIT。
                if (ftpClient != null && ftpClient.isConnected()) ftp.close();
            } catch (Exception e) {
                throw new FileStorageRuntimeException("销毁 Ftp 对象失败！", e);
            }
        }

        private static class PooledFtp extends DefaultPooledObject<Ftp> {
            private String loginDirectory;

            private PooledFtp(Ftp ftp) {
                super(ftp);
            }
        }
    }
}

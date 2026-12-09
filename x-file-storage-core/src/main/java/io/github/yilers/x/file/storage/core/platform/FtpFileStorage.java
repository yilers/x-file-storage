package io.github.yilers.x.file.storage.core.platform;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.io.file.FileNameUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.ftp.Ftp;
import io.github.yilers.x.file.storage.core.FileInfo;
import io.github.yilers.x.file.storage.core.FileStorageProperties.FtpConfig;
import io.github.yilers.x.file.storage.core.InputStreamPlus;
import io.github.yilers.x.file.storage.core.ProgressListener;
import io.github.yilers.x.file.storage.core.UploadPretreatment;
import io.github.yilers.x.file.storage.core.exception.Check;
import io.github.yilers.x.file.storage.core.exception.ExceptionFactory;
import io.github.yilers.x.file.storage.core.get.*;
import io.github.yilers.x.file.storage.core.move.MovePretreatment;
import java.io.ByteArrayInputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPFile;
import org.apache.commons.net.ftp.FTPReply;

/**
 * FTP 存储
 */
@Getter
@Setter
@NoArgsConstructor
public class FtpFileStorage implements FileStorage {
    private String platform;
    private String domain;
    private String basePath;
    private String storagePath;
    private FileStorageClientFactory<Ftp> clientFactory;

    public FtpFileStorage(FtpConfig config, FileStorageClientFactory<Ftp> clientFactory) {
        platform = config.getPlatform();
        domain = config.getDomain();
        basePath = config.getBasePath();
        storagePath = config.getStoragePath();
        this.clientFactory = clientFactory;
    }

    /**
     * 获取 Client ，使用完后需要归还
     */
    public Ftp getClient() {
        return clientFactory.getClient();
    }

    /**
     * 归还 Client
     */
    public void returnClient(Ftp client) {
        clientFactory.returnClient(client);
    }

    @Override
    public void close() {
        clientFactory.close();
    }

    /**
     * 获取 FTP 路径。若存储路径为相对路径，则以登录目录为基准。
     */
    public String getAbsolutePath(String path) {
        return storagePath + path;
    }

    @Override
    public boolean save(FileInfo fileInfo, UploadPretreatment pre) {
        fileInfo.setBasePath(basePath);
        String newFileKey = getFileKey(fileInfo);
        fileInfo.setUrl(domain + newFileKey);
        Check.uploadNotSupportAcl(platform, fileInfo, pre);
        Check.uploadNotSupportMetadata(platform, fileInfo, pre);

        Ftp client = getClient();
        FTPClient ftpClient = client.getClient();
        boolean mainFileStored = false;
        try (InputStreamPlus in = pre.getInputStreamPlus()) {
            if (!ftpClient.setFileType(FTPClient.BINARY_FILE_TYPE)) {
                throw new IOException("FTP 无法设置二进制传输模式：" + ftpClient.getReplyString());
            }
            enterUploadDirectory(ftpClient, getAbsolutePath(basePath + fileInfo.getPath()));
            storeFile(ftpClient, fileInfo.getFilename(), in);
            mainFileStored = true;
            if (fileInfo.getSize() == null) fileInfo.setSize(in.getProgressSize());

            byte[] thumbnailBytes = pre.getThumbnailBytes();
            if (thumbnailBytes != null) { // 上传缩略图
                String newThFileKey = getThFileKey(fileInfo);
                fileInfo.setThUrl(domain + newThFileKey);
                storeFile(ftpClient, fileInfo.getThFilename(), new ByteArrayInputStream(thumbnailBytes));
            }

            return true;
        } catch (Exception e) {
            // 主文件上传未确认成功时，目标位置可能仍保留着已有文件。
            if (mainFileStored && ftpClient.isConnected()) {
                try {
                    ftpClient.deleteFile(fileInfo.getFilename());
                } catch (Exception cleanupFailure) {
                    if (cleanupFailure != e) e.addSuppressed(cleanupFailure);
                }
            }
            throw ExceptionFactory.upload(fileInfo, platform, e);
        } finally {
            returnClient(client);
        }
    }

    private static void enterUploadDirectory(FTPClient client, String directory) throws IOException {
        if (StrUtil.isBlank(directory) || client.changeWorkingDirectory(directory)) return;
        if ((directory.startsWith("/") || directory.startsWith("\\")) && !client.changeWorkingDirectory("/")) {
            throw new IOException("FTP 无法进入根目录：" + client.getReplyString());
        }

        for (String segment : directory.split("[\\\\/]+")) {
            if (segment.isEmpty() || client.changeWorkingDirectory(segment)) continue;
            client.makeDirectory(segment);
            // MKD 可能因另一条连接先创建了该目录而失败，以再次 CWD 的结果为准。
            if (!client.changeWorkingDirectory(segment)) {
                throw new IOException("FTP 无法进入上传目录 " + directory + "，子目录 " + segment + "：" + client.getReplyString());
            }
        }
    }

    private static void storeFile(FTPClient client, String filename, InputStream stream) throws IOException {
        boolean stored;
        try {
            stored = client.storeFile(filename, stream);
        } catch (IOException e) {
            disconnect(client, e);
            throw e;
        }
        if (stored) return;

        IOException failure = new IOException("FTP 上传失败 " + filename + "：" + client.getReplyString());
        if (client.getReplyCode() == FTPReply.TRANSFER_ABORTED) disconnect(client, failure);
        throw failure;
    }

    @Override
    public ListFilesSupportInfo isSupportListFiles() {
        return ListFilesSupportInfo.supportAll().setSupportMaxFiles(Integer.MAX_VALUE);
    }

    @Override
    public ListFilesResult listFiles(ListFilesPretreatment pre) {
        Ftp client = getClient();
        try {
            String path = getAbsolutePath(basePath + pre.getPath());
            List<FTPFile> fileList = Arrays.stream(client.isDir(path) ? client.lsFiles(path) : new FTPFile[0])
                    .filter(f -> f.isFile() || f.isDirectory())
                    .filter(f -> !(".".equals(f.getName()) || "..".equals(f.getName())))
                    .collect(Collectors.toList());
            ListFilesMatchResult<FTPFile> matchResult = listFilesMatch(fileList, FTPFile::getName, pre, true);
            ListFilesResult list = new ListFilesResult();
            list.setDirList(matchResult.getList().stream()
                    .filter(FTPFile::isDirectory)
                    .map(item -> {
                        RemoteDirInfo dir = new RemoteDirInfo();
                        dir.setPlatform(pre.getPlatform());
                        dir.setBasePath(basePath);
                        dir.setPath(pre.getPath());
                        dir.setName(item.getName());
                        dir.setOriginal(item);
                        return dir;
                    })
                    .collect(Collectors.toList()));
            list.setFileList(matchResult.getList().stream()
                    .filter(FTPFile::isFile)
                    .map(item -> {
                        RemoteFileInfo info = new RemoteFileInfo();
                        info.setPlatform(pre.getPlatform());
                        info.setBasePath(basePath);
                        info.setPath(pre.getPath());
                        info.setFilename(item.getName());
                        info.setUrl(domain + getFileKey(new FileInfo(basePath, info.getPath(), info.getFilename())));
                        info.setSize(item.getSize());
                        info.setExt(FileNameUtil.extName(info.getFilename()));
                        info.setLastModified(DateUtil.date(item.getTimestamp()));
                        info.setOriginal(item);
                        return info;
                    })
                    .collect(Collectors.toList()));
            list.setPlatform(pre.getPlatform());
            list.setBasePath(basePath);
            list.setPath(pre.getPath());
            list.setFilenamePrefix(pre.getFilenamePrefix());
            list.setMaxFiles(pre.getMaxFiles());
            list.setIsTruncated(matchResult.getIsTruncated());
            list.setMarker(pre.getMarker());
            list.setNextMarker(matchResult.getNextMarker());
            return list;
        } catch (Exception e) {
            throw ExceptionFactory.listFiles(pre, basePath, e);
        } finally {
            returnClient(client);
        }
    }

    @Override
    public RemoteFileInfo getFile(GetFilePretreatment pre) {
        String fileKey = getFileKey(new FileInfo(basePath, pre.getPath(), pre.getFilename()));
        Ftp client = getClient();
        try {
            String path = getAbsolutePath(basePath + pre.getPath());
            FTPFile file;
            try {
                if (!client.cd(path)) return null;
                FTPFile[] files = client.getClient().listFiles(pre.getFilename());
                if (files.length == 0) return null;
                file = files[0];
            } catch (Exception e) {
                return null;
            }
            if (file == null) return null;

            RemoteFileInfo info = new RemoteFileInfo();
            info.setPlatform(pre.getPlatform());
            info.setBasePath(basePath);
            info.setPath(pre.getPath());
            info.setFilename(file.getName());
            info.setUrl(domain + fileKey);
            info.setSize(file.getSize());
            info.setExt(FileNameUtil.extName(info.getFilename()));
            info.setLastModified(DateUtil.date(file.getTimestamp()));
            info.setOriginal(file);
            return info;
        } catch (Exception e) {
            throw ExceptionFactory.getFile(pre, basePath, e);
        } finally {
            returnClient(client);
        }
    }

    @Override
    public boolean delete(FileInfo fileInfo) {
        Ftp client = getClient();
        try {
            if (fileInfo.getThFilename() != null) { // 删除缩略图
                client.delFile(getAbsolutePath(getThFileKey(fileInfo)));
            }
            client.delFile(getAbsolutePath(getFileKey(fileInfo)));
            return true;
        } catch (Exception e) {
            throw ExceptionFactory.delete(fileInfo, platform, e);
        } finally {
            returnClient(client);
        }
    }

    @Override
    public boolean exists(FileInfo fileInfo) {
        Ftp client = getClient();
        try {
            client.cd(getAbsolutePath(fileInfo.getBasePath() + fileInfo.getPath()));
            return client.existFile(fileInfo.getFilename());
        } catch (Exception e) {
            throw ExceptionFactory.exists(fileInfo, platform, e);
        } finally {
            returnClient(client);
        }
    }

    @Override
    public void download(FileInfo fileInfo, Consumer<InputStream> consumer) {
        downloadFile(fileInfo, fileInfo.getFilename(), consumer, false);
    }

    @Override
    public void downloadTh(FileInfo fileInfo, Consumer<InputStream> consumer) {
        Check.downloadThBlankThFilename(platform, fileInfo);
        downloadFile(fileInfo, fileInfo.getThFilename(), consumer, true);
    }

    private void downloadFile(FileInfo fileInfo, String filename, Consumer<InputStream> consumer, boolean thumbnail) {
        Ftp client = getClient();
        try {
            FTPClient ftpClient = client.getClient();
            InputStream stream;
            try {
                client.cd(getAbsolutePath(fileInfo.getBasePath() + fileInfo.getPath()));
                ftpClient.setFileType(FTPClient.BINARY_FILE_TYPE);
                stream = ftpClient.retrieveFileStream(filename);
            } catch (IOException | RuntimeException e) {
                disconnect(ftpClient, e);
                throw e;
            }
            if (stream == null) {
                throw new IOException("FTP 无法打开下载数据流：" + ftpClient.getReplyString());
            }

            // 资源按声明的逆序关闭，先关闭数据流，再读取传输结果。
            try (Closeable transfer = () -> completeDownload(ftpClient);
                    InputStream in = stream) {
                consumer.accept(in);
            }
        } catch (Exception e) {
            throw thumbnail
                    ? ExceptionFactory.downloadTh(fileInfo, platform, e)
                    : ExceptionFactory.download(fileInfo, platform, e);
        } finally {
            returnClient(client);
        }
    }

    private static void completeDownload(FTPClient client) throws IOException {
        try {
            if (!client.completePendingCommand()) {
                throw new IOException("FTP 下载未完成：" + client.getReplyString());
            }
        } catch (IOException | RuntimeException e) {
            disconnect(client, e);
            throw e;
        }
    }

    private static void disconnect(FTPClient client, Exception cause) {
        try {
            client.disconnect();
        } catch (IOException | RuntimeException e) {
            cause.addSuppressed(e);
        }
    }

    @Override
    public boolean isSupportSameMove() {
        return true;
    }

    @Override
    public void sameMove(FileInfo srcFileInfo, FileInfo destFileInfo, MovePretreatment pre) {
        Check.sameMoveNotSupportAcl(platform, srcFileInfo, destFileInfo, pre);
        Check.sameMoveNotSupportMetadata(platform, srcFileInfo, destFileInfo, pre);
        Check.sameMoveBasePath(platform, basePath, srcFileInfo, destFileInfo);

        String srcPath = getAbsolutePath(srcFileInfo.getBasePath() + srcFileInfo.getPath());
        String destPath = getAbsolutePath(destFileInfo.getBasePath() + destFileInfo.getPath());
        String relativizePath =
                Paths.get(srcPath).relativize(Paths.get(destPath)).toString().replace("\\", "/") + "/";

        Ftp client = getClient();
        try {
            FTPClient ftpClient = client.getClient();
            client.cd(srcPath);

            FTPFile srcFile;
            try {
                srcFile = ftpClient.listFiles(srcFileInfo.getFilename())[0];
            } catch (Exception e) {
                throw ExceptionFactory.sameMoveNotFound(srcFileInfo, destFileInfo, platform, e);
            }

            // 移动缩略图文件
            String destThFileRelativizeKey = null;
            if (StrUtil.isNotBlank(srcFileInfo.getThFilename())) {
                destFileInfo.setThUrl(domain + getThFileKey(destFileInfo));
                destThFileRelativizeKey = relativizePath + destFileInfo.getThFilename();
                try {
                    client.mkDirs(destPath);
                    ftpClient.rename(srcFileInfo.getThFilename(), destThFileRelativizeKey);
                } catch (Exception e) {
                    throw ExceptionFactory.sameMoveTh(srcFileInfo, destFileInfo, platform, e);
                }
            }

            // 移动文件
            String destFileKey = getFileKey(destFileInfo);
            destFileInfo.setUrl(domain + destFileKey);
            String destFileRelativizeKey = relativizePath + destFileInfo.getFilename();
            try {
                ProgressListener.quickStart(pre.getProgressListener(), srcFile.getSize());
                ftpClient.rename(srcFileInfo.getFilename(), destFileRelativizeKey);
                ProgressListener.quickFinish(pre.getProgressListener(), srcFile.getSize());
            } catch (Exception e) {
                if (destThFileRelativizeKey != null) {
                    try {
                        ftpClient.rename(destThFileRelativizeKey, srcFileInfo.getThFilename());
                    } catch (Exception ignored) {
                    }
                }
                try {
                    if (client.existFile(srcFileInfo.getFilename())) {
                        client.delFile(destFileRelativizeKey);
                    } else {
                        ftpClient.rename(destFileRelativizeKey, srcFileInfo.getFilename());
                    }
                } catch (Exception ignored) {
                }
                throw ExceptionFactory.sameMove(srcFileInfo, destFileInfo, platform, e);
            }
        } finally {
            returnClient(client);
        }
    }
}

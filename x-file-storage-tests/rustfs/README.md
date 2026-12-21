# RustFS 直传验证

本目录用于 3.0.2 开发版，使用现有 Amazon S3 V2 适配器。普通构建、CI 和其他测试无需安装 Docker。测试会建桶、上传、合并、删除文件和桶，只使用隔离的测试实例和临时凭据。

## 启动和回归

从仓库根目录使用 JDK 17、Maven Wrapper 和 Docker Compose v2。在同一个终端中执行以下命令，保持环境变量可用。已有独立 RustFS 实例时可以跳过 Compose，改用测试端点及其凭据。

```bash
export RUSTFS_ACCESS_KEY="$(openssl rand -hex 10)"
export RUSTFS_SECRET_KEY="$(openssl rand -hex 24)"
docker compose -f x-file-storage-tests/rustfs/compose.yaml up -d
docker compose -f x-file-storage-tests/rustfs/compose.yaml logs --tail=20
```

默认 API 端口为 9100，控制台为 9101，均绑定到回环地址。默认镜像标签见 [compose.yaml](compose.yaml)，可设置 `RUSTFS_VERSION` 覆盖。服务就绪后执行以下命令。两种主机名访问同一台服务器，便于在单机验证签名中的 Host 与 SDK 使用的地址相互独立。

```bash
export XFS_INTERNAL=http://127.0.0.1:9100
export XFS_EXTERNAL=http://localhost:9100
XFS_RUSTFS_TEST=true bash mvnw -Ptest -pl :x-file-storage-general-test -am \
  -Dmaven.test.skip=false -Dsurefire.failIfNoSpecifiedTests=false \
  -Dlogback.configurationFile="$PWD/x-file-storage-tests/rustfs/logback.xml" \
  -Dtest=RustFsIntegrationTest test
```

确认 Surefire 报告为 3 项通过、0 跳过。缺少开关时会跳过测试。[测试源码](../x-file-storage-general-test/src/test/java/io/github/yilers/x/file/storage/test/RustFsIntegrationTest.java) 使用随机桶名，失败后请检查是否有残留桶或未完成的分片任务。

| 用例 | 验证内容 |
| --- | --- |
| ordinaryAndSignedOperations | SDK 上传、元数据、下载、删除，中文、空格、加号，签名 PUT 覆盖、GET 下载、过期后 403、普通 domain 与两个端点 |
| resumeMissingPartAndVerifyBytes | 初始化、并发 PUT 第 1 和第 3 片、列举、补传第 2 片、合并、比对 10 MiB + 37 字节完整数据 |
| abortRemovesRemoteTask | 上传分片后取消任务，确认远程没有待合并任务或成品文件 |

不支持的平台、旧调用、SDK 生成参数、配置绑定及分页边界由 `bash .github/ci/verify.sh boot2` 覆盖。

## 浏览器

从项目根目录启动本地静态页面，不提供签名接口或上传代理。

```bash
python3 -m http.server 8088 --bind 127.0.0.1 --directory x-file-storage-tests/rustfs
```

1. 打开 <http://127.0.0.1:8088/>。检查服务端允许这个完整来源，允许 PUT、GET 和签名所需的请求头，响应暴露 `ETag`。协议、主机或端口变化都需要重新核对。
2. 在自己的测试程序中按[直传示例](../../docs/预签名URL.md)生成签名，将结果 JSON 临时粘贴到页面。不要使用生产凭据或将签名写入代码、截图或日志。
3. 上传时选择对应的文件或单个分片，原样发送二进制内容。检查成功状态和 ETag。GET 请求无需选择文件。合并和取消仍由后端执行。
4. 停止静态服务，使用 `docker compose -f x-file-storage-tests/rustfs/compose.yaml down` 停止测试实例。命名卷默认保留，按需自行清理。

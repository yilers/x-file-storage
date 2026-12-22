# 预签名 URL

有时文件是存储在私有桶里的，或者文件的 ACL 是私有的，无法直接访问，这时候我们就可以通过生成一个预签名 URL 来达到临时访问的目的

又或者想实现客户端上传等，也可以通过此功能来实现

目前仅 华为云 OBS、阿里云 OSS、七牛云 Kodo、腾讯云 COS、百度云 BOS、MinIO、Amazon S3、Amazon S3 V2、GoogleCloud Storage、Azure Blob Storage、火山引擎 TOS 平台支持

## 3.0.2 开发版的预签名能力

以下新增 API 需要 3.0.2 开发版。3.0.1 可继续使用下方的[基本用法](#基本用法)。签名表示临时授权，不能代替桶权限、跨域策略或实际连通性检查。

| 适配器 | GET | PUT 整文件 | PUT 分片 | DELETE | 单独签名端点 | 本次验证范围 |
| --- | --- | --- | --- | --- | --- | --- |
| Amazon S3 V2（含 RustFS） | 是 | 是 | 是 | 是 | 是 | RustFS 实际读写和分片，未连接 AWS 云端 |
| MinIO | 是 | 是 | 是 | 是 | 否 | 原生 SDK 本地分片签名 |
| 阿里云 OSS | 是 | 是 | 是 | 未声明 | 否 | 原生 SDK 本地分片签名 |
| 腾讯云 COS | 是 | 是 | 是 | 是 | 否 | 原生 SDK 本地分片签名 |
| 七牛云 Kodo | 是 | 否 | 否 | 否 | 否 | GET 限制与能力查询 |
| Amazon S3 V1、华为云 OBS、百度云 BOS、Google Cloud Storage、火山引擎 TOS | 是 | 是 | 否 | 是 | 否 | 核对现有实现和文档，未做云端联调 |
| Azure Blob Storage | 按配置 | 按配置 | 否 | 按配置 | 否 | 根据 methodToPermissionMap 判断默认读、写、删除权限 |
| 本地、本地增强、FTP、SFTP、WebDAV、FastDFS、Go-FastDFS、MongoDB GridFS、又拍云 USS | 否 | 否 | 否 | 否 | 否 | 框架未提供这些平台的预签名实现 |

表格表示框架声明的能力。“否”表示本版没有统一入口，不限制厂商自身能力。所有平台的 POST Policy 均未实现。普通 POST、手动分片和预签名分片是不同能力。

### 能力查询与兼容性

```java
PresignedUrlSupportInfo support = fileStorageService.getPresignedUrlSupportInfo("rustfs-1");
boolean directPut = support.getIsSupportUpload();
boolean directPart = support.getIsSupportUploadPart();
MultipartUploadSupportInfo multipart = fileStorageService.isSupportMultipartUpload("rustfs-1");
boolean canResume = directPart && multipart.getIsSupport() && multipart.getIsSupportListParts();
```

无参时查询默认平台，也可传入 `FileStorage`。自定义适配器可覆盖 `FileStorage.getPresignedUrlSupportInfo()`，切面可实现 `getPresignedUrlSupportInfoAround`。旧版 `isSupportPresignedUrl()` 和原有签名方法保留。旧适配器未声明的新能力默认为 false，普通签名仍走原路径。

链式调用遇到空结果、不支持的操作、无效参数或签名失败时抛出框架异常。原有文件和缩略图快捷下载方法仍允许空结果返回 null。不要依赖抛出的异常包含签名参数。

### RustFS 接入

通过 Amazon S3 V2 适配器接入，业务项目按[快速入门](快速入门.md)引入 AWS SDK V2。以下 Spring Boot 示例假定后端与 RustFS 使用同一 Docker 网络，外部 HTTPS 由反向代理提供。Solon 项目另见[Solon 配置示例](在Solon中使用.md)。

```yaml
dromara:
  x-file-storage:
    amazon-s3-v2:
      - platform: rustfs-1
        enable-storage: true
        access-key: ${RUSTFS_ACCESS_KEY}
        secret-key: ${RUSTFS_SECRET_KEY}
        region: us-east-1
        end-point: http://rustfs:9000
        presigned-end-point: https://files.example.com
        bucket-name: files
        domain: https://files.example.com/files/
        base-path: uploads/
        path-style-access: true
        request-checksum-calculation: WHEN_REQUIRED
```

- `end-point` 用于 SDK 操作，包括初始化、列举、合并和取消。签名器优先使用 `presigned-end-point`，为空时回退到 `end-point`。`domain` 只影响普通文件访问地址。
- Nginx、Caddy 转发时保留签名时的 Host 和非默认端口、原始路径编码及完整查询参数。不要改写桶路径、替换已签名的域名或重定向。Nginx 可使用 `proxy_set_header Host $http_host` 和不附加 URI 的 `proxy_pass`。外部使用 HTTPS，并设置合适的请求体大小与超时。
- `WHEN_REQUIRED` 控制 SDK 请求校验和策略。不要假定签名器使用完全相同的策略，也不要删除 SDK 已签入的校验头。需要校验和时，确保请求体和签名值一致。

### 浏览器上传和下载

```java
Date expires = new Date(System.currentTimeMillis() + 10 * 60 * 1000L);
GeneratePresignedUrlResult put = fileStorageService.generatePresignedUrl("rustfs-1")
        .setMethod("PUT").setPath("docs/").setFilename("demo.pdf")
        .putHeaders("Content-Type", "application/pdf")
        .setExpiration(expires).generatePresignedUrl();
GeneratePresignedUrlResult get = fileStorageService.generatePresignedUrl("rustfs-1")
        .setMethod("GET").setPath("docs/").setFilename("demo.pdf")
        .setExpiration(expires).generatePresignedUrl();
```

将需要的 `url`、`method`、`expiration`、`clientHeaders`、`browserCompatible` 和分片标识交给可信客户端。保留的 `headers` 供原有调用方使用，各 SDK 返回的内容可能不同。`clientHeaders` 是浏览器可设置的副本。浏览器根据地址和请求体设置 Host 和 Content-Length，不能伪造它们。若 `browserCompatible` 为 false，请重新生成适合浏览器的签名或使用原生客户端。该标志不验证 CORS。

```js
async function upload(signed, bytes) {
  if (signed.method !== 'PUT' || !signed.browserCompatible) throw Error('签名不适合浏览器 PUT')
  const response = await fetch(signed.url, {
    method: signed.method, headers: signed.clientHeaders,
    body: bytes, credentials: 'omit', redirect: 'error'
  })
  if (!response.ok) throw Error('上传失败 ' + response.status)
  return response.headers.get('ETag')
}
```

直接发送 File、Blob 或分片字节。使用 FormData 会改变请求体。CORS 需允许实际页面来源、PUT、GET 和必要的请求头（包括 Content-Type 和所需的 x-amz-*），允许 OPTIONS 预检并暴露 ETag。GET 成功后可用 `response.blob()` 读取内容。

### 预签名分片与断点续传

```java
FileInfo task = fileStorageService.initiateMultipartUpload()
        .setPlatform("rustfs-1").setPath("video/")
        .setOriginalFilename("demo.mp4").setContentType("video/mp4").init();

GeneratePresignedUrlResult part = fileStorageService.generateUploadPartPresignedUrl(task)
        .setPartNumber(1).setExpiration(expires).generatePresignedUrl();

// 中断恢复时重新列举。核对期望的分片编号、大小和 ETag 后只补传缺失的分片。
FilePartInfoList remote = fileStorageService.listParts(task).listParts();
```

1. 由服务端保存初始化返回的文件信息，使用实际保存的文件名和原始 uploadId。每个分片使用独立的预处理器。S3 分片编号为 1 到 10000，除最后一片外每片至少 5 MiB。PUT 只发送该片数据，例如 `file.slice(start, end)`。
2. 浏览器直接上传不经过 `UploadPartActuator`，不会触发 `FileRecorder.saveFilePart()`。保留成功返回的 ETag。重新上传同一编号会替换该分片。不要把 ETag 当作整文件 MD5。
3. 远端已有分片不一定齐全。应用需核对预期清单；可将已核对且按编号排列的 `List<FilePartInfo>` 通过 `fileStorageService.completeMultipartUpload(task).setPartInfoList(parts).complete()` 提交。平台支持列举且已确认完整时可使用 `fileStorageService.completeMultipartUpload(task).complete()` 自动获取清单。自动列举仍被截断时框架拒绝合并。
4. 放弃任务时执行 `fileStorageService.abortMultipartUpload(task).abort()`。初始化、合并、取消均走后端 SDK，3.0.2 没有新增这些操作的浏览器接口。S3 V2 历史操作名仍可用，旧 `UploadPart` 查询参数会转换为 SDK 字段。使用新入口时不要再重复提供同名参数。

### 授权与测试

有效期内 URL 可能多次使用，同名 PUT 可能覆盖文件。签发前限制桶、目标路径、方法及有效期，不要将长期凭据、任意前端请求头或查询参数直接带入签名。实际有效期还受凭证和存储策略限制。禁止在日志、错误页或监控中记录完整 URL，生产环境关闭 SDK 的 HTTP 报文调试日志。

[本地 RustFS 启动、自动化测试和浏览器页面](https://github.com/yilers/x-file-storage/tree/main/x-file-storage-tests/rustfs) · [AWS 预签名说明](https://docs.aws.amazon.com/AmazonS3/latest/userguide/using-presigned-url.html) · [S3 分片限制](https://docs.aws.amazon.com/AmazonS3/latest/userguide/qfacts.html)

## 基本用法

基本的下载用法，`2.2.0` 之前的版本仅支持这种用法，仅能生成用于访问或下载的 URL

```java
//判断对应的存储平台是否支持预签名 URL
FileStorage storage = fileStorageService.getFileStorage();
boolean supportPresignedUrl = fileStorageService.isSupportPresignedUrl(storage);

//快速生成用于访问或下载的 URL ，有效期为1小时
String presignedUrl = fileStorageService.generatePresignedUrl(fileInfo, DateUtil.offsetHour(new Date(), 1));

String thPresignedUrl = fileStorageService.generateThPresignedUrl(fileInfo, DateUtil.offsetHour(new Date(), 1));
```

## 高级用法

`2.2.0` 开始支持更多高级用法，主要通过 `Method` 控制，例如上传是 `PUT` ，下载是 `GET` ，删除是 `DELETE`，详情可以参考以下链接

| 存储平台                | 说明                                                                                                                 | 参考链接                                                                                                                                  |
|---------------------|--------------------------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------|
| 华为云 OBS             | 支持 GET、POST、PUT、DELETE、HEAD                                                                                        | [查看](https://support.huaweicloud.com/sdk-java-devg-obs/obs_21_0901.html)                                                              |
| 阿里云 OSS             | 支持 GET、PUT                                                                                                         | [查看](https://help.aliyun.com/zh/oss/developer-reference/authorize-access-1?spm=a2c4g.11186623.0.0.21ec3b2bHHPzJn#section-8ii-3zg-2ib) |
| 七牛云 Kodo            | `qiniu-kodo` 的预签名接口支持 GET。需要 PUT 预签名上传时，通过 `amazon-s3-v2` 接入，见下方的七牛云示例。 | [七牛云 S3 上传示例](https://developer.qiniu.com/kodo/12558/aws-sdk-javascript-examples) |
| 腾讯云 COS             | 支持 GET、POST、PUT、DELETE、HEAD                                                                                        | [查看](https://cloud.tencent.com/document/product/436/35217)                                                                            |
| 百度云 BOS             | 支持 GET、PUT、DELETE、HEAD                                                                                             | [查看](https://cloud.baidu.com/doc/BOS/s/Wl60p2b61)                                                                                     |
| MinIO               | 支持 GET、POST、PUT、DELETE、HEAD                                                                                        | [查看](https://min.io/docs/minio/linux/developers/java/API.html#getPresignedObjectUrl)                                                  |
| Amazon S3           | 支持 GET、POST、PUT、DELETE、HEAD                                                                                        | [查看](https://docs.aws.amazon.com/zh_cn/AmazonS3/latest/userguide/using-presigned-url.html)                                            |
| Amazon S3 V2        | 支持 GET、PUT、DELETE、UploadPart。初始化、合并和取消建议使用后端 SDK                    | [查看](https://docs.aws.amazon.com/sdk-for-java/latest/developer-guide/examples-s3-presign.html)                                        |
| GoogleCloud Storage | 支持 GET、POST、PUT、DELETE、HEAD                                                                                        | [查看](https://cloud.google.com/storage/docs/access-control/signed-urls?hl=zh-cn)                                                       |
| Azure Blob Storage  | 默认支持 GET、PUT、DELETE  ，可在配置文件中通过 methodToPermissionMap 参数自行扩展                                                       | [查看](https://learn.microsoft.com/zh-cn/azure/storage/blobs/sas-service-create-java)                                                   |
| 火山引擎 TOS            | 支持 GET、PUT、DELETE、HEAD                                                                                             | [查看](https://www.volcengine.com/docs/6349/74839)                                                                                      |

> [!TIP|label:说明：]
> 在使用过程中，由于每个存储平台支持情况各不相同，可能会出现某些功能不生效的情况，可自行查询相关文档

### 下载

```java
// 获取一个 FileInfo
FileInfo fileInfo = fileStorageService.getFileInfoByUrl("https://aa.bb.com/aa/bb/cc.jpg");

// 生成下载或访问用的 URL
GeneratePresignedUrlResult downloadResult = fileStorageService
        .generatePresignedUrl()
        .setPlatform(fileInfo.getPlatform()) // 存储平台，不传使用默认的
        .setPath(fileInfo.getPath()) // 文件路径
        .setFilename(fileInfo.getFilename()) // 文件名，也可以换成缩略图的文件名
        .setMethod(Constant.GeneratePresignedUrl.Method.GET) // 签名方法
        .setExpiration(DateUtil.offsetMinute(new Date(), 10)) // 过期时间 10 分钟
        .putResponseHeaders(
                // 设置一个响应头，将下载时的文件名改成 NewDownloadFileName.jpg，不需要可省略
                // 这里也可以设置其它的想要的响应头，每个存储平台支持情况都不太相同，可以自行测试或查询相关文档
                Constant.Metadata.CONTENT_DISPOSITION, "attachment;filename=NewDownloadFileName.jpg")
        .generatePresignedUrl();

info("生成访问预签名 URL 结果：{}",downloadResult);

//根据获得的 URL 下载文件
byte[] downloadBytes = HttpUtil.downloadBytes(downloadResult.getUrl());
```

### 在线播放 MP4

在支持覆盖下载响应头的存储平台上，可以生成用于播放器的 GET 预签名 URL。以下以 MinIO 适配器为例，设置 `Content-Type: video/mp4`，并用 `Content-Disposition: inline` 让浏览器直接打开链接时优先展示内容。上传视频时也可以直接把对象的内容类型设为 `video/mp4`。 [Content-Disposition 说明](https://developer.mozilla.org/en-US/docs/Web/HTTP/Reference/Headers/Content-Disposition)

```java
GeneratePresignedUrlResult playback = fileStorageService
        .generatePresignedUrl()
        .setPlatform(fileInfo.getPlatform())
        .setPath(fileInfo.getPath())
        .setFilename(fileInfo.getFilename())
        .setMethod(Constant.GeneratePresignedUrl.Method.GET)
        .setExpiration(DateUtil.offsetMinute(new Date(), 10))
        .putResponseHeaders(Constant.Metadata.CONTENT_TYPE, "video/mp4")
        .putResponseHeaders(Constant.Metadata.CONTENT_DISPOSITION, "inline")
        .generatePresignedUrl();
```

服务端将 `playback.getUrl()` 返回给前端。Vue 异步取得地址后，将它赋给绑定到 `<video>` 的 `videoUrl`。如果已有模板绑定的是子元素 `<source>` 的 `src`，更新 URL 后，在 DOM 更新完成时调用视频元素的 `load()`，让浏览器重新选择媒体资源。 [HTMLMediaElement.load()](https://developer.mozilla.org/en-US/docs/Web/API/HTMLMediaElement/load)

```html
<video v-if="videoUrl" :src="videoUrl" controls preload="metadata"></video>
```

播放或拖动进度失败时，把 `PRESIGNED_URL` 设为服务端返回的完整地址，用 GET 检查字节范围响应。

```sh
curl --silent --show-error --dump-header - --output /dev/null \
  --header 'Range: bytes=0-1023' "$PRESIGNED_URL"
```

- 返回 `206 Partial Content` 时，检查 `Content-Range` 是否为 `bytes 0-1023/文件总字节数`，以及 `Content-Type` 是否为 `video/mp4`。
- 返回 `200 OK` 时，检查存储端或中间代理是否处理了 `Range`。忽略该请求头时，服务端会返回整个文件。
- 返回 `403` 时，检查 URL 是否过期，以及签名时的地址和查询参数是否被改动。需要变更响应头时，在服务端修改配置并重新签名。 [HTTP Range 请求](https://developer.mozilla.org/en-US/docs/Web/HTTP/Guides/Range_requests)

### 上传

生成上传 URL 给客户端，从而实现客户端直传文件，不经过后台，目前这种方式不支持附带缩略图，将在后续版本提供追加缩略图功能，也不支持设置 `ACL`，可以上传后通过后台设置 `ACL`

**第一步：**

服务端根据需求生成上传 URL 及 Headers

```java
GeneratePresignedUrlResult uploadResult = fileStorageService
                .generatePresignedUrl()
                .setPlatform("google-cloud-1") // 存储平台，不传使用默认的
                .setPath("test/") // 设置路径
                .setFilename("image.jpg") // 设置保存的文件名
                .setMethod(Constant.GeneratePresignedUrl.Method.PUT)    // 签名方法
                .setExpiration(DateUtil.offsetMinute(new Date(), 10))   // 设置过期时间 10 分钟
                .putHeaders(Constant.Metadata.CONTENT_TYPE, "image/jpeg") // 设置要上传文件 MIME 类型
                .putHeaders(Constant.Metadata.CONTENT_DISPOSITION, "attachment;filename=DownloadFileName.jpg") //设置其它元数据，不需要可省略
                .putUserMetadata("role", "666") //设置自定义用户元数据，不需要可省略
                .putQueryParams("admin", "123456") //设置自定义查询参数，不需要可省略
                .generatePresignedUrl();
Assert.notNull(uploadResult, "生成上传预签名 URL 失败！");

```

**第二步：**

客户端根据得到的 URL 和 Headers 进行上传。注意这里使用 REST 风格上传，body 直接就是文件内容，不是传统的 FormData 形式

Java 写法

```java
byte[] bytes = FileUtil.readBytes("C:\\001.jpg");
String body = HttpRequest.of(uploadResult.getUrl())
        .method(Method.PUT)
        .addHeaders(uploadResult.getHeaders())  //需要添加 Headers ，这一步必不可少
        .body(bytes) //文件内容的 byte 数据
        .execute()
        .body();

//根据返回值判断是否上传成功
Assert.isTrue(StrUtil.isBlank(body), "生成上传预签名 URL 失败：{}", body);
```

JS 写法（3.0.2 开发版，3.0.1 需自行核对原有 headers 中的浏览器受限头）

```js
let input = document.createElement('input')
input.type = 'file'
input.accept = '.jpg'
input.oninput = async _ => {
    let file = input.files[0]

    if (!uploadResult.browserCompatible) throw Error("请先确认签名适用于浏览器")
    //使用 fetch 上传
    let response = await fetch(uploadResult.url, {
        method: 'PUT',
        headers: uploadResult.clientHeaders, // 3.0.2 开发版
        body: file
    });

    //验证是否上传成功
    if (response.ok) {
        console.log('File uploaded successfully!');
    } else {
        console.error('Error uploading file:', response.status);
    }
}
input.click()
```

> [!WARNING|label:重要提示：]
> 使用 JS 在浏览器中进行上传文件等操作时，可能会遇到跨域问题，请到对应存储平台的控制台操作 CORS 相关配置<br />
> GoogleCloud Storage 不支持在控制台中设置，可以使用以下方式通过代码设置，其它存储平台自行查询相关文档

```java
// 每个存储通只需要设置一次即可，参考文档：https://cloud.google.com/storage/docs/cross-origin?hl=zh-cn
GoogleCloudStorageFileStorage storage = fileStorageService.getFileStorage("google-cloud-1"); //获取对应的存贮平台
Storage client = storage.getClient();
Bucket bucket = client.get(storage.getBucketName());
String origin = "*"; // 域名，例如 www.baidu.com  或者 *.baidu.com 允许全部直接设置成 *
HttpMethod method = HttpMethod.PUT; // 请求方法，上传文件是 PUT 下载文件是 GET
String responseHeader = "*"; // 响应头
Integer maxAgeSeconds = 3600; // 时间
Cors cors = Cors.newBuilder()
        .setOrigins(ImmutableList.of(Cors.Origin.of(origin)))
        .setMethods(ImmutableList.of(method))
        .setResponseHeaders(ImmutableList.of(responseHeader))
        .setMaxAgeSeconds(maxAgeSeconds)
        .build();
bucket.toBuilder().setCors(ImmutableList.of(cors)).build().update();
```

**第三步：**

参考 [获取文件](基础功能?id=获取文件)  查询已上传的文件，这部分可省略

```java
//自行传入 path 及 filename 获取文件信息
RemoteFileInfo info3 = fileStorageService.getFile().setPath("test/").setFilename("image.jpg").getFile();
Assert.notNull(info3, "文件不存在");
log.info("获取文件结果：{}", info3);
//文件元数据
MapProxy metadata = info3.getKebabCaseInsensitiveMetadata();
//文件用户元数据
MapProxy userMetadata = info3.getKebabCaseInsensitiveUserMetadata();

//转换成 FileInfo 可方便进行其它操作或保存到数据库中
FileInfo fileInfo = info3.toFileInfo();
```

#### 七牛云 Kodo 预签名上传

通过 `amazon-s3-v2` 生成七牛云 Kodo 的 PUT 上传链接。依赖使用 [快速入门中的 Amazon S3 V2](快速入门?id=amazon-s3-v2) 章节所列的 `software.amazon.awssdk:s3`。 [七牛云 S3 上传示例](https://developer.qiniu.com/kodo/12558/aws-sdk-javascript-examples)

以下示例使用华东-浙江。请在七牛控制台确认 **S3 空间名**，并按桶所在地域替换 `region` 和 `end-point`。S3 空间名可能与原生 Kodo 空间名不同。 [七牛云 S3 服务域名和空间名](https://developer.qiniu.com/kodo/4088/s3-access-domainname)

```yaml
dromara:
  x-file-storage:
    amazon-s3-v2:
      - platform: qiniu-s3-1
        enable-storage: true
        access-key: ${QINIU_ACCESS_KEY}
        secret-key: ${QINIU_SECRET_KEY}
        region: cn-east-1
        end-point: https://s3.cn-east-1.qiniucs.com
        bucket-name: your-s3-bucket
        path-style-access: true
        base-path: uploads/
```

服务端生成一个有效期为 10 分钟的上传链接，把 `upload.getUrl()` 和 `upload.getHeaders()` 返回给客户端。下面的示例会上传到对象键 `uploads/reports/report.pdf`。

```java
GeneratePresignedUrlResult upload = fileStorageService
        .generatePresignedUrl()
        .setPlatform("qiniu-s3-1")
        .setPath("reports/")
        .setFilename("report.pdf")
        .setMethod(Constant.GeneratePresignedUrl.Method.PUT)
        .setExpiration(java.util.Date.from(java.time.Instant.now().plusSeconds(600)))
        .putHeaders(Constant.Metadata.CONTENT_TYPE, "application/pdf")
        .generatePresignedUrl();
```

将 `PRESIGNED_URL` 设为返回的完整 URL 后执行下方命令。请求体直接发送文件字节，`Content-Type` 与签名时保持一致。HTTP 客户端会根据 URL 自动填充 `Host`，其他签名请求头按服务端返回的值发送。

```sh
curl --fail-with-body --upload-file report.pdf \
    --header 'Content-Type: application/pdf' "$PRESIGNED_URL"
```

HTTP 状态为 `2xx` 表示上传成功。随后查询文件时也应指定 `qiniu-s3-1`，并使用签名时的 `path` 和 `filename`。

### 删除

```java
GeneratePresignedUrlResult deleteResult = fileStorageService
        .generatePresignedUrl()
        .setPath("test/")
        .setFilename("image.jpg")
        .setMethod(Constant.GeneratePresignedUrl.Method.DELETE)
        .setExpiration(DateUtil.offsetMinute(new Date(), 10))
        // Hutool HTTP 工具默认发送的 Content-Type 是 application/x-www-form-urlencoded
        // 会导致签名错误，这里强制传入一个 Content-Type 用于覆盖默认的可以解决这个问题
        // 其它请求工具类可以忽略这个参数
        .putHeaders(Constant.Metadata.CONTENT_TYPE, "image/jpeg")
        .generatePresignedUrl();

// 使用 Hutool HTTP 工具访问 URL 实现删除文件，其它语言也类似，浏览器中也会有跨域问题，可以参考签名的上传章节
String deleteHttpResponse = HttpRequest.of(deleteResult.getUrl())
        .method(Method.DELETE)
        .addHeaders(deleteResult.getHeaders())
        .execute()
        .body();
```

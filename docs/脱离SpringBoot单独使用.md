# 脱离 SpringBoot 单独使用

从 `1.0.0` 版本开始支持脱离 `SpringBoot` 单独使用

先引入本项目，注意这里是 `x-file-storage-core`，之后再参考 [快速入门](快速入门) 引入对应平台的依赖

```xml
<dependency>
    <groupId>io.github.yilers</groupId>
    <artifactId>x-file-storage-core</artifactId>
    <version>3.0.0-SNAPSHOT</version>
</dependency>
```

最后手动初始化即可

```java
//配置文件定义存储平台
FileStorageProperties properties = new FileStorageProperties();
properties.setDefaultPlatform("ftp-1");
FtpConfig ftp = new FtpConfig();
ftp.setPlatform("ftp-1");
ftp.setHost("192.168.3.100");
ftp.setPort(2121);
ftp.setUser("root");
ftp.setPassword("123456");
ftp.setDomain("ftp://192.168.3.100:2121/");
ftp.setBasePath("ftp/");
ftp.setStoragePath("/");
properties.setFtp(Collections.singletonList(ftp));

//创建，自定义存储平台、 Client 工厂、切面等功能都有对应的添加方法
FileStorageService service = FileStorageServiceBuilder.create(properties).useDefault().build();

//初始化完毕，开始上传吧
FileInfo fileInfo = service.of(new File("D:\\Desktop\\a.png")).upload();
System.out.println(fileInfo);
```

## 在 Spring MVC 中上传 MultipartFile

手动构建 `FileStorageService` 时，`useDefault()` 会注册 `InputStream`、本地文件等 Core 适配器。要将控制器收到的 Spring `MultipartFile` 直接传给 `service.of(file)`，还需要注册 Spring 的 `MultipartFileWrapperAdapter`。缺少这个适配器时，`of(file)` 会在转换文件对象时抛出「不支持此文件」。[GitHub #336](https://github.com/dromara/x-file-storage/issues/336)

### 手动注册 MultipartFile 适配器

在已有的 Spring MVC 项目中引入 `x-file-storage-spring`，它会引入 `x-file-storage-core`。使用 MinIO 时，还需引入对应的 SDK 依赖。 [MinIO 依赖示例](快速入门.md#minio)

```xml
<dependency>
    <groupId>io.github.yilers</groupId>
    <artifactId>x-file-storage-spring</artifactId>
    <version>3.0.0-SNAPSHOT</version>
</dependency>
```

使用前面创建的 `properties` 构建服务，在 `build()` 前注册适配器。

```java
import io.github.yilers.x.file.storage.spring.file.MultipartFileWrapperAdapter;

FileStorageService service = FileStorageServiceBuilder.create(properties)
        .useDefault()
        .addFileWrapperAdapter(new MultipartFileWrapperAdapter())
        .build();

// 在控制器中使用配置好的 service，file 为请求中的 MultipartFile。
FileInfo fileInfo = service.of(file).upload();
```

### 只使用 Core 时传入文件流

如果项目只引入了 `x-file-storage-core`，可使用默认的 `InputStream` 适配器。上传时一并传入原文件名、内容类型和大小。

```java
try (InputStream input = file.getInputStream()) {
    FileInfo fileInfo = service.of(input, file.getOriginalFilename(), file.getContentType(), file.getSize())
            .upload();
}
```

# Spring Boot 4 兼容性测试报告

实测日期为 2026-12-10（北京时间），源码基线为提交 `53b4748`。两组测试均使用 Java `17.0.18`。Maven 构建使用 `3.9.9`。

| Spring Boot | 运行环境 | X File Storage | 结果 |
| --- | --- | --- | --- |
| `4.0.10` | Spring MVC `7.0.11`、Tomcat `11.0.27` | 仓库示例与同次构建的 `3.0.0-SNAPSHOT` | JUnit 集成测试 1 项通过，可执行 JAR 的两个上传接口实测通过 |
| `4.1.0` | Spring MVC `7.0.8`、Tomcat `11.0.22` | 独立项目从临时 Maven 仓库解析 `3.0.0` 候选 JAR | 本地存储和 MinIO 适配器测试通过 |

## Spring Boot 4.0.10 示例

JUnit 测试在临时目录和随机端口启动内嵌 Tomcat，通过真实 HTTP 请求验证以下场景。 [测试源码](src/test/java/io/github/yilers/x/file/storage/test/boot4/SpringFileStorageBoot4Test.java)

| 场景 | 验证结果 |
| --- | --- |
| `POST /upload` | Spring MVC 的 `MultipartFile` 上传成功，使用返回的 URL 下载得到 HTTP 200，文件内容逐字节一致。 |
| `POST /upload-request` | 将 `HttpServletRequest` 直接交给存储库。带双引号的 multipart boundary 能正确解析，上传及静态下载均返回 HTTP 200，文件内容逐字节一致。 |
| `FileStorageService` | 从 Spring 容器取得服务，调用 `upload()` 和 `download().bytes()` 完成本地存储往返，文件内容逐字节一致。 |

Surefire 与 Maven 输出摘要。

```text
Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

在仓库根目录用 Java 17 复跑。父 POM 默认跳过测试，命令中的 `-Dmaven.test.skip=false` 用于开启测试。

```sh
bash ./mvnw -Ptest-boot4 \
  -pl x-file-storage-tests/x-file-storage-springboot4-test -am \
  -Dmaven.test.skip=false package
```

Surefire 的文本和 JUnit XML 报告生成在 `x-file-storage-tests/x-file-storage-springboot4-test/target/surefire-reports/`。

另用 `java -jar` 启动打包后的示例。分别向两个上传接口提交含 `0x00` 和 `0xff` 的二进制文件，两个上传请求和各自的静态 GET 均返回 HTTP 200，下载字节与上传一致。 [运行方式](README.md)

## Spring Boot 4.1.0 独立项目

独立项目引入 `io.github.yilers:x-file-storage-spring:3.0.0`，由 Spring Boot 的 BOM 管理 Spring 依赖。测试检查 Core 和 Spring 类的加载位置，确认使用已打包的候选 JAR。

| 场景 | 验证结果 |
| --- | --- |
| `local-plus` | 经 Spring MVC 上传二进制数据，静态 URL 返回 HTTP 200。用 HTTP 和 `FileStorageService` 下载得到的字节均与上传一致。 |
| MinIO | MinIO SDK `8.6.0` 连接本地 S3Proxy。使用 `okhttp-jvm:5.1.0` 和 Boot 管理的 Kotlin `2.3.21`，完成 Spring MVC 上传、服务端下载和预签名 GET，文件字节一致。 |

独立项目输出 `BOOT_ROUND_TRIP_OK 4.1.0`。MinIO 适配器的验证范围是本地 S3 兼容服务。 [MinIO 依赖配置](../../docs/快速入门.md#spring-boot-依赖实测)

# Spring Boot 4 示例

使用 Java 17 和 Spring Boot 4 的 MVC starter。本地文件保存在 `java.io.tmpdir` 下的 `x-file-storage-boot4` 目录。

测试环境、覆盖场景和 Surefire 报告位置见 [Spring Boot 4 兼容性测试报告](TEST-REPORT.md)。

在仓库根目录运行兼容性测试和打包。

```sh
bash ./mvnw -Ptest-boot4 -pl x-file-storage-tests/x-file-storage-springboot4-test -am -Dmaven.test.skip=false package
```

运行示例。

```sh
java -jar x-file-storage-tests/x-file-storage-springboot4-test/target/x-file-storage-springboot4-test-3.0.0.jar
```

用 `MultipartFile` 或 `HttpServletRequest` 上传文件。接口返回下载路径，可拼接到 `http://127.0.0.1:8080` 后访问。

```sh
curl -F 'file=@sample.txt' http://127.0.0.1:8080/upload
curl -F 'file=@sample.txt' http://127.0.0.1:8080/upload-request
```

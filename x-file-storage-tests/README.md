```shell
#测试模块需要在项目根目录下执行以下命令，通过 Profile 来切换，默认不包含测试模块
mvn clean package -P test
```

# IDEA 开发时包含测试模块
![](https://cdn.0512.host/images/20231026/101354393-x7d.png)

## 可选的 RustFS 集成验证

[启动测试环境并验证预签名直传](rustfs/README.md)。需要独立测试实例，默认不执行。

## 持续集成

[GitHub Actions 工作流](../.github/workflows/ci.yml) 在向 `main` 提交代码、向 `main` 发起或更新 PR 时运行。也可以在 Actions 页面选择 CI 手动触发。四组任务独立运行，均无需存储平台账号和发布密钥。

| 本地命令 | 构建 JDK | 检查内容 |
| --- | --- | --- |
| `bash .github/ci/verify.sh java8` | 17 | 使用 JDK 8 的 javac 和 java，加载本次打包的 Core JAR 及运行时依赖，检查本地上传、下载字节一致性和删除 |
| `bash .github/ci/verify.sh boot2` | 17 | Spring Boot 2.7.18 配置装配、Core 回归和 Solon 模块打包 |
| `bash .github/ci/verify.sh boot3` | 17 | Spring Boot 3.5.8 的 HTTP 上传、静态文件访问及服务下载 |
| `bash .github/ci/verify.sh boot4` | 21 | Spring Boot 4.0.10 的同一组 HTTP 和服务测试 |

从仓库根目录运行。设置 `JAVA_HOME` 为对应的构建 JDK，运行 `java8` 任务还需将 `JAVA8_HOME` 指向 JDK 8。该任务以独立版本 `0-java8-ci-SNAPSHOT` 将父 POM 和 Core 安装到本地 Maven 仓库，再用独立消费项目解析运行时依赖。脚本调用 Maven Wrapper 并清理所选模块的 `target`，请先保存需要保留的构建产物。可以用 `MAVEN_SETTINGS` 指定自己的 settings.xml。GitHub 托管运行器使用 Maven Central。

- 通用测试模块包含需要真实服务器的示例。新增可独立运行的回归测试时，将测试类短名逐行加入 [tests.txt](../.github/ci/tests.txt)。脚本会核对每个测试类的 Surefire 报告。
- Boot 3 任务使用 `ci-boot3` profile 切换测试模块的依赖。默认示例仍使用 Boot 4。两组测试都会核对实际加载的 Boot 主版本，并在本机随机端口验证 MultipartFile 和 HttpServletRequest 两种上传方式。
- Maven 在构建时自动格式化 Java 并整理 POM。工作流通过 `git diff --exit-code` 检查是否有未提交的格式变化。CI 不执行签名或发布。

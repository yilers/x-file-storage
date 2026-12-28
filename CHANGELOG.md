# 更新记录

后续版本按维护时间顺序追加到本文末尾。

## 3.0.0

- 开始维护于 2026-12-08（北京时间），基于 Dromara X File Storage 2.3.0。 [社区版起始提交](https://github.com/yilers/x-file-storage/commit/f08c660) · [上游 2.3.0](https://github.com/dromara/x-file-storage/releases/tag/2.3.0)
- `3.0.0` 已于 2026-12-10 提交 Maven Central 正式发布，制品将在仓库同步后可下载。 [GitHub Release](https://github.com/yilers/x-file-storage/releases/tag/v3.0.0)

### 迁移与兼容性

- Maven `groupId` 迁移到 `io.github.yilers`，Java 包名迁移到 `io.github.yilers.x.file.storage`。各模块的 `artifactId` 和配置前缀 `dromara.x-file-storage` 沿用原名。 [迁移说明](README.md#从上游-230-迁移)
- Core 保持 Java 8 字节码目标。新增 Spring Boot 4 独立示例，使用 `test-boot4` profile 构建。 [Boot 4 示例](x-file-storage-tests/x-file-storage-springboot4-test/README.md)
- 文件附加属性改用 `Map<String, Object>`，保留现有 JSON 结构。使用 Hutool `Dict` 专有方法的调用方需要修改代码并重新编译。 [GitHub #359](https://github.com/dromara/x-file-storage/issues/359)
- 更新 Java 8 兼容的公共依赖和存储 SDK。Spring 模块改为直接依赖 Spring MVC 和自动配置，避免传递引入嵌入式 Tomcat。MinIO 8.6.0 使用 `okhttp-jvm`，旧版 Spring Boot 可能需要对齐 Kotlin 标准库。 [依赖变更](docs/社区版更新记录.md#依赖变更) · [MinIO 依赖实测](docs/快速入门.md#spring-boot-依赖实测)

### 存储与上传修复

- 修复 Servlet multipart 上传内容和 MD5 不一致、带引号的 boundary 无法解析，以及 Jetty 请求清理导致本地上传文件消失的问题。 [GitHub #337](https://github.com/dromara/x-file-storage/issues/337) · [社区版 #1](https://github.com/yilers/x-file-storage/issues/1) · [Gitee IDFAJX](https://gitee.com/dromara/x-file-storage/issues/IDFAJX)
- 修复 FTP 在错误目录误判同名文件、下载收尾失败、上传目录解析及连接复用异常。限制本地与 WebDAV 删除操作，避免误删目录。 [GitHub #361](https://github.com/dromara/x-file-storage/issues/361) · [Gitee PR #60](https://gitee.com/dromara/x-file-storage/pulls/60) · [GitHub #342](https://github.com/dromara/x-file-storage/issues/342)
- 完成分片上传时补写缺失的大小与类型。修复 MinIO 普通上传成功时缺少完成回调，以及 MyBatis 示例查询记录不存在时的空指针。 [Gitee PR #59](https://gitee.com/dromara/x-file-storage/pulls/59) · [Gitee IBJ4UF](https://gitee.com/dromara/x-file-storage/issues/IBJ4UF) · [Gitee PR #55](https://gitee.com/dromara/x-file-storage/pulls/55)
- 阿里云 OSS 增加 CNAME 预签名和 V1、V2、V4 签名配置，旧配置默认使用 V1。修复 OSS 连接池关闭后的客户端恢复，并改善 COS 元数据查询的连接回收。 [GitHub #293](https://github.com/dromara/x-file-storage/issues/293) · [GitHub #331](https://github.com/dromara/x-file-storage/issues/331) · [Gitee IBM6QM](https://gitee.com/dromara/x-file-storage/issues/IBM6QM) · [社区版 #2](https://github.com/yilers/x-file-storage/issues/2)
- 同步 S3 的寻址和传输选项，为 S3 V2 补充请求校验和配置。同步 go-fastdfs 自定义鉴权。 [Gitee IAMUIV](https://gitee.com/dromara/x-file-storage/issues/IAMUIV) · [GitHub #338](https://github.com/dromara/x-file-storage/issues/338) · [GitHub #333](https://github.com/dromara/x-file-storage/issues/333)
- 补充 RustFS、七牛云 Kodo 预签名上传、独立 Spring MVC 接入、MP4 在线播放和 Nginx 403 排查。 [GitHub 已处理问题](docs/社区版更新记录.md#github-已处理) · [Gitee 已处理问题](docs/社区版更新记录.md#gitee-已处理)

### 验证与发布

- 核心回归共 62 项通过。独立项目引用 `3.0.0` 候选制品，Java 8 通过 Core 本地与 MinIO 测试，Spring Boot `2.7.18`、`3.5.8`、`4.1.0` 通过 multipart、本地存储、静态访问和 MinIO 测试。Boot 2.7.18 的 MinIO 测试将 Kotlin 标准库对齐到 `2.2.0`。 [构建与接入实测](docs/社区版更新记录.md#兼容性与构建验证)
- 2026-12-10 使用 Maven 3.9.9 和 Java 17 生成本地签名发布包。核对父 POM、Core、Spring、Solon 四个坐标，并使用公开密钥验证 13 个签名和 52 个校验和。 [预检明细](docs/社区版更新记录.md#兼容性与构建验证)
- 新增 Maven Central 发布脚本，自动读取根 POM 的 `revision`，运行前需将其设为正式版本。`bin/deploy-central.sh` 默认签名并生成本地包 `target/central-publishing/central-bundle.zip`。`bin/deploy-central.sh --stage` 使用 Maven settings 中 id 为 `central` 的凭据上传到 Portal，发布由维护者在 Portal 确认。 [脚本](bin/deploy-central.sh)
- 若 Maven 配置放在其他位置，运行脚本时通过 `MAVEN_SETTINGS` 指定路径。对于将签名配置放在 Maven `central` profile 的环境，运行时设置 `MAVEN_ARGS=-Pcentral`。也可以用 `MAVEN_BIN` 和 `GPG_KEYNAME` 选择本地 Maven 和签名密钥。
- 上游问题的处理方式、验收结果和待办分平台记录。 [GitHub 待处理](docs/社区版更新记录.md#github-待处理) · [Gitee 待处理](docs/社区版更新记录.md#gitee-待处理)

## 3.0.1

- 2026-12-18 [GitHub Release](https://github.com/yilers/x-file-storage/releases/tag/v3.0.1)。Maven 制品在 Central 发布并同步后可下载。

- 2026-12-14 修复宿主扫描 `io.github.yilers` 时缺少 `SpringFileStorageProperties` 导致的启动失败。仅引入 Spring 模块时不初始化存储服务，添加 `@EnableFileStorage` 后优先使用宿主提供的 Bean。 [社区版 #3](https://github.com/yilers/x-file-storage/issues/3)
- **破坏性变更** 修复反射或序列化文件列表时加载其他平台 SDK 的问题。`RemoteFileInfo` 和 `RemoteDirInfo` 的 `getOriginalXXX()`、`getOriginal()` 统一改用 `getOriginal(Class<T>)`，调用旧方法的项目需迁移并重新编译。默认 JSON 不再输出原始对象。 [Gitee ID1KAS](https://gitee.com/dromara/x-file-storage/issues/ID1KAS) · [社区版 #5](https://github.com/yilers/x-file-storage/issues/5) · [迁移示例](docs/基础功能.md#原始对象访问迁移)
- 升级 Maven 编译、资源处理、构建环境检查和发布 POM 生成插件，保持 Java 8 字节码目标和运行时依赖不变。 [插件版本及验证结果](docs/社区版更新记录.md#maven-构建插件升级)
- 2026-12-16 新增 GitHub Actions CI，覆盖 Core 的 Java 8 运行时、JDK 17 和 21 构建及 Spring Boot 2、3、4 测试。 [本地复跑说明](x-file-storage-tests/README.md#持续集成)
- 2026-12-16 开启 GitHub 私密漏洞报告，新增[安全政策](.github/SECURITY.md)和备用联系方式。 [上游 #355](https://github.com/dromara/x-file-storage/issues/355)
- 2026-12-16 修复缩略图回调指定 `outputFormat` 时重复设置格式导致的异常，按输出图片更新扩展名，并支持 `setThumbnailSuffix("png")`。 [社区版 #7](https://github.com/yilers/x-file-storage/issues/7) · [复现与验证](docs/社区版更新记录.md#缩略图输出格式冲突)
- 2026-12-16 更新腾讯云 COS、Google Cloud Storage、Azure Blob 和 Azure Data Lake 的构建版本与接入示例。Java 8、17 分平台验证通过，JDK 17 通用回归 80 项全部通过。业务项目仍需自行指定 SDK 版本。 [各平台验证范围与暂缓原因](docs/社区版更新记录.md#存储平台-sdk-升级与验证)

## 3.0.2

- 2026-12-22 已发布。[GitHub Release](https://github.com/yilers/x-file-storage/releases/tag/v3.0.2)

- 2026-12-21 保留旧预签名和手动分片接口，新增按平台查询预签名能力的三个重载和切面。新增 `generateUploadPartPresignedUrl(FileInfo)`。签名结果增加 HTTP 方法、有效期、任务 ID、分片编号和客户端请求头。[能力表和迁移说明](docs/预签名URL.md) · [#9](https://github.com/yilers/x-file-storage/issues/9) · [#10](https://github.com/yilers/x-file-storage/issues/10)
- 修复预签名空结果引发的空指针，校验失效时间，减少敏感参数进入日志。修复远程合并失败仍标记完成的问题，并防止自动合并截断的分片清单。[#8](https://github.com/yilers/x-file-storage/issues/8) · [#13](https://github.com/yilers/x-file-storage/issues/13)
- Amazon S3 V2 改用 SDK 结构化分片参数，新增 `presigned-end-point`，支持 RustFS 内外网分离。[#11](https://github.com/yilers/x-file-storage/issues/11) · [#12](https://github.com/yilers/x-file-storage/issues/12)
- 新增 [RustFS 可选集成测试和浏览器示例](x-file-storage-tests/rustfs/README.md)。MinIO、阿里云 OSS、腾讯云 COS 已通过本地 SDK 分片签名测试，尚未验证对应云端上传。[#14](https://github.com/yilers/x-file-storage/issues/14) · [#15](https://github.com/yilers/x-file-storage/issues/15)
- 实测 Solon 2.8.4 完整应用通过 app.yml 绑定内外网端点，并成功注册 S3 V2 平台。[#16](https://github.com/yilers/x-file-storage/issues/16)
- 修复 Amazon S3 V2 后端上传在 SDK 重试时无法重读请求体的问题，覆盖普通上传、自动分片和手动分片。 [社区版 #18](https://github.com/yilers/x-file-storage/issues/18) · [上游 #365](https://github.com/dromara/x-file-storage/issues/365)

## 3.0.3

2026-12-28 已发布。[GitHub Release](https://github.com/yilers/x-file-storage/releases/tag/v3.0.3)

- [范围下载](docs/范围下载.md) 支持闭区间、指定偏移至末尾和末尾 N 字节读取，保留进度、摘要及下载切面。 [#20](https://github.com/yilers/x-file-storage/issues/20)
- [存储平台能力查询](docs/存储平台能力查询.md) 通过 `getFileStorageSupportInfo()` 汇总预签名、范围下载、分片、ACL 等能力。 [#21](https://github.com/yilers/x-file-storage/issues/21)
- [存储连接测试](docs/存储连接测试.md) 通过 `testConnection()` 只读检查目标，返回状态和耗时。 [#22](https://github.com/yilers/x-file-storage/issues/22)
- [手动分片上传限制](docs/手动分片上传限制.md) 补充分片大小、编号、总片数、末片规则和对象大小限制。 [#23](https://github.com/yilers/x-file-storage/issues/23)
- [完整分片清单](docs/完整分片清单.md) 通过 `listAllParts()` 从头自动翻页，无法确认完整性时抛出异常。 [#24](https://github.com/yilers/x-file-storage/issues/24)

#!/usr/bin/env bash
set -euo pipefail

usage() {
    cat <<'EOF'
用法
  bin/deploy-central.sh [--preflight]
  bin/deploy-central.sh --stage

版本从根目录 pom.xml 的 revision 读取。

--preflight  签名并生成本地发布包（默认）。
--stage      上传发布包到 Maven Central Portal，等待手动发布。

可选环境变量
  MAVEN_BIN       Maven 3.9.9 或更新的 Maven 3.x 可执行文件，默认使用 Maven Wrapper。
  MAVEN_SETTINGS  Maven settings.xml 路径，上传时需要 id 为 central 的 server。
  GPG_KEYNAME     本地 GPG 签名密钥的标识，默认由 GPG 选择。

批处理签名可使用已解锁的 GPG agent、MAVEN_GPG_PASSPHRASE 或现有 Maven 签名配置。
EOF
}

if [[ $# -gt 1 ]]; then
    usage >&2
    exit 2
fi

skip_upload=true
case "${1:-}" in
    ""|--preflight) ;;
    --stage) skip_upload=false ;;
    -h|--help) usage; exit 0 ;;
    *) usage >&2; exit 2 ;;
esac

project_root="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
maven=(bash "$project_root/mvnw")
if [[ -n "${MAVEN_BIN:-}" ]]; then
    maven=("$MAVEN_BIN")
fi

# 命令行 settings 优先于项目 .mvn/maven.config 中的镜像配置。
if [[ -n "${MAVEN_SETTINGS:-}" ]]; then
    maven+=(--settings "$MAVEN_SETTINGS")
elif [[ -f "$HOME/.m2/settings.xml" ]]; then
    maven+=(--settings "$HOME/.m2/settings.xml")
fi

if [[ -n "${GPG_KEYNAME:-}" ]]; then
    maven+=("-Dgpg.keyname=$GPG_KEYNAME")
fi

cd "$project_root"

if ! version="$("${maven[@]}" -N -q -Dstyle.color=never -Dexpression=revision -DforceStdout help:evaluate)"; then
    printf '%s\n' "$version" >&2
    echo "无法读取 pom.xml 中的 revision。" >&2
    exit 1
fi

if [[ ! "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+(-[[:alnum:]]+([.-][[:alnum:]]+)*)?$ ]]; then
    echo "pom.xml 中的 revision 无法解析为发布版本号。" >&2
    exit 2
fi

if [[ "$version" =~ -[Ss][Nn][Aa][Pp][Ss][Hh][Oo][Tt]$ ]]; then
    echo "Maven Central 发布需要正式版本号，当前为 ${version}。" >&2
    exit 2
fi

# 示例模块通过测试 profile 构建，发布包只包含父 POM 和三个库。
"${maven[@]}" --batch-mode --no-transfer-progress '-Prelease,!test,!test-boot4' \
    "-Drevision=$version" "-Dcentral.skip-upload=$skip_upload" clean deploy

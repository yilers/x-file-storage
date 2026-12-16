#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."

# 本地允许沿用开发者的 Maven 配置，Actions 使用独立 settings。
maven=(bash mvnw -B -ntp -Dmaven.test.skip=false)
if [[ -n "${MAVEN_SETTINGS:-}" ]]; then
    maven+=(-s "$MAVEN_SETTINGS")
fi

case "${1:-}" in
    boot2)
        # 仅运行无需外部存储账号或数据库的用例。上游模块本身不含这些测试。
        tests=.github/ci/tests.txt
        "${maven[@]}" -Ptest -pl :x-file-storage-general-test,:x-file-storage-solon -am \
            -Dtest="$(paste -sd, "$tests")" -Dsurefire.failIfNoSpecifiedTests=false clean verify
        reports=x-file-storage-tests/x-file-storage-general-test/target/surefire-reports
        while read -r test_class; do
            if ! compgen -G "$reports/TEST-*.$test_class.xml" >/dev/null; then
                echo "缺少测试报告 $test_class" >&2
                exit 1
            fi
        done < "$tests"
        ;;
    boot3|boot4)
        profiles=test-boot4
        if [[ "$1" == boot3 ]]; then
            profiles+=,ci-boot3
        fi
        "${maven[@]}" -P"$profiles" -pl :x-file-storage-springboot4-test -am \
            -Dxfs.expected-boot-major="${1#boot}" clean verify
        test -s x-file-storage-tests/x-file-storage-springboot4-test/target/surefire-reports/TEST-*.SpringFileStorageBoot4Test.xml
        ;;
    java8)
        : "${JAVA8_HOME:?请将 JAVA8_HOME 指向 JDK 8}"
        test -x "$JAVA8_HOME/bin/javac" || { echo "JAVA8_HOME 中未找到 javac" >&2; exit 1; }
        # 使用独立版本，避免覆盖开发者本地的正式制品。
        revision=0-java8-ci-SNAPSHOT
        core=x-file-storage-core/target
        "${maven[@]}" -Drevision="$revision" -pl :x-file-storage-core -am clean install
        "${maven[@]}" -Drevision="$revision" -f .github/ci/java8/pom.xml \
            org.apache.maven.plugins:maven-dependency-plugin:3.8.1:build-classpath \
            -DincludeScope=runtime -Dmdep.outputFile="$PWD/$core/runtime.cp"
        cp=$(cat "$core/runtime.cp")
        "$JAVA8_HOME/bin/javac" -encoding UTF-8 -cp "$cp" -d "$core" .github/ci/java8/CoreJava8Smoke.java
        "$JAVA8_HOME/bin/java" -cp "$core:$cp" CoreJava8Smoke
        ;;
    *)
        echo "用法: bash $0 {boot2|boot3|boot4|java8}" >&2
        exit 2
        ;;
esac

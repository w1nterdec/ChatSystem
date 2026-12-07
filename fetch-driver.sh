#!/usr/bin/env bash
# 自动下载 SQLite JDBC 驱动到 lib 目录（Linux/macOS）
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
LIB_DIR="$ROOT/lib"
DRIVER_VERSION="3.42.0.0"
JAR_NAME="sqlite-jdbc-${DRIVER_VERSION}.jar"
URL="https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/${DRIVER_VERSION}/${JAR_NAME}"

mkdir -p "$LIB_DIR"

if compgen -G "$LIB_DIR/sqlite-jdbc*.jar" > /dev/null; then
    echo "已存在 SQLite 驱动: $(basename "$LIB_DIR"/sqlite-jdbc*.jar)"
    exit 0
fi

echo "正在下载 SQLite JDBC 驱动..."
if command -v curl > /dev/null 2>&1; then
    curl -fsSL -o "$LIB_DIR/$JAR_NAME" "$URL"
else
    wget -q -O "$LIB_DIR/$JAR_NAME" "$URL"
fi
echo "下载完成: $LIB_DIR/$JAR_NAME"

#!/usr/bin/env bash
# 编译全部源码（Linux/macOS）
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
SRC="$ROOT/src"
OUT="$ROOT/out"
LIB="$ROOT/lib"

rm -rf "$OUT"
mkdir -p "$OUT"

echo "正在编译..."
# shellcheck disable=SC2046
javac -encoding UTF-8 -cp "$LIB/*" -d "$OUT" $(find "$SRC" -name '*.java')
echo "编译成功，输出目录: $OUT"

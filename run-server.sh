#!/usr/bin/env bash
# 启动服务器（Linux/macOS），可传端口参数，默认 8888
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
java -cp "$ROOT/out:$ROOT/lib/*" chat.server.ChatServer "$@"

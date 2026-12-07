#!/usr/bin/env bash
# 启动客户端（Linux/macOS）
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
java -cp "$ROOT/out:$ROOT/lib/*" chat.client.ClientUI

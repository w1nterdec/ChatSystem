<div align="center">

# 多人在线聊天系统 · ChatSystem

**基于 Java Socket + 多线程 + JDBC(SQLite) 的多人在线聊天系统**

![Java](https://img.shields.io/badge/Java-11%2B-ED8B00?logo=java&logoColor=white) ![Socket](https://img.shields.io/badge/Socket-TCP-4B8BBE) ![SQLite](https://img.shields.io/badge/SQLite-JDBC-003B57?logo=sqlite&logoColor=white) ![Multi-thread](https://img.shields.io/badge/Multi--thread-8E6BBE)

群聊私聊 · 文件传输 · 消息持久化 · 密码加盐哈希

[功能](#功能) · [快速开始](#快速开始) · [目录结构](#目录结构) · [核心技术](#核心技术) · [自动化测试](#自动化测试) · [安全设计](#安全设计)

</div>

---

一款基于 **Java Socket + 多线程 + JDBC(SQLite)** 的课程项目，覆盖注册登录、群聊、私聊、文件传输与历史记录。账号与聊天记录持久化在嵌入式 SQLite 数据库中，密码以随机盐 + SHA-256 摘要存储，不存明文。

## 功能

- **用户注册 / 登录 / 登出**：账号持久化存储于 SQLite，密码加盐哈希；关闭窗口自动登出。
- **群聊**：登录用户向所有在线用户广播消息。
- **私聊**：选择在线用户一对一私聊；对方不在线时服务器明确回执，消息不会静默丢失。
- **文件传输**：向指定在线用户发送文件（≤10MB），服务器保存副本并记录元数据，大小限制由服务端独立校验。
- **在线用户列表**：实时查看当前在线用户。
- **历史记录查询**：查看群聊或与某用户的私聊历史（最近 50 条），内容含特殊字符也能正确解析。

## 目录结构

```
ChatSystem/
├── src/chat/
│   ├── common/      # 消息协议（Message / MessageType / User）
│   ├── server/      # 服务器端（ChatServer / ClientHandler / ServerDB）
│   ├── client/      # 客户端（ChatClient / ClientUI）
│   └── util/        # 工具类（DBUtil / PasswordUtil）
├── test/            # 端到端冒烟测试与数据库核验
├── lib/             # SQLite JDBC 驱动 jar（需自行下载，不入库）
├── build.ps1 / build.sh              # 编译脚本（Windows / Linux·macOS）
├── fetch-driver.ps1 / fetch-driver.sh    # 下载驱动
├── run-server.ps1 / run-server.sh        # 启动服务器
├── run-client.ps1 / run-client.sh        # 启动客户端
└── README.md
```

## 核心技术

| 技术 | 体现 |
|---|---|
| 多线程 | 服务器为每个客户端连接创建独立 `ClientHandler` 线程；客户端独立接收线程，与 UI 线程分离 |
| 网络编程 | 基于 `ServerSocket` / `Socket` + `ObjectStream` 的 TCP 通信 |
| 数据库编程 | JDBC + SQLite，存储用户、消息、文件记录 |

## 快速开始

### Linux / macOS（含 WSL2）

```bash
# 1. 下载 SQLite 驱动到 lib/
./fetch-driver.sh

# 2. 编译
./build.sh

# 3. 启动服务器（新开一个终端）；可加端口参数，如 ./run-server.sh 9000
./run-server.sh

# 4. 启动客户端（可开多个）
./run-client.sh
```

### Windows PowerShell

```powershell
# 1. 下载驱动  2. 编译  3. 启动服务器  4. 启动客户端
.\fetch-driver.ps1
.\build.ps1
.\run-server.ps1
.\run-client.ps1
```

### 手动编译

```bash
# Linux / macOS（Windows 请将 classpath 分隔符 : 改为 ;）
javac -encoding UTF-8 -cp "lib/*" -d out $(find src -name '*.java')
java -cp "out:lib/*" chat.server.ChatServer
java -cp "out:lib/*" chat.client.ClientUI
```

## 使用说明

1. 先启动服务器，再启动一个或多个客户端。
2. 在登录界面点击“注册”创建账号，再点击“登录”。
3. 登录后：输入框直接回车为**群聊**；左侧选中某用户切换为**私聊**；“发送文件”向当前私聊目标发文件；“历史记录”查看历史消息；“刷新列表”更新在线用户。

## 数据库说明

运行后在当前目录生成 `chat.db`，包含三张表：

- `users(username, password, salt, nickname)`：`password` 保存 SHA-256 摘要，`salt` 保存每个用户独立的随机盐。
- `messages(id, msg_type, sender, receiver, content, timestamp)`
- `file_records(id, sender, receiver, file_name, file_size, timestamp)`

数据库启用 WAL 日志模式并设置 `busy_timeout`，降低多线程并发写入的锁冲突。服务器接收的文件副本保存在 `received_files/` 目录。

## 自动化测试

`test/` 提供无界面的端到端测试与数据库核验，适合无显示器的服务器 / CI 环境：

```bash
./build.sh                                   # 先编译主程序

# 隔离目录启动服务器（专用端口）
mkdir -p test-run && cd test-run
java -cp ../out:../lib/* chat.server.ChatServer 8911 &
cd ..

# 冒烟测试：20 项断言，覆盖鉴权 / 群聊 / 私聊 / 离线回执 / 特殊字符 / 文件 / 大小限制
javac -encoding UTF-8 -cp "out:lib/*" -d test-out test/SmokeTest.java
java -cp "out:lib/*:test-out" SmokeTest 8911

# 数据库核验：确认明文不落库、哈希可校验
javac -encoding UTF-8 -cp "out:lib/*" -d test-out test/DbCheck.java
java -cp "out:lib/*:test-out" DbCheck test-run/chat.db
```

## 安全设计

- **密码加盐哈希**：注册时为每个用户生成随机盐，使用 SHA-256 摘要存储；登录时重新摘要并做恒定时间比较。真实生产环境建议进一步改用 PBKDF2 / bcrypt / scrypt 等慢哈希算法。
- **服务端鉴权**：未登录连接只能执行注册 / 登录，无法伪造聊天消息。
- **服务端独立校验**：文件大小、接收者有效性均在服务器再次检查，不依赖客户端自觉。

## 已知缺口

- 未实现离线消息投递：私聊目标离线时消息直接拒绝，不会在对方下次登录时补推。
- 通信与文件传输基于 Java 原生序列化，未做加密与版本兼容设计，仅限可信内网的教学演示，不适合公网生产环境。
- 无单元测试框架，自动化验证以端到端断言程序形式提供（`test/`）。

## 变更记录

1. 修复源码目录与 `package` 声明不匹配导致无法编译的问题，重建标准 `src/chat/...` 结构。
2. 新增 Linux/macOS（含 WSL2）的 `build/run/fetch-driver` 脚本。
3. 修复历史记录分隔符解析错乱（改为 URL 编码）、客户端文件读取不完整（改为 `readAllBytes`）。
4. 私聊 / 文件发给离线用户时给出明确回执；新增服务端鉴权与文件大小、接收者校验。
5. 密码由明文改为随机盐 + SHA-256 哈希；数据库启用 WAL 与 `busy_timeout`。
6. 服务器支持优雅停机（Shutdown Hook），客户端关闭窗口自动登出；统一上 / 下线通知展示名。

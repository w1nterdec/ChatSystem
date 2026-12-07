# 多人在线聊天系统

基于 Java Socket + 多线程 + JDBC(SQLite) 实现的多人在线聊天系统。

## 功能概览

- **用户注册 / 登录 / 登出**：账号持久化存储于 SQLite 数据库，密码加盐哈希存储。
- **群聊**：登录用户可向所有在线用户广播消息。
- **私聊**：选择在线用户后进行一对一私聊；对方不在线时服务器明确回执，消息不会静默丢失。
- **文件传输**：向指定在线用户发送文件（≤10MB），服务器保存副本并记录元数据（大小限制由服务端独立校验）。
- **在线用户列表**：实时查看当前在线用户。
- **历史记录查询**：查看群聊或与某用户的私聊历史（最近 50 条），内容含特殊字符也能正确解析。

## 三项核心技术

| 技术 | 体现 |
|------|------|
| 多线程 | 服务器为每个客户端连接创建独立 `ClientHandler` 线程；客户端独立接收线程 |
| 网络编程 | 基于 `ServerSocket`/`Socket` + `ObjectStream` 的 TCP 通信 |
| 数据库编程 | JDBC + SQLite，存储用户、消息、文件记录 |

## 目录结构

```
ChatSystem/
├── src/
│   └── chat/
│       ├── common/      # 消息协议（Message/MessageType/User）
│       ├── server/      # 服务器端（ChatServer/ClientHandler/ServerDB）
│       ├── client/      # 客户端（ChatClient/ClientUI）
│       └── util/        # 工具类（DBUtil/PasswordUtil）
├── lib/                 # SQLite JDBC 驱动 jar（需自行下载）
├── build.ps1 / build.sh           # 编译脚本（Windows / Linux·macOS）
├── fetch-driver.ps1 / fetch-driver.sh  # 下载驱动脚本
├── run-server.ps1 / run-server.sh      # 启动服务器
├── run-client.ps1 / run-client.sh      # 启动客户端
└── README.md
```

## 准备工作：获取 SQLite JDBC 驱动

1. 下载 `sqlite-jdbc-x.x.x.jar`（推荐 3.36.0.3 或以上）：
   - 下载地址：https://github.com/xerial/sqlite-jdbc/releases
   - 或使用 Maven 中央仓库：https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/
2. 将 jar 文件放入 `lib/` 目录。

也可用脚本自动下载（见下方“快速开始”）。

## 快速开始（Windows PowerShell）

```powershell
# 1. 自动下载 SQLite 驱动到 lib/
.\fetch-driver.ps1

# 2. 编译
.\build.ps1

# 3. 启动服务器（新开一个终端）
.\run-server.ps1

# 4. 启动客户端（可开多个）
.\run-client.ps1
```

## 快速开始（Linux / macOS，含 WSL2）

```bash
# 1. 自动下载 SQLite 驱动到 lib/
./fetch-driver.sh

# 2. 编译
./build.sh

# 3. 启动服务器（新开一个终端）；可加端口参数，如 ./run-server.sh 9000
./run-server.sh

# 4. 启动客户端（可开多个）
./run-client.sh
```

## 手动编译与运行

```bash
# Linux / macOS 编译（Windows 请将 classpath 分隔符 : 改为 ;）
javac -encoding UTF-8 -cp "lib/*" -d out $(find src -name '*.java')

# 启动服务器
java -cp "out:lib/*" chat.server.ChatServer

# 启动客户端
java -cp "out:lib/*" chat.client.ClientUI
```

## 使用说明

1. 先启动服务器，再启动一个或多个客户端。
2. 在客户端登录界面点击“注册”创建账号，再点击“登录”。
3. 登录后：
   - 直接在输入框输入文字回车即为**群聊**。
   - 在左侧“在线用户”列表选中某用户，则切换为**私聊**该用户。
   - 点击“发送文件”向当前私聊目标发送文件。
   - 点击“历史记录”查看当前会话的历史消息。
   - 点击“刷新列表”刷新在线用户。
   - 直接关闭窗口会自动登出并断开连接。

## 数据库说明

运行后会在当前目录生成 `chat.db`（SQLite 数据文件），包含三张表：

- `users(username, password, salt, nickname)`：`password` 保存 SHA-256 摘要，`salt` 保存每个用户独立的随机盐，**不存明文密码**。
- `messages(id, msg_type, sender, receiver, content, timestamp)`
- `file_records(id, sender, receiver, file_name, file_size, timestamp)`

数据库启用 WAL 日志模式并设置 `busy_timeout`，降低多线程并发写入时的锁冲突。
服务器接收的文件副本保存在 `received_files/` 目录。

## 自动化测试

`test/` 目录提供无界面的端到端测试与数据库核验，适合无显示器的服务器/CI 环境：

```bash
# 1. 先编译主程序
./build.sh

# 2. 在隔离目录启动服务器（使用专用端口）
mkdir -p test-run && cd test-run
java -cp ../out:../lib/* chat.server.ChatServer 8911 &
cd ..

# 3. 编译并运行冒烟测试（20 项断言，覆盖鉴权/群聊/私聊/离线回执/特殊字符/文件/大小限制）
javac -encoding UTF-8 -cp "out:lib/*" -d test-out test/SmokeTest.java
java -cp "out:lib/*:test-out" SmokeTest 8911

# 4. 数据库核验（确认明文不落库、哈希可校验）
javac -encoding UTF-8 -cp "out:lib/*" -d test-out test/DbCheck.java
java -cp "out:lib/*:test-out" DbCheck test-run/chat.db
```

## 安全设计

- **密码加盐哈希**：注册时为每个用户生成随机盐，使用 SHA-256 摘要存储；登录时重新摘要并做恒定时间比较。真实生产环境建议进一步改用 PBKDF2 / bcrypt / scrypt 等慢哈希算法。
- **服务端鉴权**：未登录连接只能执行注册/登录，无法伪造聊天消息。
- **服务端独立校验**：文件大小、接收者有效性均在服务器再次检查，不依赖客户端自觉。

## 本次完善内容

1. 修复源码目录与 `package` 声明不匹配导致无法编译的问题，重建标准 `src/chat/...` 结构。
2. 新增 Linux/macOS（含 WSL2）的 `build/run/fetch-driver` 脚本。
3. 修复历史记录用 `|`、`;` 拼接时，消息内容含这些字符会解析错乱的问题（改为 URL 编码）。
4. 修复客户端 `read()` 可能读不满文件导致文件损坏的问题（改为 `readAllBytes`）。
5. 私聊/文件发给离线用户时给出明确错误回执，不再静默丢失。
6. 新增服务端鉴权与文件大小/接收者校验。
7. 密码由明文存储改为随机盐 + SHA-256 哈希。
8. 数据库启用 WAL 与 `busy_timeout`，缓解并发写锁冲突。
9. 服务器支持优雅停机（Shutdown Hook），客户端关闭窗口自动登出。
10. 统一上/下线通知的展示名格式。

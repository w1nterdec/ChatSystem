# 启动服务器
$root = $PSScriptRoot
java -cp "$root\out;$root\lib\*" chat.server.ChatServer $args

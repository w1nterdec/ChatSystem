package chat.server;

import chat.common.Message;
import chat.common.MessageType;
import chat.common.User;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 客户端连接处理线程。
 * <p>
 * 服务器为每个接入的客户端创建一个本类实例并独立线程运行（多线程核心），
 * 负责读取该客户端发送的消息、解析类型、执行相应业务逻辑，并按需转发给其他客户端。
 * <p>
 * 处理的消息类型包括：注册、登录、登出、群聊、私聊、文件传输、在线列表、历史记录。
 */
public class ClientHandler extends Thread {

    /** 文件大小上限（10MB），服务端必须独立校验，不能只依赖客户端限制 */
    private static final int MAX_FILE_SIZE = 10 * 1024 * 1024;

    private final Socket socket;
    private final ChatServer server;
    private ObjectInputStream ois;
    private ObjectOutputStream oos;
    private volatile boolean connected;

    /** 当前连接已登录的用户名 */
    private String currentUser;
    /** 当前连接已登录用户的昵称 */
    private String currentNickname;

    public ClientHandler(Socket socket, ChatServer server) {
        this.socket = socket;
        this.server = server;
        this.connected = true;
    }

    @Override
    public void run() {
        try {
            // 注意：先创建输出流再创建输入流，避免双方同时创建输入流造成死锁
            oos = new ObjectOutputStream(socket.getOutputStream());
            oos.flush();
            ois = new ObjectInputStream(socket.getInputStream());

            while (connected) {
                Message msg = (Message) ois.readObject();
                handle(msg);
            }
        } catch (java.io.EOFException e) {
            // 客户端正常关闭连接
        } catch (Exception e) {
            if (connected) {
                System.err.println("[ClientHandler] 连接异常: " + e.getMessage());
            }
        } finally {
            cleanup();
        }
    }

    /** 处理收到的消息 */
    private void handle(Message msg) throws IOException {
        // 鉴权：未登录的连接只允许注册或登录，其余请求一律拒绝，防止匿名连接伪造消息
        if (currentUser == null
                && msg.getType() != MessageType.REGISTER
                && msg.getType() != MessageType.LOGIN) {
            send(new Message(MessageType.ERROR, "server", null, "请先登录后再操作"));
            return;
        }
        switch (msg.getType()) {
            case REGISTER:
                handleRegister(msg);
                break;
            case LOGIN:
                handleLogin(msg);
                break;
            case LOGOUT:
                handleLogout();
                break;
            case GROUP_MSG:
                handleGroupMsg(msg);
                break;
            case PRIVATE_MSG:
                handlePrivateMsg(msg);
                break;
            case FILE_TRANSFER:
                handleFileTransfer(msg);
                break;
            case USER_LIST:
                handleUserList();
                break;
            case HISTORY:
                handleHistory(msg);
                break;
            default:
                send(new Message(MessageType.ERROR, "server", null, "未知消息类型"));
        }
    }

    /** 处理注册 */
    private void handleRegister(Message msg) throws IOException {
        String[] parts = msg.getContent().split("\\|");
        if (parts.length < 3) {
            send(new Message(MessageType.REGISTER_RESP, "server", null, "FAIL|注册信息不完整"));
            return;
        }
        User u = new User(parts[0], parts[1], parts[2]);
        boolean ok = ServerDB.register(u);
        String resp = ok ? "OK|注册成功" : "FAIL|用户名已存在";
        send(new Message(MessageType.REGISTER_RESP, "server", null, resp));
    }

    /** 处理登录 */
    private void handleLogin(Message msg) throws IOException {
        String[] parts = msg.getContent().split("\\|");
        if (parts.length < 2) {
            send(new Message(MessageType.LOGIN_RESP, "server", null, "FAIL|登录信息不完整"));
            return;
        }
        String username = parts[0];
        String password = parts[1];

        if (server.isOnline(username)) {
            send(new Message(MessageType.LOGIN_RESP, "server", null, "FAIL|该用户已登录"));
            return;
        }
        User u = ServerDB.login(username, password);
        if (u == null) {
            send(new Message(MessageType.LOGIN_RESP, "server", null, "FAIL|用户名或密码错误"));
            return;
        }
        this.currentUser = username;
        this.currentNickname = u.getNickname();
        server.addOnline(username, this);
        send(new Message(MessageType.LOGIN_RESP, "server", null, "OK|" + u.getNickname()));

        // 广播上线通知
        Message notify = new Message(MessageType.SYSTEM_MSG, "server", null,
                displayName() + " 上线了");
        server.broadcast(notify);
        System.out.println("[服务器] 用户登录: " + username);
    }

    /** 处理登出 */
    private void handleLogout() throws IOException {
        if (currentUser != null) {
            server.removeOnline(currentUser);
            Message notify = new Message(MessageType.SYSTEM_MSG, "server", null, displayName() + " 下线了");
            server.broadcast(notify);
            System.out.println("[服务器] 用户登出: " + currentUser);
        }
        connected = false;
    }

    /** 统一的用户展示名：昵称(用户名)，昵称缺失时退化为用户名 */
    private String displayName() {
        if (currentNickname == null || currentNickname.isEmpty()) {
            return currentUser;
        }
        return currentNickname + "(" + currentUser + ")";
    }

    /** 处理群聊消息 */
    private void handleGroupMsg(Message msg) throws IOException {
        msg.setSender(currentUser);
        // 持久化到数据库
        ServerDB.saveMessage(msg);
        // 广播给所有在线用户
        server.broadcast(msg);
        System.out.println("[服务器] 群聊消息 <" + currentUser + ">: " + msg.getContent());
    }

    /** 处理私聊消息 */
    private void handlePrivateMsg(Message msg) throws IOException {
        msg.setSender(currentUser);
        String to = msg.getReceiver();
        if (to == null || to.equals(currentUser)) {
            send(new Message(MessageType.ERROR, "server", null, "私聊目标无效"));
            return;
        }
        if (!server.isOnline(to)) {
            // 对方不在线时消息无法送达，明确回执而不是静默丢弃
            send(new Message(MessageType.ERROR, "server", null, "用户 " + to + " 不在线，消息未送达"));
            return;
        }
        ServerDB.saveMessage(msg);
        // 发给接收者
        server.sendTo(to, msg);
        // 同时回显给发送者（便于客户端显示）
        send(msg);
        System.out.println("[服务器] 私聊消息 <" + currentUser + " -> " + to + ">: " + msg.getContent());
    }

    /** 处理文件传输 */
    private void handleFileTransfer(Message msg) throws IOException {
        msg.setSender(currentUser);
        String to = msg.getReceiver();
        if (to == null || to.equals(currentUser)) {
            send(new Message(MessageType.ERROR, "server", null, "文件接收者无效"));
            return;
        }
        if (!server.isOnline(to)) {
            send(new Message(MessageType.ERROR, "server", null, "用户 " + to + " 不在线，文件未发送"));
            return;
        }
        byte[] data = msg.getFileBytes();
        if (data == null || data.length == 0) {
            send(new Message(MessageType.ERROR, "server", null, "文件内容为空"));
            return;
        }
        if (data.length > MAX_FILE_SIZE) {
            // 服务端独立执行大小限制，防止绕过客户端直接发包
            send(new Message(MessageType.ERROR, "server", null, "文件过大（限制 10MB），已拒绝"));
            return;
        }
        // 服务器端保存一份副本到 received_files 目录
        try {
            File dir = new File("received_files");
            if (!dir.exists()) {
                dir.mkdirs();
            }
            String saveName = System.currentTimeMillis() + "_" + msg.getFileName();
            try (FileOutputStream fos = new FileOutputStream(new File(dir, saveName))) {
                fos.write(data);
            }
            ServerDB.saveFileRecord(currentUser, to, msg.getFileName(),
                    data.length, msg.getTimestamp());
        } catch (Exception e) {
            System.err.println("[服务器] 保存文件副本失败: " + e.getMessage());
        }
        // 转发给接收者
        server.sendTo(to, msg);
        // 回执给发送者
        send(new Message(MessageType.SYSTEM_MSG, "server", null,
                "文件 " + msg.getFileName() + " 已发送给 " + to));
        System.out.println("[服务器] 文件传输 <" + currentUser + " -> " + to + ">: " + msg.getFileName());
    }

    /** 处理在线列表请求 */
    private void handleUserList() throws IOException {
        List<String> names = new ArrayList<>(server.getOnlineUsernames());
        StringBuilder sb = new StringBuilder();
        for (String n : names) {
            sb.append(n).append(",");
        }
        send(new Message(MessageType.USER_LIST_RESP, "server", null, sb.toString()));
    }

    /** 处理历史记录请求 */
    private void handleHistory(Message msg) throws IOException {
        // content 格式: "GROUP" 或 "PRIVATE|对方用户名"
        String content = msg.getContent();
        List<Message> history;
        if (content.startsWith("GROUP")) {
            history = ServerDB.queryHistory(MessageType.GROUP_MSG, currentUser, null, 50);
        } else {
            String peer = content.substring(content.indexOf('|') + 1);
            history = ServerDB.queryHistory(MessageType.PRIVATE_MSG, currentUser, peer, 50);
        }
        // 将历史列表序列化为一条响应消息。
        // 每个字段先做 URL 编码，保证消息内容中即使含有 | ; 或换行也不会破坏分隔结构
        StringBuilder sb = new StringBuilder();
        for (Message m : history) {
            sb.append(enc(m.getSender())).append("|")
              .append(enc(m.getReceiver())).append("|")
              .append(enc(m.getContent())).append("|")
              .append(m.getTimestamp()).append(";");
        }
        send(new Message(MessageType.HISTORY_RESP, "server", null, sb.toString()));
    }

    /** 对历史记录字段做 URL 编码，null 按空串处理 */
    private static String enc(String value) {
        if (value == null) {
            return "";
        }
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /** 向该客户端发送消息 */
    public void send(Message msg) {
        try {
            synchronized (oos) {
                oos.writeObject(msg);
                oos.flush();
            }
        } catch (IOException e) {
            connected = false;
        }
    }

    /** 主动断开连接 */
    public void disconnect() {
        connected = false;
        try {
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
        } catch (IOException ignored) {
        }
    }

    /** 清理资源 */
    private void cleanup() {
        if (currentUser != null) {
            server.removeOnline(currentUser);
            Message notify = new Message(MessageType.SYSTEM_MSG, "server", null, displayName() + " 下线了");
            server.broadcast(notify);
        }
        disconnect();
        System.out.println("[服务器] 连接断开: " + socket.getRemoteSocketAddress());
    }
}

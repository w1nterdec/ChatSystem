package chat.server;

import chat.common.Message;
import chat.common.MessageType;
import chat.common.User;
import chat.util.DBUtil;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Collections;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 聊天服务器主类。
 * <p>
 * 职责：
 * <ol>
 *   <li>监听指定端口，接受客户端 Socket 连接（网络编程）</li>
 *   <li>为每个客户端连接创建独立的处理线程 {@link ClientHandler}（多线程）</li>
 *   <li>维护在线用户与其输出流的映射，支持消息转发</li>
 *   <li>启动时初始化数据库表结构（数据库编程）</li>
 * </ol>
 * <p>
 * 使用 {@link ConcurrentHashMap} 存储在线用户，保证多线程并发访问的安全性。
 */
public class ChatServer {

    /** 监听端口 */
    private final int port;
    /** 服务端监听 Socket，提升为字段以便停机时关闭 */
    private ServerSocket serverSocket;
    /** 在线用户输出流映射：username -> ClientHandler */
    private final Map<String, ClientHandler> onlineClients = new ConcurrentHashMap<>();
    /** 服务器是否运行中 */
    private volatile boolean running;

    public ChatServer(int port) {
        this.port = port;
    }

    /** 启动服务器 */
    public void start() {
        running = true;
        // 初始化数据库
        DBUtil.initSchema();

        try {
            serverSocket = new ServerSocket(port);
            System.out.println("[服务器] 已启动，监听端口: " + port);
            System.out.println("[服务器] 等待客户端连接...");

            while (running) {
                Socket socket = serverSocket.accept();
                System.out.println("[服务器] 新连接来自: " + socket.getRemoteSocketAddress());
                // 为每个客户端创建独立处理线程
                ClientHandler handler = new ClientHandler(socket, this);
                handler.start();
            }
        } catch (IOException e) {
            if (running) {
                System.err.println("[服务器] 启动/运行异常: " + e.getMessage());
            }
        } finally {
            closeServerSocket();
        }
        System.out.println("[服务器] 已停止。");
    }

    /** 停止服务器 */
    public void stop() {
        running = false;
        synchronized (onlineClients) {
            for (ClientHandler h : onlineClients.values()) {
                h.disconnect();
            }
            onlineClients.clear();
        }
        // 关闭监听 Socket，使阻塞在 accept() 的主线程退出
        closeServerSocket();
    }

    /** 安全关闭 ServerSocket */
    private void closeServerSocket() {
        if (serverSocket != null && !serverSocket.isClosed()) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
        }
    }

    /** 用户上线，注册其处理器 */
    public void addOnline(String username, ClientHandler handler) {
        onlineClients.put(username, handler);
    }

    /** 用户下线 */
    public void removeOnline(String username) {
        onlineClients.remove(username);
    }

    /** 判断用户是否在线 */
    public boolean isOnline(String username) {
        return onlineClients.containsKey(username);
    }

    /** 获取所有在线用户名 */
    public Set<String> getOnlineUsernames() {
        return Collections.unmodifiableSet(onlineClients.keySet());
    }

    /** 根据用户名获取其处理器（用于私聊/文件转发） */
    public ClientHandler getHandler(String username) {
        return onlineClients.get(username);
    }

    /**
     * 向所有在线用户广播消息（群聊）。
     */
    public void broadcast(Message msg) {
        Iterator<Map.Entry<String, ClientHandler>> it = onlineClients.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, ClientHandler> e = it.next();
            try {
                e.getValue().send(msg);
            } catch (Exception ex) {
                // 发送失败说明该连接已失效，移除映射并主动断开，触发其资源清理
                it.remove();
                e.getValue().disconnect();
            }
        }
    }

    /** 发送系统通知给指定用户 */
    public void sendTo(String username, Message msg) {
        ClientHandler h = onlineClients.get(username);
        if (h != null) {
            h.send(msg);
        }
    }

    /** 主入口，默认端口 8888 */
    public static void main(String[] args) {
        int port = 8888;
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException ignored) {
            }
        }
        ChatServer server = new ChatServer(port);
        // 注册优雅停机钩子：Ctrl+C / kill 时断开所有客户端并关闭监听 Socket
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("[服务器] 收到停机信号，正在关闭...");
            server.stop();
        }, "shutdown-hook"));
        server.start();
    }
}

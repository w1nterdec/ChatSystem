package chat.client;

import chat.common.Message;
import chat.common.MessageType;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.util.function.Consumer;

/**
 * 客户端网络通信层。
 * <p>
 * 负责与服务器建立 Socket 连接、发送消息、在独立线程中接收服务器推送的消息
 * 并通过回调 {@link Consumer} 交给 UI 层处理（多线程：接收线程与 UI 线程分离）。
 */
public class ChatClient {

    private Socket socket;
    private ObjectOutputStream oos;
    private ObjectInputStream ois;
    private volatile boolean connected;
    private ReceiveThread receiveThread;

    /** 收到消息时的回调（由 UI 设置） */
    private Consumer<Message> onMessage;

    /** 连接状态变化回调 */
    private Consumer<Boolean> onConnectionChange;

    public void setOnMessage(Consumer<Message> onMessage) {
        this.onMessage = onMessage;
    }

    public void setOnConnectionChange(Consumer<Boolean> onConnectionChange) {
        this.onConnectionChange = onConnectionChange;
    }

    /**
     * 连接服务器。
     * @return true 连接成功
     */
    public boolean connect(String host, int port) {
        try {
            socket = new Socket(host, port);
            oos = new ObjectOutputStream(socket.getOutputStream());
            oos.flush();
            ois = new ObjectInputStream(socket.getInputStream());
            connected = true;
            receiveThread = new ReceiveThread();
            receiveThread.start();
            if (onConnectionChange != null) {
                onConnectionChange.accept(true);
            }
            return true;
        } catch (IOException e) {
            System.err.println("[客户端] 连接服务器失败: " + e.getMessage());
            return false;
        }
    }

    /** 发送消息 */
    public void send(Message msg) {
        if (!connected) {
            return;
        }
        try {
            synchronized (oos) {
                oos.writeObject(msg);
                oos.flush();
            }
        } catch (IOException e) {
            System.err.println("[客户端] 发送失败: " + e.getMessage());
            disconnect();
        }
    }

    /** 断开连接 */
    public void disconnect() {
        if (!connected) {
            return;
        }
        connected = false;
        try {
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
        } catch (IOException ignored) {
        }
        if (onConnectionChange != null) {
            onConnectionChange.accept(false);
        }
    }

    public boolean isConnected() {
        return connected;
    }

    /**
     * 消息接收线程，持续从服务器读取消息并回调 UI。
     */
    private class ReceiveThread extends Thread {
        @Override
        public void run() {
            try {
                while (connected) {
                    Message msg = (Message) ois.readObject();
                    if (onMessage != null) {
                        onMessage.accept(msg);
                    }
                }
            } catch (Exception e) {
                if (connected) {
                    System.err.println("[客户端] 接收消息异常: " + e.getMessage());
                }
            } finally {
                disconnect();
            }
        }
    }
}

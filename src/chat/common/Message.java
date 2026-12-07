package chat.common;

import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * 消息实体类，客户端与服务器之间通过 Socket 传输的统一数据载体。
 * <p>
 * 实现 {@link Serializable} 以支持 ObjectInputStream/ObjectOutputStream 直接读写对象。
 * 一条消息包含类型、发送者、接收者、文本内容、时间戳，以及文件传输所需的文件名与字节数据。
 */
public class Message implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 消息类型 */
    private MessageType type;
    /** 发送者用户名 */
    private String sender;
    /** 接收者用户名；为 null 表示群聊或无明确接收者 */
    private String receiver;
    /** 文本内容 */
    private String content;
    /** 时间戳（毫秒） */
    private long timestamp;
    /** 文件名（仅文件传输时使用） */
    private String fileName;
    /** 文件字节数据（仅文件传输时使用） */
    private byte[] fileBytes;

    public Message() {
        this.timestamp = System.currentTimeMillis();
    }

    public Message(MessageType type) {
        this();
        this.type = type;
    }

    public Message(MessageType type, String sender, String receiver, String content) {
        this(type);
        this.sender = sender;
        this.receiver = receiver;
        this.content = content;
    }

    public MessageType getType() {
        return type;
    }

    public void setType(MessageType type) {
        this.type = type;
    }

    public String getSender() {
        return sender;
    }

    public void setSender(String sender) {
        this.sender = sender;
    }

    public String getReceiver() {
        return receiver;
    }

    public void setReceiver(String receiver) {
        this.receiver = receiver;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public byte[] getFileBytes() {
        return fileBytes;
    }

    public void setFileBytes(byte[] fileBytes) {
        this.fileBytes = fileBytes;
    }

    /** 格式化时间戳为可读字符串 */
    public String formatTime() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date(timestamp));
    }

    @Override
    public String toString() {
        return "Message{" + "type=" + type + ", sender=" + sender + ", receiver=" + receiver
                + ", content=" + content + ", time=" + formatTime() + '}';
    }
}

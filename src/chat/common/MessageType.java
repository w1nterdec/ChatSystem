package chat.common;

/**
 * 消息类型枚举，定义客户端与服务器之间通信的所有消息类型。
 * <p>
 * 该协议基于 Java Socket + ObjectStream，使用 {@link Message} 对象进行传输，
 * 消息类型由本枚举标识，便于在收发两端统一解析处理。
 */
public enum MessageType {
    /** 客户端发起注册 */
    REGISTER,
    /** 注册结果响应 */
    REGISTER_RESP,
    /** 客户端发起登录 */
    LOGIN,
    /** 登录结果响应 */
    LOGIN_RESP,
    /** 客户端发起登出 */
    LOGOUT,
    /** 群聊消息 */
    GROUP_MSG,
    /** 私聊消息 */
    PRIVATE_MSG,
    /** 文件传输（私发文件） */
    FILE_TRANSFER,
    /** 请求在线用户列表 */
    USER_LIST,
    /** 在线用户列表响应 */
    USER_LIST_RESP,
    /** 请求历史聊天记录 */
    HISTORY,
    /** 历史记录响应 */
    HISTORY_RESP,
    /** 系统广播消息 */
    SYSTEM_MSG,
    /** 错误消息 */
    ERROR
}

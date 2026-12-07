package chat.server;

import chat.common.Message;
import chat.common.MessageType;
import chat.common.User;
import chat.util.DBUtil;
import chat.util.PasswordUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * 服务器端数据库访问对象（DAO），封装对用户表、消息表、文件记录表的增删查操作。
 * <p>
 * 所有方法均为静态，调用时获取连接、执行 SQL、释放资源，保证线程安全
 * （SQLite 在单连接串行访问下是线程安全的，每次调用使用独立连接）。
 */
public class ServerDB {

    /**
     * 注册新用户。
     * @return true 注册成功；false 用户名已存在
     */
    public static boolean register(User user) {
        if (exists(user.getUsername())) {
            return false;
        }
        // 为每个用户生成独立随机盐，数据库中只保存盐值与摘要，不保存明文密码
        String salt = PasswordUtil.generateSalt();
        String passwordHash = PasswordUtil.hash(user.getPassword(), salt);
        String sql = "INSERT INTO users(username, password, salt, nickname) VALUES(?, ?, ?, ?)";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setString(1, user.getUsername());
            ps.setString(2, passwordHash);
            ps.setString(3, salt);
            ps.setString(4, user.getNickname());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("[ServerDB] 注册失败: " + e.getMessage());
            return false;
        } finally {
            DBUtil.close(ps);
            DBUtil.close(conn);
        }
    }

    /** 判断用户名是否已存在 */
    public static boolean exists(String username) {
        String sql = "SELECT 1 FROM users WHERE username = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setString(1, username);
            rs = ps.executeQuery();
            return rs.next();
        } catch (SQLException e) {
            System.err.println("[ServerDB] 查询用户存在性失败: " + e.getMessage());
            return false;
        } finally {
            DBUtil.close(rs);
            DBUtil.close(ps);
            DBUtil.close(conn);
        }
    }

    /**
     * 用户登录校验：先按用户名取出盐值与摘要，再对输入密码重新摘要做比对。
     * @return 登录成功时返回 User 对象（不含密码）；用户不存在或密码错误均返回 null
     */
    public static User login(String username, String password) {
        String sql = "SELECT username, password, salt, nickname FROM users WHERE username = ?";
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setString(1, username);
            rs = ps.executeQuery();
            if (!rs.next()) {
                return null;
            }
            String salt = rs.getString("salt");
            String expectedHash = rs.getString("password");
            if (!PasswordUtil.matches(password, salt, expectedHash)) {
                return null;
            }
            User u = new User();
            u.setUsername(rs.getString("username"));
            u.setNickname(rs.getString("nickname"));
            u.setOnline(true);
            return u;
        } catch (SQLException e) {
            System.err.println("[ServerDB] 登录校验失败: " + e.getMessage());
            return null;
        } finally {
            DBUtil.close(rs);
            DBUtil.close(ps);
            DBUtil.close(conn);
        }
    }

    /**
     * 保存一条聊天消息到数据库。
     */
    public static void saveMessage(Message msg) {
        String sql = "INSERT INTO messages(msg_type, sender, receiver, content, timestamp) VALUES(?, ?, ?, ?, ?)";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setString(1, msg.getType().name());
            ps.setString(2, msg.getSender() == null ? "system" : msg.getSender());
            ps.setString(3, msg.getReceiver());
            ps.setString(4, msg.getContent());
            ps.setLong(5, msg.getTimestamp());
            ps.executeUpdate();
        } catch (SQLException e) {
            System.err.println("[ServerDB] 保存消息失败: " + e.getMessage());
        } finally {
            DBUtil.close(ps);
            DBUtil.close(conn);
        }
    }

    /**
     * 保存文件传输记录。
     */
    public static void saveFileRecord(String sender, String receiver, String fileName, long size, long timestamp) {
        String sql = "INSERT INTO file_records(sender, receiver, file_name, file_size, timestamp) VALUES(?, ?, ?, ?, ?)";
        Connection conn = null;
        PreparedStatement ps = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            ps.setString(1, sender);
            ps.setString(2, receiver);
            ps.setString(3, fileName);
            ps.setLong(4, size);
            ps.setLong(5, timestamp);
            ps.executeUpdate();
        } catch (SQLException e) {
            System.err.println("[ServerDB] 保存文件记录失败: " + e.getMessage());
        } finally {
            DBUtil.close(ps);
            DBUtil.close(conn);
        }
    }

    /**
     * 查询最近的历史消息（群聊或与某用户的私聊）。
     * @param type 消息类型 GROUP_MSG 或 PRIVATE_MSG
     * @param user1 当前用户
     * @param user2 私聊对方；群聊时为 null
     * @param limit 最多返回条数
     */
    public static List<Message> queryHistory(MessageType type, String user1, String user2, int limit) {
        List<Message> list = new ArrayList<>();
        String sql;
        if (type == MessageType.GROUP_MSG) {
            sql = "SELECT sender, content, timestamp FROM messages WHERE msg_type = 'GROUP_MSG' ORDER BY id DESC LIMIT ?";
        } else {
            sql = "SELECT sender, receiver, content, timestamp FROM messages WHERE msg_type = 'PRIVATE_MSG' "
                    + "AND ((sender = ? AND receiver = ?) OR (sender = ? AND receiver = ?)) ORDER BY id DESC LIMIT ?";
        }
        Connection conn = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        try {
            conn = DBUtil.getConnection();
            ps = conn.prepareStatement(sql);
            if (type == MessageType.GROUP_MSG) {
                ps.setInt(1, limit);
            } else {
                ps.setString(1, user1);
                ps.setString(2, user2);
                ps.setString(3, user2);
                ps.setString(4, user1);
                ps.setInt(5, limit);
            }
            rs = ps.executeQuery();
            while (rs.next()) {
                Message m = new Message(type);
                m.setSender(rs.getString("sender"));
                m.setContent(rs.getString("content"));
                m.setTimestamp(rs.getLong("timestamp"));
                if (type == MessageType.PRIVATE_MSG) {
                    m.setReceiver(rs.getString("receiver"));
                }
                list.add(m);
            }
            // 倒序返回，使最早的消息排在前面
            java.util.Collections.reverse(list);
        } catch (SQLException e) {
            System.err.println("[ServerDB] 查询历史记录失败: " + e.getMessage());
        } finally {
            DBUtil.close(rs);
            DBUtil.close(ps);
            DBUtil.close(conn);
        }
        return list;
    }
}

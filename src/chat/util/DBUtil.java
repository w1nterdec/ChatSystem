package chat.util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * 数据库工具类，封装 JDBC 连接管理与表初始化。
 * 使用 SQLite 作为嵌入式数据库，数据库文件默认为当前目录下的 chat.db。
 * 运行时需要 sqlite-jdbc 驱动 jar 在 classpath 中（详见 README）。
 * 本类集中管理数据库连接的获取与资源释放，体现 DAO/工具类的分层思想。
 */
public class DBUtil {

    /** SQLite JDBC 驱动类名 */
    private static final String DRIVER = "org.sqlite.JDBC";
    /** 数据库连接 URL */
    private static final String URL = "jdbc:sqlite:chat.db";

    static {
        try {
            Class.forName(DRIVER);
        } catch (ClassNotFoundException e) {
            System.err.println("[DBUtil] 未找到 SQLite JDBC 驱动，请将 sqlite-jdbc.jar 加入 classpath。");
            System.err.println("[DBUtil] 下载地址: https://github.com/xerial/sqlite-jdbc/releases");
            throw new RuntimeException("SQLite JDBC 驱动加载失败", e);
        }
    }

    /**
     * 获取数据库连接。
     * 这里统一设置 busy_timeout：并发写入时后来的写事务最多等待 3 秒，而不是立刻抛 database is locked。
     */
    public static Connection getConnection() throws SQLException {
        Connection conn = DriverManager.getConnection(URL);
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("PRAGMA busy_timeout = 3000");
        }
        return conn;
    }

    /**
     * 初始化数据库表结构。若表已存在则跳过（IF NOT EXISTS）。
     */
    public static void initSchema() {
        // password 列保存“盐值+SHA-256”摘要，salt 列保存每个用户独立的随机盐
        String sqlUsers = "CREATE TABLE IF NOT EXISTS users ("
                + "username VARCHAR(50) PRIMARY KEY,"
                + "password VARCHAR(100) NOT NULL,"
                + "salt VARCHAR(50) NOT NULL DEFAULT '',"
                + "nickname VARCHAR(50) NOT NULL)";

        String sqlMessages = "CREATE TABLE IF NOT EXISTS messages ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "msg_type VARCHAR(20) NOT NULL,"
                + "sender VARCHAR(50) NOT NULL,"
                + "receiver VARCHAR(50),"
                + "content TEXT,"
                + "timestamp BIGINT NOT NULL)";

        String sqlFiles = "CREATE TABLE IF NOT EXISTS file_records ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + "sender VARCHAR(50) NOT NULL,"
                + "receiver VARCHAR(50),"
                + "file_name VARCHAR(200) NOT NULL,"
                + "file_size BIGINT NOT NULL,"
                + "timestamp BIGINT NOT NULL)";

        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {
            // WAL 日志模式允许读写并发，降低多线程锁冲突（该设置持久化在数据库文件中）
            stmt.execute("PRAGMA journal_mode = WAL");
            stmt.execute(sqlUsers);
            stmt.execute(sqlMessages);
            stmt.execute(sqlFiles);
            System.out.println("[DBUtil] 数据库表初始化完成。");
        } catch (SQLException e) {
            System.err.println("[DBUtil] 数据库初始化失败: " + e.getMessage());
            throw new RuntimeException(e);
        }
    }

    /** 安全关闭 ResultSet */
    public static void close(ResultSet rs) {
        if (rs != null) {
            try { rs.close(); } catch (SQLException ignored) { }
        }
    }

    /** 安全关闭 PreparedStatement */
    public static void close(PreparedStatement ps) {
        if (ps != null) {
            try { ps.close(); } catch (SQLException ignored) { }
        }
    }

    /** 安全关闭 Connection */
    public static void close(Connection conn) {
        if (conn != null) {
            try { conn.close(); } catch (SQLException ignored) { }
        }
    }
}

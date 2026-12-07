import chat.util.PasswordUtil;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

/**
 * 数据库内容核验：确认密码以盐值+摘要形式存储、明文不落库，并统计各表记录数。
 */
public class DbCheck {

    public static void main(String[] args) throws Exception {
        String dbPath = args.length > 0 ? args[0] : "chat.db";
        try (Connection conn = DriverManager.getConnection("jdbc:sqlite:" + dbPath);
             Statement stmt = conn.createStatement()) {

            // 1. users 表核验
            System.out.println("[users]");
            try (ResultSet rs = stmt.executeQuery("SELECT username, password, salt, nickname FROM users")) {
                while (rs.next()) {
                    String username = rs.getString("username");
                    String hash = rs.getString("password");
                    String salt = rs.getString("salt");
                    String nickname = rs.getString("nickname");
                    // 明文密码 pw1/pw2 不应出现在存储中
                    boolean noPlain = !hash.contains("pw1") && !hash.contains("pw2");
                    // 用工具类反向校验：正确密码通过、错误密码拒绝
                    String inputPw = "alice".equals(username) ? "pw1" : "pw2";
                    boolean matchOk = PasswordUtil.matches(inputPw, salt, hash);
                    boolean rejectOk = !PasswordUtil.matches("wrong", salt, hash);
                    System.out.printf("  %s -> salt=%s hash=%s%n", username,
                            salt.substring(0, 8) + "...", hash.substring(0, 12) + "...");
                    if (!noPlain || !matchOk || !rejectOk || salt.isEmpty()) {
                        throw new RuntimeException("用户 " + username + " 密码存储校验失败");
                    }
                    System.out.printf("    明文不落库=%s 正确密码可校验=%s 错误密码被拒=%s%n",
                            noPlain, matchOk, rejectOk);
                    if (!nickname.isEmpty()) {
                        System.out.println("    nickname=" + nickname);
                    }
                }
            }

            // 2. 各表计数
            count(stmt, "messages");
            count(stmt, "file_records");

            // 3. 抽查文件记录内容
            System.out.println("[file_records 明细]");
            try (ResultSet rs = stmt.executeQuery(
                    "SELECT sender, receiver, file_name, file_size FROM file_records")) {
                while (rs.next()) {
                    System.out.printf("  %s -> %s: %s (%d bytes)%n",
                            rs.getString("sender"), rs.getString("receiver"),
                            rs.getString("file_name"), rs.getLong("file_size"));
                }
            }
            System.out.println("\n数据库核验通过。");
        }
    }

    static void count(Statement stmt, String table) throws Exception {
        try (ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM " + table)) {
            rs.next();
            System.out.println("[" + table + "] 记录数=" + rs.getInt(1));
        }
    }
}

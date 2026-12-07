package chat.util;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 密码安全工具类：采用“随机盐 + SHA-256 摘要”存储密码。
 * <ul>
 *   <li>每个用户使用独立随机盐，避免相同密码得到相同摘要，使彩虹表攻击失效；</li>
 *   <li>数据库只保存盐值与摘要，永远不保存原始密码；</li>
 *   <li>校验时用相同盐值重新摘要后做恒定时间比较。</li>
 * </ul>
 * 真实生产环境更推荐 PBKDF2 / bcrypt / scrypt 等慢哈希算法。
 */
public final class PasswordUtil {

    /** 盐值长度（字节） */
    private static final int SALT_LENGTH = 16;

    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordUtil() {
    }

    /** 生成随机盐，返回 Base64 字符串 */
    public static String generateSalt() {
        byte[] salt = new byte[SALT_LENGTH];
        RANDOM.nextBytes(salt);
        return Base64.getEncoder().encodeToString(salt);
    }

    /**
     * 用给定盐值对密码做 SHA-256 摘要。
     */
    public static String hash(String password, String salt) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(Base64.getDecoder().decode(salt));
            byte[] digest = md.digest(password.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 算法不可用", e);
        }
    }

    /**
     * 校验密码（恒定时间比较，避免计时侧信道）。
     */
    public static boolean matches(String password, String salt, String expectedHash) {
        if (salt == null || expectedHash == null) {
            return false;
        }
        return MessageDigest.isEqual(
                hash(password, salt).getBytes(java.nio.charset.StandardCharsets.UTF_8),
                expectedHash.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}

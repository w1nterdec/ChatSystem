package chat.common;

import java.io.Serializable;

/**
 * 用户实体类，表示系统中的一个用户。
 * 包含用户名、密码、昵称、在线状态等基本信息，用于注册、登录及在线列表展示。
 */
public class User implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 用户名（唯一） */
    private String username;
    /** 密码（仅用于登录传输；数据库中以盐值 + SHA-256 摘要存储，不落明文） */
    private String password;
    /** 昵称 */
    private String nickname;
    /** 是否在线 */
    private boolean online;

    public User() {
    }

    public User(String username, String password, String nickname) {
        this.username = username;
        this.password = password;
        this.nickname = nickname;
        this.online = false;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public boolean isOnline() {
        return online;
    }

    public void setOnline(boolean online) {
        this.online = online;
    }

    @Override
    public String toString() {
        return nickname + "(" + username + ")";
    }
}

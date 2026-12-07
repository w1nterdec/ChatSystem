package chat.client;

import chat.common.Message;
import chat.common.MessageType;

import javax.swing.*;
import javax.swing.border.TitledBorder;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * 客户端图形界面（Swing）。
 * <p>
 * 界面分为两个阶段：
 * <ol>
 *   <li>登录/注册面板：输入服务器地址、端口、用户名、密码、昵称</li>
 *   <li>主聊天面板：在线用户列表、群聊/私聊切换、消息显示、消息输入、文件发送、历史记录</li>
 * </ol>
 * UI 通过 {@link ChatClient} 与服务器通信，接收到的消息通过回调在事件分发线程（EDT）上更新界面。
 */
public class ClientUI extends JFrame {

    private final ChatClient client = new ChatClient();
    private String currentUsername;
    /** 待确认的登录用户名，服务器确认成功后才赋给 currentUsername */
    private String pendingUsername;
    private String currentNickname;
    /** 当前私聊目标，null 表示群聊 */
    private String privateTarget;

    // ---- 登录面板组件 ----
    private JTextField hostField;
    private JTextField portField;
    private JTextField userField;
    private JPasswordField passField;
    private JTextField nickField;

    // ---- 聊天面板组件 ----
    private DefaultListModel<String> onlineModel;
    private JList<String> onlineList;
    private JTextArea chatArea;
    private JTextField inputField;
    private JButton sendBtn;
    private JButton fileBtn;
    private JButton historyBtn;
    private JButton refreshBtn;
    private JLabel targetLabel;

    private final SimpleDateFormat sdf = new SimpleDateFormat("HH:mm:ss");

    public ClientUI() {
        super("多人在线聊天系统");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        showLoginPanel();
        setupClientCallbacks();
        // 点击窗口关闭按钮时，若已登录则先发送登出并断开连接，保证服务器及时更新在线状态
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (currentUsername != null && client.isConnected()) {
                    client.send(new Message(MessageType.LOGOUT, currentUsername, null, ""));
                    client.disconnect();
                }
            }
        });
    }

    /** 配置客户端回调 */
    private void setupClientCallbacks() {
        client.setOnMessage(this::handleMessage);
        client.setOnConnectionChange(connected -> SwingUtilities.invokeLater(() -> {
            if (!connected) {
                JOptionPane.showMessageDialog(this, "与服务器连接已断开。");
                getContentPane().removeAll();
                showLoginPanel();
                revalidate();
                repaint();
            }
        }));
    }

    // ==================== 登录/注册面板 ====================

    private void showLoginPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(20, 30, 20, 30));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(5, 5, 5, 5);
        c.fill = GridBagConstraints.HORIZONTAL;

        JLabel title = new JLabel("多人在线聊天系统", SwingConstants.CENTER);
        title.setFont(new Font("微软雅黑", Font.BOLD, 22));

        hostField = new JTextField("127.0.0.1", 12);
        portField = new JTextField("8888", 6);
        userField = new JTextField(12);
        passField = new JPasswordField(12);
        nickField = new JTextField(12);

        JButton loginBtn = new JButton("登录");
        JButton registerBtn = new JButton("注册");
        loginBtn.addActionListener(e -> doLogin());
        registerBtn.addActionListener(e -> doRegister());

        int y = 0;
        c.gridx = 0; c.gridy = y; c.gridwidth = 2;
        panel.add(title, c);
        c.gridwidth = 1;

        y++;
        c.gridx = 0; c.gridy = y; panel.add(new JLabel("服务器地址:"), c);
        c.gridx = 1; c.gridy = y; panel.add(hostField, c);
        y++;
        c.gridx = 0; c.gridy = y; panel.add(new JLabel("端口:"), c);
        c.gridx = 1; c.gridy = y; panel.add(portField, c);
        y++;
        c.gridx = 0; c.gridy = y; panel.add(new JLabel("用户名:"), c);
        c.gridx = 1; c.gridy = y; panel.add(userField, c);
        y++;
        c.gridx = 0; c.gridy = y; panel.add(new JLabel("密码:"), c);
        c.gridx = 1; c.gridy = y; panel.add(passField, c);
        y++;
        c.gridx = 0; c.gridy = y; panel.add(new JLabel("昵称:"), c);
        c.gridx = 1; c.gridy = y; panel.add(nickField, c);
        y++;
        c.gridx = 0; c.gridy = y; panel.add(loginBtn, c);
        c.gridx = 1; c.gridy = y; panel.add(registerBtn, c);

        setContentPane(panel);
        setSize(420, 360);
        setLocationRelativeTo(null);
    }

    /** 执行登录 */
    private void doLogin() {
        String host = hostField.getText().trim();
        int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "端口必须是数字");
            return;
        }
        String username = userField.getText().trim();
        String password = new String(passField.getPassword());

        if (username.isEmpty() || password.isEmpty()) {
            JOptionPane.showMessageDialog(this, "请输入用户名和密码");
            return;
        }
        if (!client.isConnected()) {
            if (!client.connect(host, port)) {
                JOptionPane.showMessageDialog(this, "无法连接服务器 " + host + ":" + port);
                return;
            }
        }
        Message msg = new Message(MessageType.LOGIN, username, null, username + "|" + password);
        client.send(msg);
        pendingUsername = username;
    }

    /** 执行注册 */
    private void doRegister() {
        String host = hostField.getText().trim();
        int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
        } catch (NumberFormatException e) {
            JOptionPane.showMessageDialog(this, "端口必须是数字");
            return;
        }
        String username = userField.getText().trim();
        String password = new String(passField.getPassword());
        String nickname = nickField.getText().trim();
        if (nickname.isEmpty()) {
            nickname = username;
        }
        if (username.isEmpty() || password.isEmpty()) {
            JOptionPane.showMessageDialog(this, "请输入用户名和密码");
            return;
        }
        if (!client.isConnected()) {
            if (!client.connect(host, port)) {
                JOptionPane.showMessageDialog(this, "无法连接服务器 " + host + ":" + port);
                return;
            }
        }
        Message msg = new Message(MessageType.REGISTER, username, null,
                username + "|" + password + "|" + nickname);
        client.send(msg);
    }

    // ==================== 主聊天面板 ====================

    private void showChatPanel() {
        JPanel panel = new JPanel(new BorderLayout(5, 5));
        panel.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));

        // 左侧：在线用户列表
        onlineModel = new DefaultListModel<>();
        onlineList = new JList<>(onlineModel);
        onlineList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        onlineList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                String sel = onlineList.getSelectedValue();
                if (sel != null && !sel.equals(currentUsername)) {
                    privateTarget = sel;
                    targetLabel.setText("私聊 -> " + sel);
                } else if (sel == null || sel.equals(currentUsername)) {
                    privateTarget = null;
                    targetLabel.setText("群聊");
                }
            }
        });
        JScrollPane listScroll = new JScrollPane(onlineList);
        listScroll.setPreferredSize(new Dimension(160, 0));
        listScroll.setBorder(BorderFactory.createTitledBorder("在线用户"));

        // 中间：消息区
        chatArea = new JTextArea();
        chatArea.setEditable(false);
        chatArea.setFont(new Font("微软雅黑", Font.PLAIN, 13));
        JScrollPane chatScroll = new JScrollPane(chatArea);
        chatScroll.setBorder(BorderFactory.createTitledBorder("消息"));

        // 底部：输入区
        JPanel inputPanel = new JPanel(new BorderLayout(5, 5));
        targetLabel = new JLabel("群聊");
        targetLabel.setBorder(BorderFactory.createEmptyBorder(0, 5, 0, 5));
        inputField = new JTextField();
        inputField.addActionListener(e -> doSendText());
        sendBtn = new JButton("发送");
        sendBtn.addActionListener(e -> doSendText());
        fileBtn = new JButton("发送文件");
        fileBtn.addActionListener(e -> doSendFile());
        historyBtn = new JButton("历史记录");
        historyBtn.addActionListener(e -> doQueryHistory());
        refreshBtn = new JButton("刷新列表");
        refreshBtn.addActionListener(e -> client.send(new Message(MessageType.USER_LIST, currentUsername, null, "")));

        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 3, 0));
        btnPanel.add(refreshBtn);
        btnPanel.add(historyBtn);
        btnPanel.add(fileBtn);
        btnPanel.add(sendBtn);

        inputPanel.add(targetLabel, BorderLayout.WEST);
        inputPanel.add(inputField, BorderLayout.CENTER);
        inputPanel.add(btnPanel, BorderLayout.EAST);

        panel.add(listScroll, BorderLayout.WEST);
        panel.add(chatScroll, BorderLayout.CENTER);
        panel.add(inputPanel, BorderLayout.SOUTH);

        // 顶部菜单
        JMenuBar menuBar = new JMenuBar();
        JMenu menu = new JMenu("操作");
        JMenuItem logoutItem = new JMenuItem("登出");
        logoutItem.addActionListener(e -> {
            client.send(new Message(MessageType.LOGOUT, currentUsername, null, ""));
            client.disconnect();
            getContentPane().removeAll();
            showLoginPanel();
            revalidate();
            repaint();
        });
        menu.add(logoutItem);
        menuBar.add(menu);
        setJMenuBar(menuBar);

        setContentPane(panel);
        setSize(720, 520);
        setLocationRelativeTo(null);

        // 请求在线列表
        client.send(new Message(MessageType.USER_LIST, currentUsername, null, ""));
        appendChat("—— 已登录为 " + currentNickname + "(" + currentUsername + ") ——\n");
    }

    /** 发送文本消息 */
    private void doSendText() {
        String text = inputField.getText().trim();
        if (text.isEmpty()) {
            return;
        }
        Message msg;
        if (privateTarget != null) {
            msg = new Message(MessageType.PRIVATE_MSG, currentUsername, privateTarget, text);
        } else {
            msg = new Message(MessageType.GROUP_MSG, currentUsername, null, text);
        }
        client.send(msg);
        inputField.setText("");
    }

    /** 发送文件 */
    private void doSendFile() {
        if (privateTarget == null) {
            JOptionPane.showMessageDialog(this, "请先在左侧选择一位在线用户作为文件接收者（仅支持私发文件）。");
            return;
        }
        JFileChooser chooser = new JFileChooser();
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File file = chooser.getSelectedFile();
        if (file.length() > 10 * 1024 * 1024) {
            JOptionPane.showMessageDialog(this, "文件过大（限制 10MB）");
            return;
        }
try {
            // readAllBytes 保证一次性读满整个文件，避免单次 read() 读不全导致文件损坏
            byte[] data = java.nio.file.Files.readAllBytes(file.toPath());
            Message msg = new Message(MessageType.FILE_TRANSFER, currentUsername, privateTarget, "");
            msg.setFileName(file.getName());
            msg.setFileBytes(data);
            client.send(msg);
            appendChat("[" + sdf.format(new Date()) + "] 已发送文件 " + file.getName()
                    + " 给 " + privateTarget + "\n");
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "读取文件失败: " + e.getMessage());
        }
    }

    /** 查询历史记录 */
    private void doQueryHistory() {
        if (privateTarget != null) {
            client.send(new Message(MessageType.HISTORY, currentUsername, null, "PRIVATE|" + privateTarget));
        } else {
            client.send(new Message(MessageType.HISTORY, currentUsername, null, "GROUP"));
        }
    }

    // ==================== 消息处理 ====================

    /** 处理来自服务器的消息（在 EDT 上调用） */
    private void handleMessage(Message msg) {
        SwingUtilities.invokeLater(() -> {
            switch (msg.getType()) {
                case REGISTER_RESP:
                    handleRegisterResp(msg);
                    break;
                case LOGIN_RESP:
                    handleLoginResp(msg);
                    break;
                case GROUP_MSG:
                    appendChat("[" + sdf.format(new Date(msg.getTimestamp())) + "] "
                            + msg.getSender() + "(群): " + msg.getContent() + "\n");
                    break;
                case PRIVATE_MSG:
                    String prefix = msg.getSender().equals(currentUsername)
                            ? "我 -> " + msg.getReceiver() : msg.getSender() + " -> 我";
                    appendChat("[" + sdf.format(new Date(msg.getTimestamp())) + "] "
                            + prefix + ": " + msg.getContent() + "\n");
                    break;
                case FILE_TRANSFER:
                    handleFileReceive(msg);
                    break;
                case USER_LIST_RESP:
                    handleUserListResp(msg);
                    break;
                case HISTORY_RESP:
                    handleHistoryResp(msg);
                    break;
                case SYSTEM_MSG:
                    appendChat("[系统] " + msg.getContent() + "\n");
                    break;
                case ERROR:
                    appendChat("[错误] " + msg.getContent() + "\n");
                    break;
                default:
                    break;
            }
        });
    }

    private void handleRegisterResp(Message msg) {
        String content = msg.getContent();
        if (content.startsWith("OK")) {
            JOptionPane.showMessageDialog(this, "注册成功，请登录。");
        } else {
            JOptionPane.showMessageDialog(this, content.substring(5));
        }
    }

    private void handleLoginResp(Message msg) {
        String content = msg.getContent();
        if (content.startsWith("OK")) {
            currentUsername = pendingUsername;
            pendingUsername = null;
            currentNickname = content.substring(3);
            getContentPane().removeAll();
            showChatPanel();
            revalidate();
            repaint();
        } else {
            JOptionPane.showMessageDialog(this, content.substring(5));
            pendingUsername = null;
        }
    }

    private void handleFileReceive(Message msg) {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File(msg.getFileName()));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            File file = chooser.getSelectedFile();
            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(msg.getFileBytes());
                appendChat("[" + sdf.format(new Date()) + "] 收到来自 " + msg.getSender()
                        + " 的文件 " + msg.getFileName() + "，已保存。\n");
            } catch (IOException e) {
                JOptionPane.showMessageDialog(this, "保存文件失败: " + e.getMessage());
            }
        }
    }

    private void handleUserListResp(Message msg) {
        onlineModel.clear();
        String[] names = msg.getContent().split(",");
        for (String n : names) {
            if (!n.isEmpty()) {
                onlineModel.addElement(n);
            }
        }
    }

    private void handleHistoryResp(Message msg) {
        String content = msg.getContent();
        if (content.isEmpty()) {
            JOptionPane.showMessageDialog(this, "暂无历史记录");
            return;
        }
        StringBuilder sb = new StringBuilder("—— 历史记录 ——\n");
        for (String row : content.split(";")) {
            String[] cols = row.split("\\|", -1);
            if (cols.length >= 4) {
                // 服务端对字段做了 URL 编码，这里解码还原原始内容
                String sender = URLDecoder.decode(cols[0], StandardCharsets.UTF_8);
                String receiver = URLDecoder.decode(cols[1], StandardCharsets.UTF_8);
                String text = URLDecoder.decode(cols[2], StandardCharsets.UTF_8);
                String time = new SimpleDateFormat("MM-dd HH:mm:ss")
                        .format(new Date(Long.parseLong(cols[3])));
                if (receiver.isEmpty()) {
                    sb.append("[").append(time).append("] ").append(sender).append("(群): ").append(text).append("\n");
                } else {
                    sb.append("[").append(time).append("] ").append(sender).append(" -> ").append(receiver)
                      .append(": ").append("\n");
                }
            }
        }
        JTextArea area = new JTextArea(sb.toString());
        area.setEditable(false);
        area.setFont(new Font("微软雅黑", Font.PLAIN, 13));
        JOptionPane.showMessageDialog(this, new JScrollPane(area), "历史记录", JOptionPane.PLAIN_MESSAGE);
    }

    /** 追加文本到聊天区 */
    private void appendChat(String text) {
        if (chatArea != null) {
            chatArea.append(text);
            chatArea.setCaretPosition(chatArea.getDocument().getLength());
        }
    }

    /** 程序入口 */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
            }
            new ClientUI().setVisible(true);
        });
    }
}

import chat.common.Message;
import chat.common.MessageType;

import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

/**
 * 端到端冒烟测试：无界面环境下用原生 Socket 模拟多个客户端，
 * 覆盖注册/登录、群聊、私聊、离线回执、鉴权、历史特殊字符、文件传输与大小限制。
 * 用法：先启动服务器，再 java -cp "out:lib/*:test-out" SmokeTest [port]
 */
public class SmokeTest {

    static int passed = 0;

    static void check(String name, boolean cond) {
        if (cond) {
            passed++;
            System.out.println("  [PASS] " + name);
        } else {
            throw new RuntimeException("断言失败: " + name);
        }
    }

    /** 模拟客户端，后台线程持续收消息存入 inbox */
    static class TestClient {
        final String tag;
        ObjectOutputStream oos;
        ObjectInputStream ois;
        final List<Message> inbox = Collections.synchronizedList(new ArrayList<>());
        Thread reader;
        volatile boolean alive = true;

        TestClient(String tag) {
            this.tag = tag;
        }

        void connect(int port) throws Exception {
            Socket s = new Socket("127.0.0.1", port);
            oos = new ObjectOutputStream(s.getOutputStream());
            oos.flush();
            ois = new ObjectInputStream(s.getInputStream());
            reader = new Thread(() -> {
                try {
                    while (alive) {
                        Message m = (Message) ois.readObject();
                        inbox.add(m);
                    }
                } catch (Exception e) {
                    alive = false;
                }
            }, "reader-" + tag);
            reader.start();
        }

        void send(Message m) throws Exception {
            oos.writeObject(m);
            oos.flush();
        }

        Message poll(Predicate<Message> pred, long timeoutMs) throws InterruptedException {
            long deadline = System.currentTimeMillis() + timeoutMs;
            while (System.currentTimeMillis() < deadline) {
                synchronized (inbox) {
                    for (int i = 0; i < inbox.size(); i++) {
                        if (pred.test(inbox.get(i))) {
                            return inbox.remove(i);
                        }
                    }
                }
                Thread.sleep(20);
            }
            return null;
        }

        Message pollType(MessageType t, long timeoutMs) throws InterruptedException {
            return poll(m -> m.getType() == t, timeoutMs);
        }
    }

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8911;

        // 1. 未登录连接直接发群聊，应被鉴权拦截
        System.out.println("[1] 未登录鉴权");
        TestClient anon = new TestClient("anon");
        anon.connect(port);
        anon.send(new Message(MessageType.GROUP_MSG, null, null, "hack"));
        Message err = anon.pollType(MessageType.ERROR, 2000);
        check("匿名发群聊被拒绝", err != null && err.getContent().contains("请先登录"));

        // 2. 注册 alice / bob
        System.out.println("[2] 注册");
        TestClient alice = new TestClient("alice");
        TestClient bob = new TestClient("bob");
        alice.connect(port);
        bob.connect(port);
        alice.send(new Message(MessageType.REGISTER, null, null, "alice|pw1|爱丽丝"));
        bob.send(new Message(MessageType.REGISTER, null, null, "bob|pw2|鲍勃"));
        Message r1 = alice.pollType(MessageType.REGISTER_RESP, 2000);
        Message r2 = bob.pollType(MessageType.REGISTER_RESP, 2000);
        check("alice 注册成功", r1 != null && r1.getContent().startsWith("OK"));
        check("bob 注册成功", r2 != null && r2.getContent().startsWith("OK"));
        // 重复注册
        alice.send(new Message(MessageType.REGISTER, null, null, "alice|xx|yy"));
        Message r3 = alice.pollType(MessageType.REGISTER_RESP, 2000);
        check("重复注册被拒", r3 != null && r3.getContent().startsWith("FAIL"));

        // 3. 登录
        System.out.println("[3] 登录");
        alice.send(new Message(MessageType.LOGIN, null, null, "alice|pw1"));
        Message la = alice.pollType(MessageType.LOGIN_RESP, 2000);
        check("alice 登录成功", la != null && la.getContent().equals("OK|爱丽丝"));
        bob.send(new Message(MessageType.LOGIN, null, null, "bob|pw2"));
        Message lb = bob.pollType(MessageType.LOGIN_RESP, 2000);
        check("bob 登录成功", lb != null && lb.getContent().startsWith("OK"));
        // 错误密码
        TestClient wrong = new TestClient("wrong");
        wrong.connect(port);
        wrong.send(new Message(MessageType.LOGIN, null, null, "alice|bad"));
        Message lw = wrong.pollType(MessageType.LOGIN_RESP, 2000);
        check("错误密码被拒", lw != null && lw.getContent().startsWith("FAIL"));

        // alice 应收到 bob 上线的系统通知（注意 alice 自己上线时也收到过自身通知，
        // 故谓词必须精确匹配 bob，而不是任意含“上线”的系统消息）
        Message up = alice.poll(m -> m.getType() == MessageType.SYSTEM_MSG
                && m.getContent().contains("bob") && m.getContent().contains("上线"), 2000);
        check("上线通知格式统一", up != null && up.getContent().contains("鲍勃(bob)"));

        // 4. 群聊：alice 发，bob 收
        System.out.println("[4] 群聊");
        alice.send(new Message(MessageType.GROUP_MSG, null, null, "大家好"));
        Message gB = bob.pollType(MessageType.GROUP_MSG, 2000);
        Message gA = alice.pollType(MessageType.GROUP_MSG, 2000);
        check("bob 收到群聊", gB != null && gB.getSender().equals("alice")
                && gB.getContent().equals("大家好"));
        check("alice 收到群聊回显", gA != null);

        // 5. 私聊：alice -> bob
        System.out.println("[5] 私聊");
        alice.send(new Message(MessageType.PRIVATE_MSG, null, "bob", "悄悄话"));
        Message pB = bob.pollType(MessageType.PRIVATE_MSG, 2000);
        Message pA = alice.pollType(MessageType.PRIVATE_MSG, 2000);
        check("bob 收到私聊", pB != null && pB.getSender().equals("alice")
                && pB.getReceiver().equals("bob") && pB.getContent().equals("悄悄话"));
        check("alice 收到私聊回显", pA != null);

        // 6. 私聊离线用户
        System.out.println("[6] 离线回执");
        alice.send(new Message(MessageType.PRIVATE_MSG, null, "ghost", "在吗"));
        Message off = alice.pollType(MessageType.ERROR, 2000);
        check("私聊离线用户收到错误回执", off != null && off.getContent().contains("不在线"));

        // 7. 历史记录 + 特殊字符（| ; 换行）
        System.out.println("[7] 历史记录特殊字符");
        String special = "a|b;c\nd";
        alice.send(new Message(MessageType.GROUP_MSG, null, null, special));
        bob.pollType(MessageType.GROUP_MSG, 2000);
        alice.pollType(MessageType.GROUP_MSG, 2000);
        alice.send(new Message(MessageType.HISTORY, null, null, "GROUP"));
        Message hist = alice.pollType(MessageType.HISTORY_RESP, 2000);
        check("历史响应存在", hist != null);
        boolean foundSpecial = false;
        for (String row : hist.getContent().split(";")) {
            String[] cols = row.split("\\|", -1);
            if (cols.length >= 4) {
                String text = java.net.URLDecoder.decode(cols[2], "UTF-8");
                if (text.equals(special)) {
                    foundSpecial = true;
                }
            }
        }
        check("含 | ; 换行的消息原样还原", foundSpecial);

        // 8. 文件传输
        System.out.println("[8] 文件传输");
        byte[] fileData = "Hello 文件内容 12345".getBytes("UTF-8");
        Message fm = new Message(MessageType.FILE_TRANSFER, null, "bob", "");
        fm.setFileName("test.txt");
        fm.setFileBytes(fileData);
        alice.send(fm);
        Message fB = bob.pollType(MessageType.FILE_TRANSFER, 3000);
        // 精确匹配文件回执，避免取到 inbox 中残留的上线等系统通知
        Message fAck = alice.poll(m -> m.getType() == MessageType.SYSTEM_MSG
                && m.getContent().contains("已发送"), 3000);
        check("bob 收到文件且字节一致", fB != null && fB.getFileName().equals("test.txt")
                && Arrays.equals(fB.getFileBytes(), fileData));
        check("alice 收到发送回执", fAck != null && fAck.getContent().contains("已发送"));

        // 9. 超限文件被服务端拒绝
        System.out.println("[9] 文件大小服务端校验");
        Message big = new Message(MessageType.FILE_TRANSFER, null, "bob", "");
        big.setFileName("big.bin");
        big.setFileBytes(new byte[10 * 1024 * 1024 + 1]);
        alice.send(big);
        Message be = alice.pollType(MessageType.ERROR, 10000);
        check("超 10MB 文件被服务端拒绝", be != null && be.getContent().contains("过大"));
        check("bob 未收到超限文件", bob.pollType(MessageType.FILE_TRANSFER, 500) == null);

        // 10. 在线用户列表
        System.out.println("[10] 在线用户列表");
        alice.send(new Message(MessageType.USER_LIST, null, null, ""));
        Message ul = alice.pollType(MessageType.USER_LIST_RESP, 2000);
        check("列表含 alice 与 bob", ul != null
                && ul.getContent().contains("alice") && ul.getContent().contains("bob"));

        System.out.println("\n全部 " + passed + " 项断言通过。");
    }
}

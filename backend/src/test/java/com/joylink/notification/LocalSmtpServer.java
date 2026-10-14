package com.joylink.notification;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

/** 测试专用、仅监听回环地址的 SMTP 接收器，不转发邮件。 */
public class LocalSmtpServer implements AutoCloseable {
    private final ServerSocket server;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Future<String> result;
    public volatile String recipient;

    public LocalSmtpServer(boolean reject) throws IOException {
        server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
        server.setSoTimeout(10000);
        result = executor.submit(() -> {
            try (Socket socket = server.accept();
                 var reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
                 var writer = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.US_ASCII), true)) {
                socket.setSoTimeout(10000);
                writer.print("220 local-test\r\n"); writer.flush();
                StringBuilder data = new StringBuilder();
                boolean inData = false;
                for (String line; (line = reader.readLine()) != null;) {
                    if (inData) {
                        if (line.equals(".")) { inData = false; writer.print("250 accepted\r\n"); }
                        else { data.append(line.startsWith("..") ? line.substring(1) : line).append("\r\n"); }
                    } else if (line.startsWith("EHLO") || line.startsWith("HELO")) writer.print("250 local-test\r\n");
                    else if (line.startsWith("RCPT TO:")) {
                        recipient = line;
                        writer.print(reject ? "550 test rejection\r\n" : "250 ok\r\n");
                    } else if (line.equals("DATA")) { inData = true; writer.print("354 send data\r\n"); }
                    else if (line.equals("QUIT")) { writer.print("221 bye\r\n"); writer.flush(); break; }
                    else writer.print("250 ok\r\n");
                    writer.flush();
                }
                return data.toString();
            }
        });
    }
    public int port() { return server.getLocalPort(); }
    public String message() throws Exception { return result.get(12, TimeUnit.SECONDS); }
    @Override public void close() throws IOException {
        server.close(); executor.shutdownNow();
    }
}

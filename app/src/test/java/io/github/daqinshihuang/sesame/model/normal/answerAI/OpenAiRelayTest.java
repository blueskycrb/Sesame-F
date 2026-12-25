package io.github.daqinshihuang.sesame.model.normal.answerAI;

import java.net.ServerSocket;
import java.net.Socket;
import java.io.*;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;
import org.junit.Test;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

public class OpenAiRelayTest {
    @Test public void localAddressesAndExistingRoutes() {
        assertEquals("http://127.0.0.1:3000/v1/chat/completions", OpenAiRelay.parse("127.0.0.1:3000", false).url.toString());
        assertEquals("http://localhost:8080/v1/responses?q=1", OpenAiRelay.parse("http://localhost:8080/v1/responses/?q=1", true).url.toString());
        assertEquals("https://example.org/chat/completions", OpenAiRelay.parse("https://example.org", false).url.toString());
        assertEquals("/relay/v1/chat/completions", OpenAiRelay.parse("http://10.1.2.3/relay/v1/", false).url.encodedPath());
        assertEquals("/chat/completions", OpenAiRelay.parse("http://localhost/chat/completions/", false).url.encodedPath());
        assertTrue(new CustomAI("http://[::1]:8080/v1", "test", "", 0).isConfigured());
        assertTrue(new CustomAI("192.168.1.20:8080", "test", "", 0).isConfigured());
        assertFalse(new CustomAI("https://127.0.0.1.example.org", "test", "", 0).isConfigured());
        assertFalse(new CustomAI("http://172.32.0.1", "test", "", 0).isConfigured());
        assertFalse(new CustomAI("localhost:3000", "", "", 0).isConfigured());
        assertNull(OpenAiRelay.parse("ftp://localhost:3000", false));
        assertEquals("/v1/responses", OpenAiRelay.parse("127.0.0.1:3000", true).url.encodedPath());
        assertEquals("/v1/chat/completions", OpenAiRelay.parse("localhost:3000/v1/responses", false).url.encodedPath());
        assertEquals("/v1/responses", OpenAiRelay.parse("localhost:3000/v1/chat/completions", true).url.encodedPath());
    }

    @Test public void localChatAndResponsesRoundTrip() throws Exception {
        AtomicReference<String> path = new AtomicReference<>(), auth = new AtomicReference<>(), payload = new AtomicReference<>();
        try (ServerSocket server = new ServerSocket()) {
            server.bind(new InetSocketAddress("127.0.0.1", 0));
            server.setSoTimeout(8000);
            FutureTask<Void> responder = new FutureTask<>(() -> {
                for (int i = 0; i < 2; i++) {
                    try (Socket socket = server.accept()) {
                        socket.setSoTimeout(5000);
                        DataInputStream in = new DataInputStream(socket.getInputStream());
                        path.set(in.readLine().split(" ")[1]);
                        int length = 0;
                        auth.set(null);
                        for (String line; (line = in.readLine()) != null && !line.isEmpty();) {
                            String[] header = line.split(": ", 2);
                            if ("Authorization".equalsIgnoreCase(header[0])) auth.set(header[1]);
                            if ("Content-Length".equalsIgnoreCase(header[0])) length = Integer.parseInt(header[1]);
                        }
                        byte[] data = new byte[length];
                        in.readFully(data);
                        payload.set(new String(data, StandardCharsets.UTF_8));
                        String response = path.get().startsWith("/v1/responses")
                            ? "{\"output\":[{\"type\":\"reasoning\"},{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":\"答复\"}]}]}"
                            : "{\"choices\":[{\"message\":{\"content\":\"聊天\"}}]}";
                        byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
                        OutputStream out = socket.getOutputStream();
                        out.write(("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: "
                            + bytes.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                        out.write(bytes);
                        out.flush();
                    }
                }
                return null;
            });
            new Thread(responder, "test-local-relay").start();
            String root = "http://127.0.0.1:" + server.getLocalPort();
            assertEquals("聊天", new CustomAI(root, "test", "", 0).getAnswerStr("你好"));
            assertEquals("/v1/chat/completions", path.get());
            assertNull(auth.get());
            JSONObject chat = new JSONObject(payload.get());
            assertEquals("你好", chat.getJSONArray("messages").getJSONObject(0).getString("content"));
            assertFalse(chat.has("max_tokens"));
            assertFalse(chat.getBoolean("stream"));
            assertEquals("答复", new CustomAI(root + "/v1?route=abc", "test", "sample", 256, 1).getAnswerStr("问题"));
            assertEquals("/v1/responses?route=abc", path.get());
            assertEquals("Bearer sample", auth.get());
            JSONObject responses = new JSONObject(payload.get());
            assertEquals("问题", responses.getString("input"));
            assertEquals("test", responses.getString("model"));
            assertEquals(256, responses.getInt("max_output_tokens"));
            assertFalse(responses.has("messages"));
            assertFalse(responses.has("max_tokens"));
            responder.get(5, TimeUnit.SECONDS);
        }
    }

    @Test public void alternativeContent() throws Exception {
        assertEquals("abc", OpenAiRelay.answer("{\"output_text\":\"abc\"}"));
        assertEquals("ab", OpenAiRelay.answer("{\"choices\":[{\"message\":{\"content\":[{\"text\":\"a\"},{\"text\":\"b\"}]}}]}"));
        assertEquals("", OpenAiRelay.answer("{\"choices\":[{\"message\":{\"content\":null}}]}"));
    }
}

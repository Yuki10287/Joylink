package com.joylink.notification;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.function.Function;

/** 只监听 loopback 的邮件契约夹具，不转发请求或投递邮件。 */
public final class LocalMailApiServer implements AutoCloseable {
    private final ObjectMapper json = new ObjectMapper();
    private final HttpServer server;
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final List<Request> requests = new CopyOnWriteArrayList<>();
    private final Map<String, Request> accepted = new ConcurrentHashMap<>();
    private final ConcurrentLinkedQueue<Function<Request, Response>> replies = new ConcurrentLinkedQueue<>();

    public LocalMailApiServer() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.setExecutor(executor);
            server.createContext("/api/mail/", exchange -> {
                var bytes = exchange.getRequestBody().readAllBytes();
                var request = new Request(exchange.getRequestMethod(), exchange.getRequestURI().getRawPath(),
                        exchange.getRequestHeaders().getFirst("Authorization"),
                        exchange.getRequestHeaders().getFirst("Idempotency-Key"),
                        bytes.length == 0 ? null : json.readTree(bytes));
                requests.add(request);
                var next = replies.poll();
                var response = next == null ? accept(request) : next.apply(request);
                if (response == null) { exchange.close(); return; }
                var body = response.body().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(response.status(), body.length);
                try (var stream = exchange.getResponseBody()) { stream.write(body); }
            });
            server.start();
        } catch (IOException exception) { throw new IllegalStateException(exception); }
    }

    public String baseUrl() { return "http://127.0.0.1:" + server.getAddress().getPort() + "/api"; }
    public List<Request> requests() { return List.copyOf(requests); }
    public int acceptedCount() { return accepted.size(); }
    public void enqueue(int status, String body) { enqueue(request -> new Response(status, body)); }
    public void enqueue(Function<Request, Response> reply) { replies.add(reply); }

    public Response accept(Request request) {
        if (request.method().equals("GET")) {
            var id = URLDecoder.decode(request.path().substring(request.path().lastIndexOf('/') + 1), StandardCharsets.UTF_8);
            return new Response(200, json.createObjectNode().put("id", id).put("status", "queued").toString());
        }
        var previous = accepted.putIfAbsent(request.requestKey(), request);
        if (previous != null && !previous.body().equals(request.body())) {
            return new Response(409, "{\"error_code\":\"idempotency_conflict\"}");
        }
        return new Response(202, "{\"id\":\"mail-" + request.requestKey() + "\",\"status\":\"queued\"}");
    }

    public void reset() { requests.clear(); accepted.clear(); replies.clear(); }
    @Override public void close() { server.stop(0); executor.shutdownNow(); }

    public record Request(String method, String path, String authorization, String requestKey, JsonNode body) {}
    public record Response(int status, String body) {}
}

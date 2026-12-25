package uz.savdo.agent.report;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.function.Function;

/**
 * n8n uchun kichik HTTP endpointlar:
 * <ul>
 *   <li>GET /report/daily → {"text": "..."} — kunlik hisobot (AI'siz)</li>
 *   <li>POST /ask {"question": "..."} → {"answer": "..."} — savolni agentlar jamoasiga beradi</li>
 * </ul>
 * Standart holatda faqat 127.0.0.1 da tinglaydi. REPORT_TOKEN berilsa, X-Report-Token sarlavhasi talab qilinadi.
 */
public final class ReportServer {

    static final int MAX_QUESTION = 1000;

    private final HttpServer server;
    private final ObjectMapper json = new ObjectMapper();
    private final String token;

    public ReportServer(String host, int port, String token, DailyReport report) throws IOException {
        this(host, port, token, report, null);
    }

    public ReportServer(String host, int port, String token, DailyReport report,
                        Function<String, String> agent) throws IOException {
        this.token = token;
        server = HttpServer.create(new InetSocketAddress(host, port), 0);
        // Agent javobi o'nlab soniya olishi mumkin: so'rovlar bir-birini kutmasin.
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());

        server.createContext("/report/daily", exchange -> {
            if (!"GET".equals(exchange.getRequestMethod())) {
                send(exchange, 405, Map.of("error", "method_not_allowed"));
            } else if (!authorized(exchange)) {
                send(exchange, 401, Map.of("error", "unauthorized"));
            } else {
                send(exchange, 200, Map.of("text", report.build()));
            }
        });

        if (agent != null) {
            server.createContext("/ask", exchange -> {
                if (!"POST".equals(exchange.getRequestMethod())) {
                    send(exchange, 405, Map.of("error", "method_not_allowed"));
                    return;
                }
                if (!authorized(exchange)) {
                    send(exchange, 401, Map.of("error", "unauthorized"));
                    return;
                }
                String question;
                try (InputStream in = exchange.getRequestBody()) {
                    JsonNode body = json.readTree(in.readNBytes(16_384));
                    question = body == null ? "" : body.path("question").asText("").strip();
                } catch (IOException e) {
                    send(exchange, 400, Map.of("error", "invalid_json"));
                    return;
                }
                if (question.isEmpty()) {
                    send(exchange, 400, Map.of("error", "question_required"));
                    return;
                }
                if (question.length() > MAX_QUESTION) {
                    send(exchange, 400, Map.of("error", "question_too_long"));
                    return;
                }
                try {
                    send(exchange, 200, Map.of("question", question, "answer", agent.apply(question)));
                } catch (RuntimeException e) {
                    System.err.println("/ask xatosi: " + e);
                    send(exchange, 502, Map.of("error", "agent_failed"));
                }
            });
        }
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
    }

    public int port() {
        return server.getAddress().getPort();
    }

    private boolean authorized(HttpExchange exchange) {
        return token == null || constantTimeEquals(token, exchange.getRequestHeaders().getFirst("X-Report-Token"));
    }

    private void send(HttpExchange exchange, int status, Map<String, ?> payload) throws IOException {
        byte[] body = json.writeValueAsBytes(payload);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    private static boolean constantTimeEquals(String expected, String actual) {
        if (actual == null) {
            return false;
        }
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
            actual.getBytes(StandardCharsets.UTF_8));
    }
}

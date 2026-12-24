package uz.savdo.agent.report;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

/**
 * n8n uchun kichik HTTP endpoint: GET /report/daily → {"text": "..."}.
 * Standart holatda faqat 127.0.0.1 da tinglaydi. REPORT_TOKEN berilsa, X-Report-Token sarlavhasi talab qilinadi.
 */
public final class ReportServer {

    private final HttpServer server;

    public ReportServer(String host, int port, String token, DailyReport report) throws IOException {
        ObjectMapper json = new ObjectMapper();
        server = HttpServer.create(new InetSocketAddress(host, port), 0);
        server.createContext("/report/daily", exchange -> {
            int status;
            byte[] body;
            if (!"GET".equals(exchange.getRequestMethod())) {
                status = 405;
                body = json.writeValueAsBytes(Map.of("error", "method_not_allowed"));
            } else if (token != null && !constantTimeEquals(token,
                    exchange.getRequestHeaders().getFirst("X-Report-Token"))) {
                status = 401;
                body = json.writeValueAsBytes(Map.of("error", "unauthorized"));
            } else {
                status = 200;
                body = json.writeValueAsBytes(Map.of("text", report.build()));
            }
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(status, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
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

    private static boolean constantTimeEquals(String expected, String actual) {
        if (actual == null) {
            return false;
        }
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
            actual.getBytes(StandardCharsets.UTF_8));
    }
}

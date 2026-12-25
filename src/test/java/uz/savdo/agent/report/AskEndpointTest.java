package uz.savdo.agent.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uz.savdo.agent.db.Database;
import uz.savdo.agent.db.PurchaseService;

class AskEndpointTest {

    private ReportServer server;
    private final List<String> asked = new ArrayList<>();
    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void setUp() throws Exception {
        Database db = Database.inMemory("ask-" + UUID.randomUUID());
        db.migrate();
        LocalDate today = LocalDate.of(2026, 12, 24);
        server = new ReportServer("127.0.0.1", 0, "sir",
            new DailyReport(db, new PurchaseService(db), () -> today),
            q -> {
                asked.add(q);
                if (q.contains("buz")) {
                    throw new IllegalStateException("API ishlamadi");
                }
                return "javob: " + q;
            });
        server.start();
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    @Test
    void passesQuestionToAgent() throws Exception {
        HttpResponse<String> response = post("sir", "{\"question\":\"  Nima kam qoldi?  \"}");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("\"answer\":\"javob: Nima kam qoldi?\"");
        assertThat(asked).containsExactly("Nima kam qoldi?");
    }

    @Test
    void requiresToken() throws Exception {
        assertThat(post(null, "{\"question\":\"salom\"}").statusCode()).isEqualTo(401);
        assertThat(asked).isEmpty();
    }

    @Test
    void validatesBody() throws Exception {
        assertThat(post("sir", "{}").body()).contains("question_required");
        assertThat(post("sir", "{\"question\":\"   \"}").statusCode()).isEqualTo(400);
        assertThat(post("sir", "bu json emas").body()).contains("invalid_json");
        assertThat(post("sir", "{\"question\":\"" + "a".repeat(ReportServer.MAX_QUESTION + 1) + "\"}").body())
            .contains("question_too_long");
        assertThat(asked).isEmpty();
    }

    @Test
    void agentFailureIsBadGateway() throws Exception {
        HttpResponse<String> response = post("sir", "{\"question\":\"buzilgan\"}");

        assertThat(response.statusCode()).isEqualTo(502);
        assertThat(response.body()).contains("agent_failed").doesNotContain("API ishlamadi");
    }

    @Test
    void onlyPostIsAllowed() throws Exception {
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(uri()).header("X-Report-Token", "sir").build(),
            HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(405);
    }

    private HttpResponse<String> post(String token, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri())
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("X-Report-Token", token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri() {
        return URI.create("http://127.0.0.1:" + server.port() + "/ask");
    }
}

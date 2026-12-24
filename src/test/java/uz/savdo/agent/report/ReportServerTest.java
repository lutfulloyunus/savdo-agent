package uz.savdo.agent.report;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uz.savdo.agent.db.Database;
import uz.savdo.agent.db.PurchaseService;

class ReportServerTest {

    private ReportServer server;
    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void setUp() throws Exception {
        Database db = Database.inMemory("report-" + UUID.randomUUID());
        db.migrate();
        LocalDate today = LocalDate.of(2026, 12, 24);
        db.seedIfEmpty(today);
        server = new ReportServer("127.0.0.1", 0, "sir", new DailyReport(db, new PurchaseService(db), () -> today));
        server.start();
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    @Test
    void requiresToken() throws Exception {
        assertThat(get(null).statusCode()).isEqualTo(401);
        assertThat(get("notogri").statusCode()).isEqualTo(401);
    }

    @Test
    void returnsDailyReportAsJson() throws Exception {
        HttpResponse<String> response = get("sir");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body())
            .contains("Kunlik hisobot, 2026-12-24")
            .contains("Jami sotuv: 1 441 000 so'm")
            .contains("1. Non")
            .contains("Shakar 1kg: 8 kg (minimum 25)");
    }

    private HttpResponse<String> get(String token) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(
            URI.create("http://127.0.0.1:" + server.port() + "/report/daily"));
        if (token != null) {
            request.header("X-Report-Token", token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}

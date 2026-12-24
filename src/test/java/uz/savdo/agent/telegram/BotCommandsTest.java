package uz.savdo.agent.telegram;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uz.savdo.agent.db.Database;
import uz.savdo.agent.db.PurchaseService;
import uz.savdo.agent.tools.CreatePurchaseDraftTool;

class BotCommandsTest {

    private static final long OWNER = 111L;

    private PurchaseService purchases;
    private final List<String> askedAgent = new ArrayList<>();
    private BotCommands commands;

    @BeforeEach
    void setUp() {
        Database db = Database.inMemory("bot-" + UUID.randomUUID());
        db.migrate();
        db.seedIfEmpty(LocalDate.of(2026, 12, 24));
        purchases = new PurchaseService(db);
        commands = new BotCommands(Set.of(OWNER), purchases,
            q -> { askedAgent.add(q); return "agent javobi"; }, () -> "hisobot");
    }

    @Test
    void strangerGetsOnlyTheirChatId() {
        String answer = commands.handle(999L, "begona", "/tasdiq 1");

        assertThat(answer).contains("999").contains("TELEGRAM_ALLOWED_CHAT_IDS");
        assertThat(askedAgent).isEmpty();
    }

    @Test
    void plainTextGoesToAgent() {
        assertThat(commands.handle(OWNER, "ali", "Bugun qancha sotdik?")).isEqualTo("agent javobi");
        assertThat(askedAgent).containsExactly("Bugun qancha sotdik?");
    }

    @Test
    void agentCreatesDraftAndOnlyHumanApprovesIt() {
        String created = new CreatePurchaseDraftTool(purchases)
            .run(Map.of("product_name", "sut 1l", "qty", 40, "reason", "kam qoldi"));
        assertThat(created).contains("#1").contains("/tasdiq 1");
        assertThat(purchases.status(1)).isEqualTo("DRAFT");
        assertThat(commands.handle(OWNER, "ali", "/qoralamalar")).contains("#1 — Sut 1L, 40 dona (kam qoldi)");

        assertThat(commands.handle(OWNER, "ali", "/tasdiq 1")).contains("tasdiqlandi");
        assertThat(purchases.status(1)).isEqualTo("APPROVED");
        assertThat(commands.handle(OWNER, "ali", "/tasdiq 1")).contains("allaqachon");
        assertThat(askedAgent).isEmpty();
    }

    @Test
    void approveValidatesArgument() {
        assertThat(commands.handle(OWNER, "ali", "/tasdiq")).startsWith("Foydalanish");
        assertThat(commands.handle(OWNER, "ali", "/tasdiq abc")).contains("son bo'lishi");
        assertThat(commands.handle(OWNER, "ali", "/tasdiq@savdo_bot 42")).contains("topilmadi");
    }

    @Test
    void draftForUnknownProductIsRejected() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> purchases.createDraft("Banan", BigDecimal.TEN, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Banan");
    }

    @Test
    void reportAndHelp() {
        assertThat(commands.handle(OWNER, "ali", "/hisobot")).isEqualTo("hisobot");
        assertThat(commands.handle(OWNER, "ali", "/start")).contains("/tasdiq");
        assertThat(commands.handle(OWNER, "ali", "/nimadir")).startsWith("Noma'lum buyruq");
    }
}

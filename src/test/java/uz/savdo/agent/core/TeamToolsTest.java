package uz.savdo.agent.core;

import static org.assertj.core.api.Assertions.assertThat;

import com.anthropic.models.beta.messages.BetaTool;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import uz.savdo.agent.db.Database;
import uz.savdo.agent.db.PurchaseService;
import uz.savdo.agent.tools.TopProductsTool;

class TeamToolsTest {

    @Test
    void toolSchemaIsSentToClaude() {
        Database db = Database.inMemory("schema-" + UUID.randomUUID());
        BetaTool api = Agent.toApiTool(new TopProductsTool(db, LocalDate::now));

        assertThat(api.name()).isEqualTo("top_products");
        assertThat(api.description()).isPresent();
        assertThat(api.inputSchema()._properties().toString()).contains("limit").contains("days");
    }

    @Test
    void approvalIsNotAnAgentTool() {
        // Xaridni tasdiqlash faqat odam buyrug'i: hech qaysi agent asbobi bunday nomga ega emas.
        assertThat(Team.LEAD_PROMPT + Team.INVENTORY_PROMPT).contains("/tasdiq");
        assertThat(PurchaseService.class.getMethods())
            .anyMatch(m -> m.getName().equals("approve"));
        assertThat(uz.savdo.agent.tools.CreatePurchaseDraftTool.class.getInterfaces())
            .containsExactly(AgentTool.class);
    }
}

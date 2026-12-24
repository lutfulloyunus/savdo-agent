package uz.savdo.agent.core;

import com.anthropic.client.AnthropicClient;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Agentlar jamoasi: bosh agent savolni bo'lib, savdo va ombor agentlariga beradi.
 *
 * <p>Bosh agentning bazaga asbobi yo'q. Uning ikkita asbobi bor: {@code ask_sales_agent} va
 * {@code ask_inventory_agent}. Har biri tegishli yordamchi agentni chaqiradi. Yordamchilarda esa
 * faqat o'z sohasidagi asboblar bor. Xaridni tasdiqlash asbobi hech kimda yo'q.
 */
public final class Team {

    static final String LEAD_PROMPT = """
        Sen do'konning bosh yordamchisisan. Foydalanuvchi savolini tushunib, kerakli mutaxassisga ber:
        - sotuv, tushum, eng ko'p sotilganlar → ask_sales_agent
        - qoldiq, kam qolgan mahsulot, xarid qoralamasi → ask_inventory_agent
        Savol ikkala sohaga tegishli bo'lsa, ikkalasini ham chaqir va javoblarni birlashtir.
        Raqamlarni faqat mutaxassislar javobidan ol, o'zingdan to'qima.
        Xaridni tasdiqlay olmaysan: qoralama yaratilgan bo'lsa, foydalanuvchiga /tasdiq <id> yozishni ayt.
        Javobni o'zbek tilida, qisqa va aniq yoz. Telegram uchun oddiy matn ishlat, Markdown jadval ishlatma.
        """;

    static final String SALES_PROMPT = """
        Sen savdo bo'yicha mutaxassissan. Faqat asboblaring natijasidagi raqamlarni ishlat, to'qima.
        Ma'lumot yetmasa, shuni ayt. Javob qisqa va o'zbek tilida bo'lsin.
        """;

    static final String INVENTORY_PROMPT = """
        Sen ombor bo'yicha mutaxassissan. Faqat asboblaring natijasidagi raqamlarni ishlat, to'qima.
        Xarid kerak bo'lsa, create_purchase_draft bilan faqat QORALAMA yarat va uning raqamini ayt.
        Qoralamani tasdiqlash sening ishing emas: buni odam /tasdiq <id> bilan qiladi.
        Javob qisqa va o'zbek tilida bo'lsin.
        """;

    private final Agent lead;

    public Team(AnthropicClient client, String model, List<AgentTool> salesTools,
                List<AgentTool> inventoryTools, Consumer<String> log) {
        Agent sales = new Agent(client, "savdo", model, SALES_PROMPT, salesTools,
            BetaOutputConfig.Effort.LOW, 6, log);
        Agent inventory = new Agent(client, "ombor", model, INVENTORY_PROMPT, inventoryTools,
            BetaOutputConfig.Effort.LOW, 6, log);
        this.lead = new Agent(client, "bosh", model, LEAD_PROMPT,
            List.of(delegate("ask_sales_agent", "Savdo mutaxassisiga savol berish", sales),
                    delegate("ask_inventory_agent", "Ombor mutaxassisiga savol berish yoki xarid qoralamasini so'rash", inventory)),
            BetaOutputConfig.Effort.MEDIUM, 8, log);
    }

    public String ask(String question) {
        return lead.ask(question);
    }

    /** Yordamchi agentni bosh agent uchun oddiy asbobga aylantiradi. */
    static AgentTool delegate(String toolName, String description, Agent helper) {
        return new AgentTool() {
            @Override
            public String name() {
                return toolName;
            }

            @Override
            public String description() {
                return description + ". Savolni to'liq va mustaqil gap bilan yoz.";
            }

            @Override
            public Map<String, Object> properties() {
                return Map.of("question", Map.of("type", "string", "description", "Mutaxassisga savol"));
            }

            @Override
            public List<String> required() {
                return List.of("question");
            }

            @Override
            public String run(Map<String, Object> input) {
                Object question = input.get("question");
                if (question == null || question.toString().isBlank()) {
                    throw new IllegalArgumentException("question majburiy");
                }
                return helper.ask(question.toString());
            }
        };
    }
}

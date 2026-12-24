package uz.savdo.agent.core;

import com.anthropic.client.AnthropicClient;
import com.anthropic.core.JsonValue;
import com.anthropic.models.beta.AnthropicBeta;
import com.anthropic.models.beta.messages.BetaContentBlock;
import com.anthropic.models.beta.messages.BetaContentBlockParam;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.BetaTool;
import com.anthropic.models.beta.messages.BetaToolResultBlockParam;
import com.anthropic.models.beta.messages.BetaToolUseBlock;
import com.anthropic.models.beta.messages.MessageCreateParams;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Bitta agent: tizim ko'rsatmasi + o'z asboblari + "o'ylash → asbob → natija" sikli.
 *
 * <p>Sikl: Claude'ga savol va asboblar ro'yxatini yuboramiz. Agar javob {@code tool_use} bilan tugasa,
 * Claude qaysi asbobni qanday qiymat bilan chaqirishni aytgan bo'ladi. Biz asbobni o'zimiz bajarib,
 * natijani {@code tool_result} qilib qaytaramiz va so'rovni takrorlaymiz. Claude yakuniy matn
 * yozganda yoki qadamlar chegarasiga yetganda sikl to'xtaydi.
 */
public final class Agent {

    private final AnthropicClient client;
    private final String name;
    private final String model;
    private final String systemPrompt;
    private final Map<String, AgentTool> tools = new LinkedHashMap<>();
    private final BetaOutputConfig.Effort effort;
    private final int maxSteps;
    private final Consumer<String> log;

    public Agent(AnthropicClient client, String name, String model, String systemPrompt,
                 List<AgentTool> tools, BetaOutputConfig.Effort effort, int maxSteps, Consumer<String> log) {
        this.client = client;
        this.name = name;
        this.model = model;
        this.systemPrompt = systemPrompt;
        tools.forEach(t -> this.tools.put(t.name(), t));
        this.effort = effort;
        this.maxSteps = maxSteps;
        this.log = log;
    }

    public String name() {
        return name;
    }

    /** Savolga javob beradi; kerak bo'lsa asboblarni bir necha marta chaqiradi. */
    public String ask(String question) {
        MessageCreateParams.Builder params = MessageCreateParams.builder()
            .model(model)
            .maxTokens(16000L)
            .system(systemPrompt)
            .outputConfig(BetaOutputConfig.builder().effort(effort).build())
            // Model so'rovni rad etsa, server o'zi zaxira modelda qayta urinadi.
            .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
            .fallbacksDefault()
            .addUserMessage(question);
        tools.values().forEach(t -> params.addTool(toApiTool(t)));

        for (int step = 1; step <= maxSteps; step++) {
            BetaMessage response = client.beta().messages().create(params.build());
            // Claude javobini tarixga qo'shamiz: keyingi so'rov shu davomidan boshlanadi.
            params.addMessage(response);

            BetaStopReason stop = response.stopReason().orElse(null);
            if (BetaStopReason.TOOL_USE.equals(stop)) {
                params.addUserMessageOfContentBlockParams(runTools(response));
                continue;
            }
            if (BetaStopReason.PAUSE_TURN.equals(stop)) {
                continue;
            }
            if (BetaStopReason.REFUSAL.equals(stop)) {
                return "Bu so'rovga javob bera olmayman.";
            }
            return finalText(response);
        }
        return "Javobni " + maxSteps + " qadamda topa olmadim. Savolni aniqroq yozing.";
    }

    /** Javobdagi har bir tool_use uchun asbobni bajarib, barcha natijalarni bitta xabarga yig'adi. */
    private List<BetaContentBlockParam> runTools(BetaMessage response) {
        List<BetaContentBlockParam> results = new ArrayList<>();
        for (BetaContentBlock block : response.content()) {
            block.toolUse().ifPresent(use -> results.add(runTool(use)));
        }
        return results;
    }

    private BetaContentBlockParam runTool(BetaToolUseBlock use) {
        AgentTool tool = tools.get(use.name());
        String output;
        boolean error = false;
        try {
            if (tool == null) {
                throw new IllegalArgumentException("Bunday asbob yo'q: " + use.name());
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> input = use._input().convert(Map.class);
            log.accept("[" + name + "] → " + use.name() + " " + (input == null ? Map.of() : input));
            output = tool.run(input == null ? Map.of() : input);
        } catch (IllegalArgumentException e) {
            // Noto'g'ri kiritma: Claude xatoni ko'rib, o'zi tuzatadi.
            output = "Xato: " + e.getMessage();
            error = true;
        } catch (RuntimeException e) {
            output = "Asbob ishlamadi: " + e.getMessage();
            error = true;
        }
        return BetaContentBlockParam.ofToolResult(BetaToolResultBlockParam.builder()
            .toolUseId(use.id())
            .content(output)
            .isError(error)
            .build());
    }

    private static String finalText(BetaMessage response) {
        StringBuilder text = new StringBuilder();
        for (BetaContentBlock block : response.content()) {
            block.text().ifPresent(t -> text.append(t.text()));
        }
        return text.toString().strip();
    }

    /** Bizning AgentTool → Claude API asbob ta'rifi (JSON Schema). */
    static BetaTool toApiTool(AgentTool tool) {
        return BetaTool.builder()
            .name(tool.name())
            .description(tool.description())
            .inputSchema(BetaTool.InputSchema.builder()
                .properties(JsonValue.from(tool.properties()))
                .required(tool.required())
                .build())
            .build();
    }
}

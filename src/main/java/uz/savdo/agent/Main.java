package uz.savdo.agent;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import uz.savdo.agent.core.AgentTool;
import uz.savdo.agent.core.Team;
import uz.savdo.agent.db.Database;
import uz.savdo.agent.db.PurchaseService;
import uz.savdo.agent.report.DailyReport;
import uz.savdo.agent.report.ReportServer;
import uz.savdo.agent.telegram.BotCommands;
import uz.savdo.agent.telegram.TelegramBot;
import uz.savdo.agent.tools.CreatePurchaseDraftTool;
import uz.savdo.agent.tools.SalesSummaryTool;
import uz.savdo.agent.tools.StockLevelsTool;
import uz.savdo.agent.tools.TopProductsTool;

/**
 * Ishga tushirish:
 *   java -jar target/savdo-agent.jar console   — konsolda savol-javob
 *   java -jar target/savdo-agent.jar bot       — Telegram bot + n8n uchun hisobot endpointi
 *   java -jar target/savdo-agent.jar report    — kunlik hisobotni chiqarish (AI'siz)
 */
public final class Main {

    public static void main(String[] args) throws Exception {
        String mode = args.length > 0 ? args[0] : "console";
        Config config = new Config(Path.of(".env"));
        ZoneId zone = ZoneId.of(config.get("TIMEZONE", "Asia/Tashkent"));
        Supplier<LocalDate> today = () -> LocalDate.now(zone);

        Database db = new Database(config.get("DB_URL", "jdbc:h2:./data/savdo"));
        db.migrate();
        db.seedIfEmpty(today.get());
        PurchaseService purchases = new PurchaseService(db);
        DailyReport report = new DailyReport(db, purchases, today);

        if ("report".equals(mode)) {
            System.out.println(report.build());
            return;
        }

        Team team = buildTeam(config, db, purchases, today);
        switch (mode) {
            case "console" -> console(team, purchases);
            case "bot" -> bot(config, team, purchases, report);
            default -> System.err.println("Noma'lum rejim: " + mode + " (console | bot | report)");
        }
    }

    static Team buildTeam(Config config, Database db, PurchaseService purchases, Supplier<LocalDate> today) {
        AnthropicOkHttpClient.Builder builder = AnthropicOkHttpClient.builder().fromEnv();
        // Kalit muhitda bo'lmasa, .env dan olinadi. Ikkalasida ham bo'lmasa, SDK `ant auth login` profilini ishlatadi.
        String key = config.get("ANTHROPIC_API_KEY");
        if (key != null && System.getenv("ANTHROPIC_API_KEY") == null) {
            builder.apiKey(key);
        }
        AnthropicClient client = builder.build();
        String model = config.get("CLAUDE_MODEL", "claude-opus-5-6");

        List<AgentTool> salesTools = List.of(
            new SalesSummaryTool(db, today),
            new TopProductsTool(db, today));
        List<AgentTool> inventoryTools = List.of(
            new StockLevelsTool(db),
            new CreatePurchaseDraftTool(purchases));
        return new Team(client, model, salesTools, inventoryTools, line -> System.err.println(line));
    }

    private static void console(Team team, PurchaseService purchases) throws Exception {
        System.out.println("savdo-agent konsoli. Savol yozing (chiqish: /exit, tasdiqlash: /tasdiq <id>).");
        BotCommands commands = new BotCommands(Set.of(0L), purchases, team::ask, () -> "");
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        while (true) {
            System.out.print("\n> ");
            String line = in.readLine();
            if (line == null || "/exit".equals(line.strip())) {
                return;
            }
            if (line.isBlank()) {
                continue;
            }
            try {
                System.out.println(commands.handle(0L, "konsol", line));
            } catch (RuntimeException e) {
                System.out.println("Xato: " + e.getMessage());
            }
        }
    }

    private static void bot(Config config, Team team, PurchaseService purchases, DailyReport report)
            throws Exception {
        String token = config.get("TELEGRAM_BOT_TOKEN");
        if (token == null) {
            System.err.println("TELEGRAM_BOT_TOKEN .env da yo'q. @BotFather'dan olingan tokenni qo'ying.");
            System.exit(1);
        }
        Set<Long> allowed = Arrays.stream(config.get("TELEGRAM_ALLOWED_CHAT_IDS", "").split(","))
            .map(String::strip).filter(s -> !s.isEmpty()).map(Long::parseLong)
            .collect(Collectors.toSet());
        if (allowed.isEmpty()) {
            System.err.println("Diqqat: TELEGRAM_ALLOWED_CHAT_IDS bo'sh. Botga yozing: u chat ID'ingizni aytadi.");
        }

        ReportServer server = new ReportServer(
            config.get("REPORT_HOST", "127.0.0.1"),
            Integer.parseInt(config.get("REPORT_PORT", "8091")),
            config.get("REPORT_TOKEN"),
            report,
            team::ask);
        server.start();
        System.out.println("Hisobot endpointi: http://" + config.get("REPORT_HOST", "127.0.0.1") + ":"
            + server.port() + "/report/daily (POST /ask)");

        BotCommands commands = new BotCommands(allowed, purchases, team::ask, report::build);
        new TelegramBot(token, commands).run();
    }
}

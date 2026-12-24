package uz.savdo.agent.telegram;

import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import uz.savdo.agent.db.PurchaseService;

/**
 * Telegram xabarini qayta ishlash. Tarmoqdan alohida, shuning uchun test qilish oson.
 * /tasdiq faqat shu yerda: AI uni chaqira olmaydi, uni faqat ruxsat berilgan odam yozadi.
 */
public final class BotCommands {

    static final String HELP = """
        Savol yozing, masalan:
        • Bugun qancha sotdik?
        • Eng ko'p sotilgan 3 ta mahsulot qaysi?
        • Nima kam qoldi? Kerakli xaridga qoralama tayyorla.

        Buyruqlar:
        /qoralamalar — tasdiq kutayotgan xaridlar
        /tasdiq <id> — xaridni tasdiqlash
        /hisobot — kunlik hisobot""";

    private final Set<Long> allowedChats;
    private final PurchaseService purchases;
    private final Function<String, String> agent;
    private final Supplier<String> dailyReport;

    public BotCommands(Set<Long> allowedChats, PurchaseService purchases,
                       Function<String, String> agent, Supplier<String> dailyReport) {
        this.allowedChats = Set.copyOf(allowedChats);
        this.purchases = purchases;
        this.agent = agent;
        this.dailyReport = dailyReport;
    }

    public String handle(long chatId, String userName, String text) {
        if (!allowedChats.contains(chatId)) {
            return "Bu bot yopiq. Sizning chat ID: " + chatId
                + "\nEgasi uni .env dagi TELEGRAM_ALLOWED_CHAT_IDS ga qo'shishi kerak.";
        }
        String t = text == null ? "" : text.strip();
        if (t.isEmpty()) {
            return "Matnli savol yozing.";
        }
        String command = t.split("\\s+")[0].toLowerCase();
        // Guruhlarda buyruq /tasdiq@bot_nomi ko'rinishida keladi.
        int at = command.indexOf('@');
        if (at > 0) {
            command = command.substring(0, at);
        }
        return switch (command) {
            case "/start", "/help", "/yordam" -> HELP;
            case "/qoralamalar" -> purchases.listDrafts();
            case "/hisobot" -> dailyReport.get();
            case "/tasdiq" -> approve(t, userName, chatId);
            default -> t.startsWith("/") ? "Noma'lum buyruq.\n\n" + HELP : agent.apply(t);
        };
    }

    private String approve(String text, String userName, long chatId) {
        String[] parts = text.split("\\s+");
        if (parts.length != 2) {
            return "Foydalanish: /tasdiq <id>, masalan /tasdiq 3";
        }
        long id;
        try {
            id = Long.parseLong(parts[1].replace("#", ""));
        } catch (NumberFormatException e) {
            return "ID son bo'lishi kerak, masalan /tasdiq 3";
        }
        String who = userName == null || userName.isBlank() ? "chat:" + chatId : userName;
        return purchases.approve(id, who);
    }
}

package uz.savdo.agent.telegram;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Telegram Bot API bilan long polling (getUpdates). Kutubxonasiz, faqat java.net.http.
 * Token loglarga chiqarilmaydi.
 */
public final class TelegramBot {

    private static final int MAX_MESSAGE = 4000;

    private final String baseUrl;
    private final BotCommands commands;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final ObjectMapper json = new ObjectMapper();
    // Savollar parallel ishlaydi, shunda uzun javob boshqa chatni to'xtatib qo'ymaydi.
    private final ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();

    public TelegramBot(String token, BotCommands commands) {
        this.baseUrl = "https://api.telegram.org/bot" + token + "/";
        this.commands = commands;
    }

    public void run() throws InterruptedException {
        long offset = 0;
        System.out.println("Telegram bot ishga tushdi. To'xtatish: Ctrl+C");
        while (!Thread.currentThread().isInterrupted()) {
            try {
                JsonNode updates = call("getUpdates", Map.of("offset", offset, "timeout", 30), 40);
                for (JsonNode update : updates.path("result")) {
                    offset = update.path("update_id").asLong() + 1;
                    JsonNode message = update.path("message");
                    if (message.isMissingNode() || !message.has("text")) {
                        continue;
                    }
                    long chatId = message.path("chat").path("id").asLong();
                    String user = message.path("from").path("username").asText("");
                    String text = message.path("text").asText();
                    System.err.println("Xabar keldi: chat " + chatId);
                    workers.execute(() -> reply(chatId, user, text));
                }
            } catch (IOException e) {
                System.err.println("Telegram bilan aloqa xatosi: " + e.getClass().getSimpleName());
                Thread.sleep(3000);
            }
        }
    }

    private void reply(long chatId, String user, String text) {
        try {
            call("sendChatAction", Map.of("chat_id", chatId, "action", "typing"), 10);
            String answer;
            try {
                answer = commands.handle(chatId, user, text);
            } catch (RuntimeException | Error e) {
                System.err.println("Javob tayyorlashda xato: " + e);
                e.printStackTrace();
                answer = "Kechirasiz, xatolik bo'ldi. Birozdan keyin qayta urinib ko'ring.";
            }
            for (int i = 0; i < answer.length(); i += MAX_MESSAGE) {
                String part = answer.substring(i, Math.min(answer.length(), i + MAX_MESSAGE));
                call("sendMessage", Map.of("chat_id", chatId, "text", part), 15);
            }
            System.err.println("Javob yuborildi: chat " + chatId + ", " + answer.length() + " belgi");
        } catch (IOException e) {
            System.err.println("Xabar yuborilmadi: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private JsonNode call(String method, Map<String, Object> body, int timeoutSeconds)
            throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + method))
            .timeout(Duration.ofSeconds(timeoutSeconds))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(body)))
            .build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        JsonNode node = json.readTree(response.body());
        if (!node.path("ok").asBoolean(false)) {
            throw new IOException("Telegram " + method + " javobi: " + node.path("description").asText("?"));
        }
        return node;
    }
}

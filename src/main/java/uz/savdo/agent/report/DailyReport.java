package uz.savdo.agent.report;

import java.time.LocalDate;
import java.util.Map;
import java.util.function.Supplier;
import uz.savdo.agent.db.Database;
import uz.savdo.agent.db.PurchaseService;
import uz.savdo.agent.tools.SalesSummaryTool;
import uz.savdo.agent.tools.StockLevelsTool;
import uz.savdo.agent.tools.TopProductsTool;

/**
 * Kunlik hisobot. AI ishlatilmaydi: raqamlar to'g'ridan-to'g'ri SQL'dan olinadi,
 * shuning uchun arzon va har doim bir xil. n8n uni har kuni chaqirib, Telegram'ga yuboradi.
 */
public final class DailyReport {

    private final SalesSummaryTool sales;
    private final TopProductsTool top;
    private final StockLevelsTool stock;
    private final PurchaseService purchases;
    private final Supplier<LocalDate> today;

    public DailyReport(Database db, PurchaseService purchases, Supplier<LocalDate> today) {
        this.sales = new SalesSummaryTool(db, today);
        this.top = new TopProductsTool(db, today);
        this.stock = new StockLevelsTool(db);
        this.purchases = purchases;
        this.today = today;
    }

    public String build() {
        return "📊 Kunlik hisobot, " + today.get() + "\n\n"
            + "Bugungi sotuv:\n" + sales.run(Map.of("days", 1)) + "\n\n"
            + top.run(Map.of("limit", 3, "days", 7)) + "\n\n"
            + "Kam qolganlar:\n" + stock.run(Map.of("only_low", true)) + "\n\n"
            + "Tasdiq kutayotgan xaridlar:\n" + purchases.listDrafts();
    }
}

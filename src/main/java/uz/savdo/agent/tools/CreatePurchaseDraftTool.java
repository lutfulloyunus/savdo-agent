package uz.savdo.agent.tools;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import uz.savdo.agent.core.AgentTool;
import uz.savdo.agent.db.PurchaseService;

/** Xarid qoralamasini yaratadi. Tasdiqlay olmaydi: buni odam /tasdiq bilan qiladi. */
public final class CreatePurchaseDraftTool implements AgentTool {

    private final PurchaseService purchases;

    public CreatePurchaseDraftTool(PurchaseService purchases) {
        this.purchases = purchases;
    }

    @Override
    public String name() {
        return "create_purchase_draft";
    }

    @Override
    public String description() {
        return "Mahsulotni sotib olish uchun QORALAMA yaratadi. Qoralama faqat odam /tasdiq <id> yozganda tasdiqlanadi. "
            + "Mahsulot nomini stock_levels natijasidagidek aniq yozing.";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of(
            "product_name", Map.of("type", "string", "description", "Mahsulot nomi, masalan \"Sut 1L\""),
            "qty", Map.of("type", "number", "exclusiveMinimum", 0, "description", "Sotib olinadigan miqdor"),
            "reason", Map.of("type", "string", "description", "Qisqa sabab"));
    }

    @Override
    public List<String> required() {
        return List.of("product_name", "qty");
    }

    @Override
    public String run(Map<String, Object> input) {
        String product = Inputs.text(input, "product_name");
        BigDecimal qty = Inputs.positiveDecimal(input, "qty");
        Object reason = input.get("reason");
        long id = purchases.createDraft(product, qty, reason == null ? null : reason.toString());
        return "Qoralama #" + id + " yaratildi: " + product + ", " + Money.qty(qty)
            + ". Tasdiqlash uchun foydalanuvchi /tasdiq " + id + " yozishi kerak.";
    }
}

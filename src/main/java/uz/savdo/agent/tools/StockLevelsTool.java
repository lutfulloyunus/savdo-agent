package uz.savdo.agent.tools;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import uz.savdo.agent.core.AgentTool;
import uz.savdo.agent.db.Database;

/** Ombordagi qoldiqlar. onlyLow=true bo'lsa faqat minimumdan kamlari. */
public final class StockLevelsTool implements AgentTool {

    private final Database db;

    public StockLevelsTool(Database db) {
        this.db = db;
    }

    @Override
    public String name() {
        return "stock_levels";
    }

    @Override
    public String description() {
        return "Ombordagi mahsulot qoldiqlari va minimal qoldiq. only_low=true bo'lsa faqat minimumdan kam qolganlar.";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("only_low", Map.of(
            "type", "boolean", "description", "Faqat kam qolganlarni ko'rsatish"));
    }

    @Override
    public String run(Map<String, Object> input) {
        boolean onlyLow = Boolean.parseBoolean(String.valueOf(input.getOrDefault("only_low", false)));
        String sql = """
            SELECT p.name, p.unit, s.qty, s.min_qty
            FROM stock s JOIN product p ON p.id = s.product_id
            """ + (onlyLow ? "WHERE s.qty < s.min_qty " : "") + "ORDER BY p.name";
        StringBuilder out = new StringBuilder();
        try (Connection c = db.connect(); PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                out.append(rs.getString(1)).append(": ")
                    .append(Money.qty(rs.getBigDecimal(3))).append(' ').append(rs.getString(2))
                    .append(" (minimum ").append(Money.qty(rs.getBigDecimal(4))).append(")\n");
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Qoldiqni o'qib bo'lmadi", e);
        }
        if (out.isEmpty()) {
            return onlyLow ? "Kam qolgan mahsulot yo'q." : "Omborda mahsulot yo'q.";
        }
        return out.toString().strip();
    }
}

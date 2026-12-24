package uz.savdo.agent.tools;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Map;
import java.util.function.Supplier;
import uz.savdo.agent.core.AgentTool;
import uz.savdo.agent.db.Database;

/**
 * Yangi asbob: eng ko'p sotilgan mahsulotlar (miqdor bo'yicha).
 * Teng miqdorda summa kattarog'i, keyin nom bo'yicha tartiblanadi, shuning uchun natija doim bir xil.
 */
public final class TopProductsTool implements AgentTool {

    private final Database db;
    private final Supplier<LocalDate> today;

    public TopProductsTool(Database db, Supplier<LocalDate> today) {
        this.db = db;
        this.today = today;
    }

    @Override
    public String name() {
        return "top_products";
    }

    @Override
    public String description() {
        return "Oxirgi N kunda eng ko'p sotilgan mahsulotlar reytingi (sotilgan miqdor bo'yicha), "
            + "har biri uchun miqdor va summa. Standart: 3 ta mahsulot, 30 kun.";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of(
            "limit", Map.of("type", "integer", "minimum", 1, "maximum", 10,
                "description", "Nechta mahsulot, standart 3"),
            "days", Map.of("type", "integer", "minimum", 1, "maximum", 365,
                "description", "Necha kunlik davr (bugun ham kiradi), standart 30"));
    }

    @Override
    public String run(Map<String, Object> input) {
        int limit = Inputs.intIn(input, "limit", 3, 1, 10);
        int days = Inputs.intIn(input, "days", 30, 1, 365);
        LocalDate to = today.get();
        LocalDate from = to.minusDays(days - 1L);
        String sql = """
            SELECT p.name, p.unit, SUM(s.qty) AS total_qty, SUM(s.amount) AS total_amount
            FROM sale s JOIN product p ON p.id = s.product_id
            WHERE s.sold_on BETWEEN ? AND ?
            GROUP BY p.name, p.unit
            ORDER BY total_qty DESC, total_amount DESC, p.name
            LIMIT ?""";
        StringBuilder out = new StringBuilder("Eng ko'p sotilganlar, " + from + " — " + to + ":\n");
        int rank = 0;
        try (Connection c = db.connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, from);
            ps.setObject(2, to);
            ps.setInt(3, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rank++;
                    out.append(rank).append(". ").append(rs.getString(1)).append(" — ")
                        .append(Money.qty(rs.getBigDecimal(3))).append(' ').append(rs.getString(2))
                        .append(", ").append(Money.som(rs.getBigDecimal(4))).append('\n');
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Reytingni o'qib bo'lmadi", e);
        }
        if (rank == 0) {
            return "Bu davrda sotuv yo'q (" + from + " — " + to + ").";
        }
        return out.toString().strip();
    }
}

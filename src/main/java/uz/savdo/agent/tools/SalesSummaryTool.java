package uz.savdo.agent.tools;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Map;
import java.util.function.Supplier;
import uz.savdo.agent.core.AgentTool;
import uz.savdo.agent.db.Database;

/** Oxirgi N kundagi jami sotuv: summa, miqdor, cheklar soni. */
public final class SalesSummaryTool implements AgentTool {

    private final Database db;
    private final Supplier<LocalDate> today;

    public SalesSummaryTool(Database db, Supplier<LocalDate> today) {
        this.db = db;
        this.today = today;
    }

    @Override
    public String name() {
        return "sales_summary";
    }

    @Override
    public String description() {
        return "Oxirgi N kun (bugun ham kiradi) bo'yicha jami sotuv summasi, sotilgan miqdor va yozuvlar soni. "
            + "days=1 bugungi sotuv.";
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("days", Map.of(
            "type", "integer", "minimum", 1, "maximum", 365,
            "description", "Necha kunlik davr, standart 7"));
    }

    @Override
    public String run(Map<String, Object> input) {
        int days = Inputs.intIn(input, "days", 7, 1, 365);
        LocalDate from = today.get().minusDays(days - 1L);
        String sql = """
            SELECT COALESCE(SUM(amount), 0), COALESCE(SUM(qty), 0), COUNT(*)
            FROM sale WHERE sold_on BETWEEN ? AND ?""";
        try (Connection c = db.connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setObject(1, from);
            ps.setObject(2, today.get());
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                BigDecimal amount = rs.getBigDecimal(1);
                BigDecimal qty = rs.getBigDecimal(2);
                return "Davr: " + from + " — " + today.get() + " (" + days + " kun)\n"
                    + "Jami sotuv: " + Money.som(amount) + "\n"
                    + "Sotilgan miqdor: " + Money.qty(qty) + "\n"
                    + "Yozuvlar: " + rs.getInt(3);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Sotuvni o'qib bo'lmadi", e);
        }
    }
}

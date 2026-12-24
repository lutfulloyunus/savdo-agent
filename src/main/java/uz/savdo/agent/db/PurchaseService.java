package uz.savdo.agent.db;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import uz.savdo.agent.tools.Money;

/**
 * Xarid qoralamalari. Agent faqat {@link #createDraft} ni chaqira oladi.
 * {@link #approve} ni faqat odam Telegram'dagi /tasdiq buyrug'i orqali chaqiradi:
 * bu metod hech qaysi agent asbobiga ulanmagan.
 */
public final class PurchaseService {

    private final Database db;

    public PurchaseService(Database db) {
        this.db = db;
    }

    public long createDraft(String productName, BigDecimal qty, String reason) {
        if (qty == null || qty.signum() <= 0) {
            throw new IllegalArgumentException("Miqdor musbat bo'lishi kerak");
        }
        try (Connection c = db.connect()) {
            int productId = findProduct(c, productName);
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO purchase_draft(product_id, qty, reason) VALUES (?,?,?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setInt(1, productId);
                ps.setBigDecimal(2, qty);
                ps.setString(3, reason);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    keys.next();
                    return keys.getLong(1);
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Qoralama saqlanmadi", e);
        }
    }

    /** Qoralamani tasdiqlaydi. Faqat DRAFT holatidagisi tasdiqlanadi. */
    public String approve(long draftId, String approvedBy) {
        try (Connection c = db.connect(); PreparedStatement ps = c.prepareStatement("""
                UPDATE purchase_draft
                SET status = 'APPROVED', approved_by = ?, approved_at = CURRENT_TIMESTAMP
                WHERE id = ? AND status = 'DRAFT'""")) {
            ps.setString(1, approvedBy);
            ps.setLong(2, draftId);
            if (ps.executeUpdate() == 1) {
                return "✅ #" + draftId + " xarid tasdiqlandi.";
            }
            return "#" + draftId + " topilmadi yoki allaqachon tasdiqlangan.";
        } catch (SQLException e) {
            throw new IllegalStateException("Tasdiqlab bo'lmadi", e);
        }
    }

    public String status(long draftId) {
        try (Connection c = db.connect(); PreparedStatement ps = c.prepareStatement(
                "SELECT status FROM purchase_draft WHERE id = ?")) {
            ps.setLong(1, draftId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    public String listDrafts() {
        StringBuilder out = new StringBuilder();
        try (Connection c = db.connect(); PreparedStatement ps = c.prepareStatement("""
                SELECT d.id, p.name, d.qty, p.unit, d.reason
                FROM purchase_draft d JOIN product p ON p.id = d.product_id
                WHERE d.status = 'DRAFT' ORDER BY d.id""");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                out.append('#').append(rs.getLong(1)).append(" — ").append(rs.getString(2)).append(", ")
                    .append(Money.qty(rs.getBigDecimal(3))).append(' ').append(rs.getString(4));
                String reason = rs.getString(5);
                if (reason != null && !reason.isBlank()) {
                    out.append(" (").append(reason).append(')');
                }
                out.append('\n');
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
        return out.isEmpty() ? "Tasdiq kutayotgan qoralama yo'q." : out.toString().strip();
    }

    private static int findProduct(Connection c, String name) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT id FROM product WHERE LOWER(name) = LOWER(?)")) {
            ps.setString(1, name.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        }
        throw new IllegalArgumentException("Mahsulot topilmadi: " + name
            + ". Aniq nomni stock_levels asbobidan oling.");
    }
}

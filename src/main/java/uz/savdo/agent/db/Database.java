package uz.savdo.agent.db;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;

/**
 * Kichik do'kon bazasi (H2). Jadval: mahsulot, qoldiq, sotuv, xarid qoralamasi.
 * Bo'sh bo'lsa, oxirgi 30 kunlik namunaviy sotuvlar bilan to'ldiriladi.
 */
public final class Database {

    private final String url;

    public Database(String url) {
        this.url = url;
    }

    /** Testlar uchun: har safar toza xotiradagi baza. */
    public static Database inMemory(String name) {
        return new Database("jdbc:h2:mem:" + name + ";DB_CLOSE_DELAY=-1");
    }

    public Connection connect() throws SQLException {
        return DriverManager.getConnection(url, "sa", "");
    }

    public void migrate() {
        try (Connection c = connect(); Statement st = c.createStatement()) {
            st.execute("""
                CREATE TABLE IF NOT EXISTS product (
                    id      INT PRIMARY KEY,
                    name    VARCHAR(100) NOT NULL UNIQUE,
                    unit    VARCHAR(20)  NOT NULL,
                    price   NUMERIC(19,4) NOT NULL
                )""");
            st.execute("""
                CREATE TABLE IF NOT EXISTS stock (
                    product_id INT PRIMARY KEY REFERENCES product(id),
                    qty        NUMERIC(19,4) NOT NULL,
                    min_qty    NUMERIC(19,4) NOT NULL
                )""");
            st.execute("""
                CREATE TABLE IF NOT EXISTS sale (
                    id         IDENTITY PRIMARY KEY,
                    product_id INT NOT NULL REFERENCES product(id),
                    qty        NUMERIC(19,4) NOT NULL,
                    amount     NUMERIC(19,4) NOT NULL,
                    sold_on    DATE NOT NULL
                )""");
            st.execute("""
                CREATE TABLE IF NOT EXISTS purchase_draft (
                    id          IDENTITY PRIMARY KEY,
                    product_id  INT NOT NULL REFERENCES product(id),
                    qty         NUMERIC(19,4) NOT NULL,
                    reason      VARCHAR(500),
                    status      VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
                    created_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    approved_by VARCHAR(100),
                    approved_at TIMESTAMP
                )""");
        } catch (SQLException e) {
            throw new IllegalStateException("Bazani tayyorlab bo'lmadi", e);
        }
    }

    /** Baza bo'sh bo'lsa namunaviy ma'lumot qo'shadi (bugungi sanaga nisbatan). */
    public void seedIfEmpty(LocalDate today) {
        try (Connection c = connect()) {
            try (ResultSet rs = c.createStatement().executeQuery("SELECT COUNT(*) FROM product")) {
                rs.next();
                if (rs.getInt(1) > 0) {
                    return;
                }
            }
            c.setAutoCommit(false);
            Object[][] products = {
                // id, nom, birlik, narx, qoldiq, min qoldiq
                {1, "Non", "dona", "4000", "120", "50"},
                {2, "Sut 1L", "dona", "12000", "18", "30"},
                {3, "Un 1kg", "kg", "9000", "200", "60"},
                {4, "Shakar 1kg", "kg", "14000", "8", "25"},
                {5, "Choy 100g", "dona", "18000", "40", "10"},
                {6, "Yog' 1L", "dona", "26000", "15", "12"},
                {7, "Guruch 1kg", "kg", "21000", "90", "20"},
                {8, "Tuxum 10 dona", "quti", "16000", "5", "15"},
            };
            try (PreparedStatement p = c.prepareStatement("INSERT INTO product VALUES (?,?,?,?)");
                 PreparedStatement s = c.prepareStatement("INSERT INTO stock VALUES (?,?,?)")) {
                for (Object[] row : products) {
                    p.setInt(1, (Integer) row[0]);
                    p.setString(2, (String) row[1]);
                    p.setString(3, (String) row[2]);
                    p.setBigDecimal(4, new BigDecimal((String) row[3]));
                    p.addBatch();
                    s.setInt(1, (Integer) row[0]);
                    s.setBigDecimal(2, new BigDecimal((String) row[4]));
                    s.setBigDecimal(3, new BigDecimal((String) row[5]));
                    s.addBatch();
                }
                p.executeBatch();
                s.executeBatch();
            }
            // Har mahsulot uchun kunlik sotuv: o'zgarmas formula, shuning uchun natija takrorlanadi.
            int[] base = {40, 12, 9, 6, 3, 4, 7, 5};
            try (PreparedStatement sale = c.prepareStatement(
                    "INSERT INTO sale(product_id, qty, amount, sold_on) VALUES (?,?,?,?)")) {
                for (int day = 0; day < 30; day++) {
                    for (int i = 0; i < products.length; i++) {
                        int qty = base[i] + (i * 7 + day * 3) % 9;
                        BigDecimal price = new BigDecimal((String) products[i][3]);
                        sale.setInt(1, (Integer) products[i][0]);
                        sale.setBigDecimal(2, BigDecimal.valueOf(qty));
                        sale.setBigDecimal(3, price.multiply(BigDecimal.valueOf(qty)));
                        sale.setObject(4, today.minusDays(day));
                        sale.addBatch();
                    }
                }
                sale.executeBatch();
            }
            c.commit();
        } catch (SQLException e) {
            throw new IllegalStateException("Namunaviy ma'lumot qo'shilmadi", e);
        }
    }
}

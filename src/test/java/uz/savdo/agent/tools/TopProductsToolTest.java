package uz.savdo.agent.tools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uz.savdo.agent.db.Database;

class TopProductsToolTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 24);

    private Database db;
    private TopProductsTool tool;

    @BeforeEach
    void setUp() {
        db = Database.inMemory("top-" + UUID.randomUUID());
        db.migrate();
        db.seedIfEmpty(TODAY);
        tool = new TopProductsTool(db, () -> TODAY);
    }

    @Test
    void defaultIsTopThreeForThirtyDays() {
        String result = tool.run(Map.of());

        assertThat(result).isEqualTo("""
            Eng ko'p sotilganlar, 2026-11-25 — 2026-12-24:
            1. Non — 1290 dona, 5 160 000 so'm
            2. Sut 1L — 480 dona, 5 760 000 so'm
            3. Un 1kg — 420 kg, 3 780 000 so'm""");
    }

    @Test
    void respectsLimitAndDays() {
        String result = tool.run(Map.of("limit", 5, "days", 1));

        assertThat(result.lines()).containsExactly(
            "Eng ko'p sotilganlar, 2026-12-24 — 2026-12-24:",
            "1. Non — 40 dona, 160 000 so'm",
            "2. Sut 1L — 19 dona, 228 000 so'm",
            "3. Un 1kg — 14 kg, 126 000 so'm",
            "4. Guruch 1kg — 13 kg, 273 000 so'm",
            "5. Yog' 1L — 12 dona, 312 000 so'm");
    }

    @Test
    void acceptsNumbersSentAsStringsOrDecimals() {
        Map<String, Object> input = new HashMap<>();
        input.put("limit", "2");
        input.put("days", 1.0);

        assertThat(tool.run(input).lines()).hasSize(3);
    }

    @Test
    void equalQuantityIsOrderedByAmountThenName() throws Exception {
        Database empty = Database.inMemory("tie-" + UUID.randomUUID());
        empty.migrate();
        try (Connection c = empty.connect(); Statement st = c.createStatement()) {
            st.execute("INSERT INTO product VALUES (1,'Arzon','dona',1000),(2,'Qimmat','dona',5000),(3,'Boshqa','dona',5000)");
            st.execute("INSERT INTO sale(product_id, qty, amount, sold_on) VALUES "
                + "(1, 10, 10000, DATE '2026-12-24'), (2, 10, 50000, DATE '2026-12-24'), (3, 10, 50000, DATE '2026-12-24')");
        }

        String result = new TopProductsTool(empty, () -> TODAY).run(Map.of());

        assertThat(result.lines()).containsExactly(
            "Eng ko'p sotilganlar, 2026-11-25 — 2026-12-24:",
            "1. Boshqa — 10 dona, 50 000 so'm",
            "2. Qimmat — 10 dona, 50 000 so'm",
            "3. Arzon — 10 dona, 10 000 so'm");
    }

    @Test
    void ignoresSalesOutsideThePeriod() {
        String result = new TopProductsTool(db, () -> TODAY.plusDays(400)).run(Map.of("days", 7));

        assertThat(result).startsWith("Bu davrda sotuv yo'q");
    }

    @Test
    void rejectsLimitOutOfRange() {
        assertThatThrownBy(() -> tool.run(Map.of("limit", 0)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("limit");
        assertThatThrownBy(() -> tool.run(Map.of("limit", 11)))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNonIntegerDays() {
        assertThatThrownBy(() -> tool.run(Map.of("days", 2.5)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("butun son");
        assertThatThrownBy(() -> tool.run(Map.of("days", "bir hafta")))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void describesItselfForClaude() {
        assertThat(tool.name()).isEqualTo("top_products");
        assertThat(tool.properties()).containsOnlyKeys("limit", "days");
        assertThat(tool.required()).isEmpty();
    }
}

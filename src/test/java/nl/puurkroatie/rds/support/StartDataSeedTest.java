package nl.puurkroatie.rds.support;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * De startdata van de app (db/seed: De Kwinne) bovenop de basis (db/migration), in een eigen schema van de embedded
 * database. Zo blijft bewaakt dat een lege database na een deploy weer precies deze stand krijgt, ook als er later
 * migraties bijkomen.
 */
@SpringBootTest
class StartDataSeedTest {

    private static final String SCHEMA = "startdata_check";

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void dropSchema() {
        jdbcTemplate.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    @Test
    void emptySchema_getsThePlatformAdminAndDeKwinneWithItsBookings() {
        Flyway.configure()
                .dataSource(dataSource)
                .schemas(SCHEMA)
                .locations("classpath:db/migration", "classpath:db/seed")
                .load()
                .migrate();

        assertEquals(List.of(Map.of("user_name", "admin", "system_key", "ADMIN", "name", "RDS Platform"),
                        Map.of("user_name", "kees.bosma", "system_key", "MANAGER", "name", "De Kwinne")),
                jdbcTemplate.queryForList("""
                        SELECT a.user_name, r.system_key, o.name
                        FROM %1$s.account a
                        JOIN %1$s.account_role ar ON ar.account_id = a.account_id
                        JOIN %1$s.role r ON r.role_id = ar.role_id
                        JOIN %1$s.organization o ON o.organization_id = a.tenant_organization
                        ORDER BY a.user_name""".formatted(SCHEMA)));

        // 8 in het hoogseizoen (gezin van 4), 2 in het voorseizoen en 2 in het naseizoen (2 reizigers)
        assertEquals(12, count("booking"));
        assertEquals(8 * 4 + 4 * 2, count("traveler"));
        Integer highSeason = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM (
                    SELECT b.booking_id FROM %1$s.booking b JOIN %1$s.booking_line l ON l.booking_id = b.booking_id
                    GROUP BY b.booking_id HAVING EXTRACT(MONTH FROM min(l.from_date)) IN (7, 8)) x""".formatted(SCHEMA),
                Integer.class);
        assertEquals(8, highSeason);

        // De systeemrollen hebben hun rechten uit het sjabloon gekregen.
        Integer rolesWithoutRights = jdbcTemplate.queryForObject("""
                SELECT count(*) FROM %1$s.role r
                WHERE NOT EXISTS (SELECT 1 FROM %1$s.role_authority ra WHERE ra.role_id = r.role_id)""".formatted(SCHEMA),
                Integer.class);
        assertEquals(0, rolesWithoutRights);

        assertPurchaseSeed();
    }

    /** De inkoop van De Kwinne (V6.1): facturen bij de boekingen en een afgeronde betaalrun die klopt met de termijnen. */
    private void assertPurchaseSeed() {
        // Een bevestigde inkooppost per verblijf van de 7 boekingen met status BOEKING, elk met aanbetaling en restant.
        assertEquals(18, count("booking_cost"));
        assertEquals(36, count("booking_cost_installment"));
        assertEquals(0, query("""
                SELECT count(*) FROM %1$s.booking_cost c JOIN %1$s.booking b ON b.booking_id = c.booking_id
                WHERE b.booking_status <> 'BOEKING' OR c.price_status <> 'CONFIRMED'"""));
        assertEquals(0, query("""
                SELECT count(*) FROM %1$s.booking_cost c
                WHERE c.purchase_price <> (SELECT sum(i.amount) FROM %1$s.booking_cost_installment i
                                           WHERE i.booking_cost_id = c.booking_cost_id)"""), "Termijnen tellen op tot de prijs");

        // Drie goedgekeurde facturen; het totaal is de som van de regels.
        assertEquals(3, query("SELECT count(*) FROM %1$s.purchase_invoice WHERE status = 'APPROVED'"));
        assertEquals(0, query("""
                SELECT count(*) FROM %1$s.purchase_invoice f
                WHERE f.total_amount <> (SELECT sum(l.amount) FROM %1$s.purchase_invoice_line l
                                         WHERE l.purchase_invoice_id = f.purchase_invoice_id)"""));
        // Vrijgegeven: 10 aanbetalingen (alle gefactureerde posten) en 3 restanten (de volledige factuur van Kvarner).
        assertEquals(13, query("SELECT count(*) FROM %1$s.booking_cost_installment WHERE released_at IS NOT NULL"));

        // De afgeronde betaalrun: twee betaalde overboekingen, verdeeld over 7 aanbetalingen, met betaalbestand.
        assertEquals(1, query("""
                SELECT count(*) FROM %1$s.payment_batch WHERE status = 'COMPLETED' AND pain001_file IS NOT NULL"""));
        assertEquals(2, query("SELECT count(*) FROM %1$s.supplier_payment WHERE status = 'PAID' AND payment_batch_id IS NOT NULL"));
        assertEquals(7, count("supplier_payment_allocation"));
        assertEquals(0, query("""
                SELECT count(*) FROM %1$s.supplier_payment p
                WHERE p.amount <> (SELECT sum(a.amount) FROM %1$s.supplier_payment_allocation a
                                   WHERE a.supplier_payment_id = p.supplier_payment_id)"""));
        assertEquals(0, query("""
                SELECT count(*) FROM %1$s.supplier_payment_allocation a
                JOIN %1$s.booking_cost_installment i ON i.booking_cost_installment_id = a.booking_cost_installment_id
                WHERE a.amount <> i.amount OR i.kind <> 'DEPOSIT' OR i.released_at IS NULL"""));
        assertEquals(2, query("""
                SELECT count(*) FROM %1$s.payment_batch b, %1$s.supplier_payment p
                WHERE p.payment_batch_id = b.payment_batch_id
                  AND position(p.end_to_end_id IN convert_from(b.pain001_file, 'UTF8')) > 0"""), "Het bestand noemt beide kenmerken");

        // Het afschrift: beide overboekingen automatisch gekoppeld, de bankkosten opzijgezet.
        assertEquals(2, query("""
                SELECT count(*) FROM %1$s.bank_transaction t JOIN %1$s.supplier_payment p ON p.supplier_payment_id = t.supplier_payment_id
                WHERE t.match_type = 'AUTOMATIC' AND t.amount = -p.amount AND t.end_to_end_id = p.end_to_end_id"""));
        assertEquals(1, query("SELECT count(*) FROM %1$s.bank_transaction WHERE ignored"));

        // Klaar voor de volgende run: de aanbetalingen van Dalmacija (vrijgegeven, nog niet betaald).
        assertEquals(3, query("""
                SELECT count(*) FROM %1$s.booking_cost_installment i
                WHERE i.released_at IS NOT NULL AND i.kind = 'DEPOSIT'
                  AND NOT EXISTS (SELECT 1 FROM %1$s.supplier_payment_allocation a
                                  WHERE a.booking_cost_installment_id = i.booking_cost_installment_id)"""));
    }

    @Test
    void purchaseSeed_leavesADatabaseAlone_whereDeKwinneAlreadyChanged() {
        Flyway.configure().dataSource(dataSource).schemas(SCHEMA)
                .locations("classpath:db/migration", "classpath:db/seed").target("6").load().migrate();
        // Er is al met De Kwinne gewerkt: een verblijf is weg.
        jdbcTemplate.update("DELETE FROM " + SCHEMA + ".booking_line WHERE booking_line_id = 'db000000-0000-0000-0000-000000000001'");

        Flyway.configure().dataSource(dataSource).schemas(SCHEMA)
                .locations("classpath:db/migration", "classpath:db/seed").load().migrate();

        assertEquals(0, count("booking_cost"));
        assertEquals(0, count("purchase_invoice"));
        assertEquals(1, query("SELECT count(*) FROM %1$s.flyway_schema_history WHERE version = '6.1' AND success"));
    }

    private int query(String sql) {
        Integer n = jdbcTemplate.queryForObject(sql.formatted(SCHEMA), Integer.class);
        return n == null ? 0 : n;
    }

    private int count(String table) {
        Integer n = jdbcTemplate.queryForObject("SELECT count(*) FROM " + SCHEMA + "." + table, Integer.class);
        return n == null ? 0 : n;
    }
}

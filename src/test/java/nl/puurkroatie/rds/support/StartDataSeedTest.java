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
    }

    private int count(String table) {
        Integer n = jdbcTemplate.queryForObject("SELECT count(*) FROM " + SCHEMA + "." + table, Integer.class);
        return n == null ? 0 : n;
    }
}

package nl.puurkroatie.rds.support;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Bewaakt de testopzet: de tests draaien tegen de tijdelijke embedded PostgreSQL met schone Flyway-seeddata,
 * en nooit tegen de lokale ontwikkeldatabase of een omgevingsdatabase.
 */
@SpringBootTest
class TestDatabaseIsolationTest {

    @Value("${spring.datasource.url}")
    private String datasourceUrl;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void testsUseTheEmbeddedDatabaseNotTheLocalOne() {
        assertFalse(datasourceUrl.contains("rdsdb"), "Tests mogen niet tegen rdsdb draaien: " + datasourceUrl);
        assertFalse(datasourceUrl.contains(":5432"), "Tests mogen niet op de standaardpoort draaien: " + datasourceUrl);
    }

    @Test
    void databaseContainsOnlyTheBaselineAndTheTestData() {
        Integer migrations = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE success AND version IN ('1', '2')", Integer.class);
        assertEquals(2, migrations, "De basis (V1) en de testdata (V2 uit db/testdata) moeten gedraaid zijn");

        // Vaste testdata: precies deze twee medewerkers-organisaties horen bij de testaannames (zie AbstractControllerTest).
        Integer seededOrganizations = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM organization WHERE organization_id IN "
                        + "('a1000000-0000-0000-0000-000000000001', 'a1000000-0000-0000-0000-000000000002')",
                Integer.class);
        assertEquals(2, seededOrganizations);

        // De startdata van de app (db/seed) hoort niet in de tests.
        Integer deKwinne = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM organization WHERE name = 'De Kwinne'", Integer.class);
        assertEquals(0, deKwinne);
    }
}

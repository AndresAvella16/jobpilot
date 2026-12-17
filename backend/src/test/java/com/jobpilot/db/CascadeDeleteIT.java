package com.jobpilot.db;

import static org.assertj.core.api.Assertions.assertThat;

import com.jobpilot.support.PostgresTestcontainer;
import com.jobpilot.support.TestRows;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** CA 5: borrar un usuario elimina en cascada todos sus datos y no toca los de otros usuarios. */
@SpringBootTest
@Import(PostgresTestcontainer.class)
@Transactional
class CascadeDeleteIT {

    private static final List<String> TABLES = List.of(
            "users", "profiles", "profile_skills", "experiences", "job_offers", "offer_requirements",
            "match_analyses", "requirement_matches", "generated_documents", "applications",
            "application_status_history", "job_search_preferences", "offer_suggestions");

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void borrarUnUsuarioEliminaEnCascadaTodosSusDatos() {
        TestRows rows = new TestRows(jdbc);
        Map<String, Long> before = counts();
        UUID deleted = createUserWithAllData(rows);
        createUserWithAllData(rows);

        Map<String, Long> withBoth = counts();
        TABLES.forEach(table -> assertThat(withBoth.get(table))
                .as("filas de %s con los dos usuarios", table)
                .isEqualTo(before.get(table) + 2));

        jdbc.update("DELETE FROM users WHERE id = ?", deleted);

        Map<String, Long> after = counts();
        TABLES.forEach(table -> assertThat(after.get(table))
                .as("filas de %s tras borrar un usuario", table)
                .isEqualTo(before.get(table) + 1));
    }

    /** JP-DB-02: el catálogo de ofertas externas es común a todos los usuarios y no se borra con ninguno. */
    @Test
    void borrarUnUsuarioConservaElCatalogoDeOfertasExternas() {
        TestRows rows = new TestRows(jdbc);
        UUID deleted = createUserWithAllData(rows);
        long before = externalOffers();
        assertThat(before).isPositive();

        jdbc.update("DELETE FROM users WHERE id = ?", deleted);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM offer_suggestions WHERE user_id = ?", Long.class, deleted))
                .isZero();
        assertThat(externalOffers()).isEqualTo(before);
    }

    /** Una fila por tabla; la sugerencia está en INTERESA y enlazada a la oferta, el caso con más claves foráneas. */
    private UUID createUserWithAllData(TestRows rows) {
        UUID user = rows.userWithAllMvpData();
        UUID offer = jdbc.queryForObject("SELECT id FROM job_offers WHERE user_id = ?", UUID.class, user);
        rows.searchPreferences(user);
        rows.suggestion(user, "INTERESA", null, TestRows.DEDUP_KEY, offer);
        return user;
    }

    private long externalOffers() {
        return jdbc.queryForObject("SELECT count(*) FROM external_offers", Long.class);
    }

    private Map<String, Long> counts() {
        return TABLES.stream().collect(Collectors.toMap(Function.identity(),
                table -> jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class)));
    }
}

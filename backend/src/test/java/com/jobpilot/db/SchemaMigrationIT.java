package com.jobpilot.db;

import static org.assertj.core.api.Assertions.assertThat;

import com.jobpilot.support.EmptyDatabases;
import com.jobpilot.support.PostgresTestcontainer;
import com.jobpilot.support.TestRows;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * CA 1: Flyway aplica las migraciones sobre un PostgreSQL 16 vacío y crea las 15 tablas (11 del MVP y 4 de la
 * búsqueda automática, JP-DB-02) y los índices de la sección 3.2.
 */
@SpringBootTest
@Import(PostgresTestcontainer.class)
class SchemaMigrationIT {

    private static final List<String> MVP_TABLES = List.of(
            "users", "profiles", "profile_skills", "experiences", "job_offers", "offer_requirements",
            "match_analyses", "requirement_matches", "generated_documents", "applications",
            "application_status_history");

    private static final List<String> JOB_SEARCH_TABLES = List.of(
            "job_search_preferences", "external_offers", "offer_suggestions", "job_source_daily_usage");

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PostgreSQLContainer postgres;

    @Test
    void flywayAplicaLaMigracionInicial() {
        List<String> versions = jdbc.queryForList(
                "SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank", String.class);
        assertThat(versions).startsWith("1");
    }

    @Test
    void existenLasQuinceTablasDelModelo() {
        List<String> tables = jdbc.queryForList("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = 'public' AND table_type = 'BASE TABLE'
                  AND table_name <> 'flyway_schema_history'""", String.class);

        assertThat(tables).hasSize(15).containsAll(MVP_TABLES).containsAll(JOB_SEARCH_TABLES);
    }

    @Test
    void existenLosIndicesDeLaSeccion32() {
        Map<String, String> indexes = jdbc.queryForList(
                        "SELECT indexname, indexdef FROM pg_indexes WHERE schemaname = 'public'")
                .stream()
                .collect(Collectors.toMap(row -> (String) row.get("indexname"), row -> (String) row.get("indexdef")));

        Map<String, String> expected = Map.ofEntries(
                Map.entry("uq_users_email", "UNIQUE INDEX uq_users_email ON public.users USING btree (email)"),
                Map.entry("uq_profiles_user_id", "UNIQUE INDEX uq_profiles_user_id ON public.profiles USING btree (user_id)"),
                Map.entry("ux_profile_skills_profile_lower_name",
                        "UNIQUE INDEX ux_profile_skills_profile_lower_name ON public.profile_skills USING btree (profile_id, lower((name)::text))"),
                Map.entry("ix_experiences_profile_sort",
                        "INDEX ix_experiences_profile_sort ON public.experiences USING btree (profile_id, sort_order)"),
                Map.entry("ix_job_offers_user_created",
                        "INDEX ix_job_offers_user_created ON public.job_offers USING btree (user_id, created_at DESC)"),
                Map.entry("uq_job_offers_id_user",
                        "UNIQUE INDEX uq_job_offers_id_user ON public.job_offers USING btree (id, user_id)"),
                Map.entry("uq_offer_requirements_offer_id",
                        "UNIQUE INDEX uq_offer_requirements_offer_id ON public.offer_requirements USING btree (offer_id, id)"),
                Map.entry("ix_match_analyses_offer_created",
                        "INDEX ix_match_analyses_offer_created ON public.match_analyses USING btree (offer_id, created_at DESC)"),
                Map.entry("ix_match_analyses_profile",
                        "INDEX ix_match_analyses_profile ON public.match_analyses USING btree (profile_id)"),
                Map.entry("uq_match_analyses_offer_id",
                        "UNIQUE INDEX uq_match_analyses_offer_id ON public.match_analyses USING btree (offer_id, id)"),
                Map.entry("uq_requirement_matches_analysis_requirement",
                        "UNIQUE INDEX uq_requirement_matches_analysis_requirement ON public.requirement_matches USING btree (analysis_id, requirement_id)"),
                Map.entry("ix_requirement_matches_offer_requirement",
                        "INDEX ix_requirement_matches_offer_requirement ON public.requirement_matches USING btree (offer_id, requirement_id)"),
                Map.entry("uq_generated_documents_offer_type_version",
                        "UNIQUE INDEX uq_generated_documents_offer_type_version ON public.generated_documents USING btree (offer_id, type, version)"),
                Map.entry("uq_applications_offer",
                        "UNIQUE INDEX uq_applications_offer ON public.applications USING btree (offer_id)"),
                Map.entry("ix_applications_user_status_position",
                        "INDEX ix_applications_user_status_position ON public.applications USING btree (user_id, status, board_position)"),
                Map.entry("ix_status_history_application_changed",
                        "INDEX ix_status_history_application_changed ON public.application_status_history USING btree (application_id, changed_at)"),
                Map.entry("pk_job_search_preferences",
                        "UNIQUE INDEX pk_job_search_preferences ON public.job_search_preferences USING btree (user_id)"),
                Map.entry("ix_job_search_preferences_last_search",
                        "INDEX ix_job_search_preferences_last_search ON public.job_search_preferences USING btree (last_search_at NULLS FIRST) WHERE enabled"),
                Map.entry("uq_external_offers_source_external_id",
                        "UNIQUE INDEX uq_external_offers_source_external_id ON public.external_offers USING btree (source, external_id)"),
                Map.entry("uq_offer_suggestions_user_external_offer",
                        "UNIQUE INDEX uq_offer_suggestions_user_external_offer ON public.offer_suggestions USING btree (user_id, external_offer_id)"),
                Map.entry("ux_offer_suggestions_user_dedup_key",
                        "UNIQUE INDEX ux_offer_suggestions_user_dedup_key ON public.offer_suggestions USING btree (user_id, dedup_key) WHERE ((status)::text <> 'FILTRADA'::text)"),
                Map.entry("ix_offer_suggestions_user_status_match",
                        "INDEX ix_offer_suggestions_user_status_match ON public.offer_suggestions USING btree (user_id, status, match_count DESC)"),
                Map.entry("ix_offer_suggestions_external_offer",
                        "INDEX ix_offer_suggestions_external_offer ON public.offer_suggestions USING btree (external_offer_id)"),
                Map.entry("uq_offer_suggestions_job_offer",
                        "UNIQUE INDEX uq_offer_suggestions_job_offer ON public.offer_suggestions USING btree (job_offer_id)"),
                Map.entry("pk_job_source_daily_usage",
                        "UNIQUE INDEX pk_job_source_daily_usage ON public.job_source_daily_usage USING btree (source, usage_date)"));

        assertThat(indexes).containsKeys(expected.keySet().toArray(String[]::new));
        expected.forEach((name, definition) -> assertThat(indexes.get(name)).endsWith(definition));
    }

    /** JP-DB-02: actualizar una instalación del MVP con datos no toca ni el esquema ni las filas que ya tenía. */
    @Test
    void v4SeAplicaSobreUnaBdConDatosSinCambiarLasTablasExistentes() throws Exception {
        String url = EmptyDatabases.create(postgres, "upgrade_v4");
        DriverManagerDataSource dataSource =
                new DriverManagerDataSource(url, postgres.getUsername(), postgres.getPassword());
        JdbcTemplate upgraded = new JdbcTemplate(dataSource);
        migrate(dataSource, "3");
        new TestRows(upgraded).userWithAllMvpData();
        Map<String, List<String>> before = mvpSnapshot(upgraded);
        MVP_TABLES.forEach(table -> assertThat(before.get("filas de " + table)).as(table).hasSize(1));

        migrate(dataSource, "4");

        assertThat(mvpSnapshot(upgraded)).isEqualTo(before);
        JOB_SEARCH_TABLES.forEach(table -> assertThat(
                upgraded.queryForObject("SELECT count(*) FROM " + table, Integer.class)).as(table).isZero());
    }

    private static void migrate(DriverManagerDataSource dataSource, String target) {
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").target(target).load().migrate();
    }

    /** Columnas, restricciones, índices y filas de las 11 tablas del MVP. */
    private static Map<String, List<String>> mvpSnapshot(JdbcTemplate jdbc) {
        Map<String, List<String>> snapshot = new LinkedHashMap<>();
        for (String table : MVP_TABLES) {
            snapshot.put("columnas de " + table, jdbc.queryForList("""
                    SELECT concat_ws(' ', column_name, data_type, character_maximum_length, is_nullable, column_default)
                    FROM information_schema.columns WHERE table_schema = 'public' AND table_name = ?
                    ORDER BY ordinal_position""", String.class, table));
            snapshot.put("restricciones de " + table, jdbc.queryForList("""
                    SELECT conname || ' ' || pg_get_constraintdef(oid) FROM pg_constraint
                    WHERE conrelid = ?::regclass ORDER BY conname""", String.class, table));
            snapshot.put("índices de " + table, jdbc.queryForList(
                    "SELECT indexdef FROM pg_indexes WHERE schemaname = 'public' AND tablename = ? ORDER BY indexname",
                    String.class, table));
            snapshot.put("filas de " + table, jdbc.queryForList(
                    "SELECT to_jsonb(t)::text FROM " + table + " t ORDER BY t.id", String.class));
        }
        return snapshot;
    }

    @Test
    void lasClavesPrimariasSonUuid() {
        List<String> nonUuidIds = jdbc.queryForList("""
                SELECT table_name FROM information_schema.columns
                WHERE table_schema = 'public' AND column_name = 'id' AND data_type <> 'uuid'
                  AND table_name <> 'flyway_schema_history'""", String.class);
        assertThat(nonUuidIds).isEmpty();
    }
}

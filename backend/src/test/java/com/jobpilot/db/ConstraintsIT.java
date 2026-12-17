package com.jobpilot.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jobpilot.support.PostgresTestcontainer;
import com.jobpilot.support.TestRows;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * CA 3 y 4: las restricciones de la sección 3.2 rechazan los datos no válidos. Cada caso comprueba el nombre de la
 * restricción violada, para no dar por bueno un fallo por otro motivo. Cada test se revierte al terminar.
 */
@SpringBootTest
@Import(PostgresTestcontainer.class)
@Transactional
class ConstraintsIT {

    @Autowired
    private JdbcTemplate jdbc;

    private TestRows rows;

    @BeforeEach
    void setUp() {
        rows = new TestRows(jdbc);
    }

    private static void assertViolates(String constraint, ThrowingCallable insert) {
        assertThatThrownBy(insert)
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(constraint);
    }

    @Nested
    class Users {

        @Test
        void rechazaUnEmailConMayusculas() {
            assertViolates("ck_users_email_lowercase", () -> rows.user("Demo@JobPilot.dev"));
        }

        @Test
        void rechazaUnEmailDuplicado() {
            rows.user("ana@test.dev");
            assertViolates("uq_users_email", () -> rows.user("ana@test.dev"));
        }

        @Test
        void aceptaUnEmailEnMinusculas() {
            assertThatCode(() -> rows.user("ana@test.dev")).doesNotThrowAnyException();
        }
    }

    @Nested
    class Profiles {

        @Test
        void rechazaUnSegundoPerfilParaElMismoUsuario() {
            UUID user = rows.user();
            rows.profile(user);
            assertViolates("uq_profiles_user_id", () -> rows.profile(user));
        }

        @Test
        void rechazaAniosDeExperienciaFueraDeRango() {
            UUID user = rows.user();
            assertViolates("ck_profiles_years_experience", () -> jdbc.update(
                    "INSERT INTO profiles (id, user_id, years_experience) VALUES (?, ?, 61)", UUID.randomUUID(), user));
        }

        @Test
        void rechazaIdiomasQueNoSonUnArrayJson() {
            UUID user = rows.user();
            assertViolates("ck_profiles_languages_array", () -> jdbc.update(
                    "INSERT INTO profiles (id, user_id, languages) VALUES (?, ?, '{\"language\":\"Inglés\"}'::jsonb)",
                    UUID.randomUUID(), user));
        }

        @Test
        void rechazaHabilidadesRepetidasSinDistinguirMayusculas() {
            UUID profile = rows.profile(rows.user());
            rows.skill(profile, "Spring Boot");
            assertViolates("ux_profile_skills_profile_lower_name", () -> rows.skill(profile, "SPRING BOOT"));
        }

        @Test
        void rechazaUnNivelDeHabilidadNoValido() {
            UUID profile = rows.profile(rows.user());
            assertViolates("ck_profile_skills_level", () -> jdbc.update(
                    "INSERT INTO profile_skills (id, profile_id, name, level) VALUES (?, ?, 'Java', 'EXPERTO')",
                    UUID.randomUUID(), profile));
        }

        @Test
        void rechazaUnaExperienciaQueTerminaAntesDeEmpezar() {
            UUID profile = rows.profile(rows.user());
            assertViolates("ck_experiences_dates", () -> jdbc.update("""
                    INSERT INTO experiences (id, profile_id, company, role, start_date, end_date, sort_order)
                    VALUES (?, ?, 'Empresa', 'Dev', DATE '2024-06-01', DATE '2024-01-01', 0)""",
                    UUID.randomUUID(), profile));
        }
    }

    @Nested
    class JobOffers {

        private void insertOffer(String extraColumns, String extraValues) {
            jdbc.update("INSERT INTO job_offers (id, user_id, raw_text, extraction_status" + extraColumns
                            + ") VALUES (?, ?, ?, 'COMPLETADA'" + extraValues + ")",
                    UUID.randomUUID(), rows.user(), TestRows.VALID_RAW_TEXT);
        }

        @Test
        void rechazaUnSalarioSinMoneda() {
            assertViolates("ck_job_offers_currency_required", () -> insertOffer(", salary_min", ", 30000"));
        }

        @Test
        void aceptaUnSalarioConMoneda() {
            assertThatCode(() -> insertOffer(", salary_min, salary_max, currency", ", 30000, 36000, 'EUR'"))
                    .doesNotThrowAnyException();
        }

        @Test
        void rechazaUnaMonedaQueNoEsIso4217() {
            assertViolates("ck_job_offers_currency_format",
                    () -> insertOffer(", salary_min, currency", ", 30000, 'eur'"));
        }

        @Test
        void rechazaUnSalarioMaximoMenorQueElMinimo() {
            assertViolates("ck_job_offers_salary_range",
                    () -> insertOffer(", salary_min, salary_max, currency", ", 40000, 30000, 'EUR'"));
        }

        @Test
        void rechazaUnTextoDeOfertaDemasiadoCorto() {
            assertViolates("ck_job_offers_raw_text_length", () -> jdbc.update(
                    "INSERT INTO job_offers (id, user_id, raw_text, extraction_status) VALUES (?, ?, ?, 'PENDIENTE')",
                    UUID.randomUUID(), rows.user(), "x".repeat(199)));
        }

        @Test
        void rechazaUnEstadoDeExtraccionNoValido() {
            assertViolates("ck_job_offers_extraction_status", () -> jdbc.update(
                    "INSERT INTO job_offers (id, user_id, raw_text, extraction_status) VALUES (?, ?, ?, 'ERROR')",
                    UUID.randomUUID(), rows.user(), TestRows.VALID_RAW_TEXT));
        }

        @Test
        void laModalidadEsObligatoriaYPorDefectoEsDesconocido() {
            // V2 (JP-BE-05): la API siempre devuelve workMode.
            UUID id = UUID.randomUUID();
            jdbc.update("INSERT INTO job_offers (id, user_id, raw_text, extraction_status) VALUES (?, ?, ?, 'PENDIENTE')",
                    id, rows.user(), TestRows.VALID_RAW_TEXT);
            org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject(
                    "SELECT work_mode FROM job_offers WHERE id = ?", String.class, id)).isEqualTo("DESCONOCIDO");

            assertViolates("work_mode", () -> insertOffer(", work_mode", ", NULL"));
        }
    }

    @Nested
    class Analyses {

        @Test
        void rechazaUnaPuntuacionDe101() {
            UUID user = rows.user();
            UUID offer = rows.offer(user);
            UUID profile = rows.profile(user);
            assertViolates("ck_match_analyses_score", () -> rows.analysis(offer, profile, 101));
        }

        @Test
        void aceptaLasPuntuacionesFrontera0y100() {
            UUID user = rows.user();
            UUID offer = rows.offer(user);
            UUID profile = rows.profile(user);
            assertThatCode(() -> {
                rows.analysis(offer, profile, 0);
                rows.analysis(offer, profile, 100);
            }).doesNotThrowAnyException();
        }

        /** Inserta un análisis con el resumen y las sugerencias (JSON) dados; {@code null} = sin la columna. */
        private void insertAnalysis(String summary, String suggestionsJson) {
            UUID user = rows.user();
            UUID offer = rows.offer(user);
            UUID profile = rows.profile(user);
            String columns = suggestionsJson == null ? "" : ", suggestions";
            String values = suggestionsJson == null ? "" : ", ?::jsonb";
            Object[] args = suggestionsJson == null
                    ? new Object[] {UUID.randomUUID(), offer, profile, summary}
                    : new Object[] {UUID.randomUUID(), offer, profile, summary, suggestionsJson};
            jdbc.update("INSERT INTO match_analyses (id, offer_id, profile_id, score, has_blocking_gap, summary"
                    + columns + ", llm_model) VALUES (?, ?, ?, 85, false, ?" + values + ", 'fake')", args);
        }

        @Test
        void rechazaUnAnalisisSinResumen() {
            assertViolates("summary", () -> insertAnalysis(null, TestRows.VALID_SUGGESTIONS));
        }

        @Test
        void lasSugerenciasNoTienenValorPorDefecto() {
            assertViolates("suggestions", () -> insertAnalysis("Resumen", null));
        }

        /** Una violación por test: tras la primera, la transacción del test queda abortada. */
        @ParameterizedTest
        @ValueSource(strings = {"[]", "[\"1\", \"2\"]", "[\"1\", \"2\", \"3\", \"4\", \"5\", \"6\"]"})
        void rechazaMenosDeTresOMasDeCincoSugerencias(String suggestions) {
            assertViolates("ck_match_analyses_suggestions_count", () -> insertAnalysis("Resumen", suggestions));
        }

        @Test
        void aceptaTresYCincoSugerencias() {
            assertThatCode(() -> {
                insertAnalysis("Resumen", "[\"1\", \"2\", \"3\"]");
                insertAnalysis("Resumen", "[\"1\", \"2\", \"3\", \"4\", \"5\"]");
            }).doesNotThrowAnyException();
        }

        @Test
        void rechazaSugerenciasQueNoSonUnArray() {
            assertViolates("ck_match_analyses_suggestions", () -> insertAnalysis("Resumen", "{\"a\": 1}"));
        }

        @Test
        void rechazaUnResultadoDeRequisitoQueApuntaAUnRequisitoDeOtraOferta() {
            UUID user = rows.user();
            UUID profile = rows.profile(user);
            UUID offerA = rows.offer(user);
            UUID offerB = rows.offer(user);
            UUID analysisOfA = rows.analysis(offerA, profile);
            UUID requirementOfB = rows.requirement(offerB);

            assertViolates("fk_requirement_matches_requirement",
                    () -> rows.requirementMatch(analysisOfA, requirementOfB, offerA));
        }

        @Test
        void rechazaUnResultadoDeRequisitoQueApuntaAUnAnalisisDeOtraOferta() {
            UUID user = rows.user();
            UUID profile = rows.profile(user);
            UUID offerA = rows.offer(user);
            UUID offerB = rows.offer(user);
            UUID analysisOfA = rows.analysis(offerA, profile);
            UUID requirementOfB = rows.requirement(offerB);

            assertViolates("fk_requirement_matches_analysis",
                    () -> rows.requirementMatch(analysisOfA, requirementOfB, offerB));
        }

        @Test
        void rechazaUnDocumentoConVersionCero() {
            UUID offer = rows.offer(rows.user());
            assertViolates("ck_generated_documents_version", () -> jdbc.update("""
                    INSERT INTO generated_documents (id, offer_id, type, content_markdown, version)
                    VALUES (?, ?, 'CARTA', '# Carta', 0)""", UUID.randomUUID(), offer));
        }
    }

    @Nested
    class Applications {

        private void insertApplication(UUID user, UUID offer, String status, String appliedAt, int position) {
            jdbc.update("""
                    INSERT INTO applications (id, user_id, offer_id, status, applied_at, board_position)
                    VALUES (?, ?, ?, ?, ?::date, ?)""", UUID.randomUUID(), user, offer, status, appliedAt, position);
        }

        @Test
        void rechazaUnEstadoNoValido() {
            UUID user = rows.user();
            UUID offer = rows.offer(user);
            assertViolates("ck_applications_status", () -> insertApplication(user, offer, "PENDIENTE", null, 0));
        }

        @Test
        void rechazaUnaCandidaturaEnviadaSinFechaDeEnvio() {
            UUID user = rows.user();
            UUID offer = rows.offer(user);
            assertViolates("ck_applications_applied_at", () -> insertApplication(user, offer, "ENVIADA", null, 0));
        }

        @Test
        void aceptaUnaCandidaturaGuardadaSinFechaDeEnvio() {
            UUID user = rows.user();
            UUID offer = rows.offer(user);
            assertThatCode(() -> insertApplication(user, offer, "GUARDADA", null, 0)).doesNotThrowAnyException();
        }

        @Test
        void rechazaUnaPosicionNegativa() {
            UUID user = rows.user();
            UUID offer = rows.offer(user);
            assertViolates("ck_applications_board_position", () -> insertApplication(user, offer, "GUARDADA", null, -1));
        }

        @Test
        void rechazaUnaSegundaCandidaturaParaLaMismaOferta() {
            UUID user = rows.user();
            UUID offer = rows.offer(user);
            rows.application(user, offer);
            assertViolates("uq_applications_offer", () -> rows.application(user, offer));
        }

        @Test
        void rechazaUnaCandidaturaDeUnUsuarioQueNoEsElPropietarioDeLaOferta() {
            UUID owner = rows.user();
            UUID other = rows.user();
            UUID offerOfOwner = rows.offer(owner);
            assertViolates("fk_applications_offer_owner", () -> rows.application(other, offerOfOwner));
        }

        @Test
        void rechazaUnHistorialConElMismoEstadoDeOrigenYDestino() {
            UUID user = rows.user();
            UUID application = rows.application(user, rows.offer(user));
            assertViolates("ck_status_history_distinct", () -> rows.history(application, "ENVIADA", "ENVIADA"));
        }

        @Test
        void aceptaElHistorialDeCreacionSinEstadoDeOrigen() {
            UUID user = rows.user();
            UUID application = rows.application(user, rows.offer(user));
            assertThatCode(() -> rows.history(application, null, "GUARDADA")).doesNotThrowAnyException();
        }

        @Test
        void rechazaUnEstadoDeDestinoNoValidoEnElHistorial() {
            UUID user = rows.user();
            UUID application = rows.application(user, rows.offer(user));
            assertViolates("ck_status_history_to_status", () -> rows.history(application, "GUARDADA", "ARCHIVADA"));
        }
    }

    /** JP-DB-02: preferencias de la búsqueda automática. */
    @Nested
    class JobSearchPreferences {

        private void insertPreferences(boolean enabled, String keywordsJson, String city, int radiusKm) {
            jdbc.update("""
                    INSERT INTO job_search_preferences (user_id, enabled, keywords, city, radius_km)
                    VALUES (?, ?, ?::jsonb, ?, ?)""", rows.user(), enabled, keywordsJson, city, radiusKm);
        }

        @Test
        void porDefectoEstaDesactivadaSinPuestosYCon26Km() {
            UUID user = rows.user();
            jdbc.update("INSERT INTO job_search_preferences (user_id) VALUES (?)", user);

            assertThat(jdbc.queryForMap("""
                    SELECT enabled, keywords::text AS keywords, radius_km, accepts_remote
                    FROM job_search_preferences WHERE user_id = ?""", user))
                    .containsEntry("enabled", false)
                    .containsEntry("keywords", "[]")
                    .containsEntry("radius_km", 26)
                    .containsEntry("accepts_remote", false);
        }

        @Test
        void rechazaActivarSinPuestos() {
            assertViolates("ck_job_search_preferences_enabled_keywords",
                    () -> insertPreferences(true, "[]", "Sevilla", 26));
        }

        @Test
        void rechazaActivarSinCiudad() {
            assertViolates("ck_job_search_preferences_enabled_city",
                    () -> insertPreferences(true, "[\"Java\"]", null, 26));
        }

        @Test
        void aceptaActivarConTresPuestosYCiudad() {
            assertThatCode(() -> insertPreferences(true, "[\"Java\", \"Full Stack\", \"Backend\"]", "Sevilla", 26))
                    .doesNotThrowAnyException();
        }

        @Test
        void rechazaCuatroPuestos() {
            assertViolates("ck_job_search_preferences_keywords",
                    () -> insertPreferences(false, "[\"a1\", \"b2\", \"c3\", \"d4\"]", null, 26));
        }

        /** Sin el CASE de la migración, jsonb_array_length fallaría con un error que no es de restricción. */
        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        void rechazaPuestosQueNoSonUnArray(boolean enabled) {
            assertViolates("ck_job_search_preferences_",
                    () -> insertPreferences(enabled, "{\"puesto\": \"Java\"}", "Sevilla", 26));
        }

        @Test
        void rechazaUnRadioDe10Km() {
            assertViolates("ck_job_search_preferences_radius_km", () -> insertPreferences(false, "[]", null, 10));
        }

        @ParameterizedTest
        @ValueSource(ints = {0, 4, 8, 16, 26, 40, 80})
        void aceptaLosRadiosDeLaFuente(int radiusKm) {
            assertThatCode(() -> insertPreferences(false, "[]", null, radiusKm)).doesNotThrowAnyException();
        }
    }

    /** JP-DB-02: catálogo de ofertas externas y cupo diario. */
    @Nested
    class ExternalOffers {

        @Test
        void rechazaLaMismaOfertaDeLaFuenteDosVeces() {
            rows.externalOffer("-123");
            assertViolates("uq_external_offers_source_external_id", () -> rows.externalOffer("-123"));
        }

        @Test
        void rechazaUnaFuenteNoValida() {
            UUID offer = rows.externalOffer();
            assertViolates("ck_external_offers_source",
                    () -> jdbc.update("UPDATE external_offers SET source = 'ADZUNA' WHERE id = ?", offer));
        }

        @Test
        void rechazaUnExtractoDeMasDe1000Caracteres() {
            UUID offer = rows.externalOffer();
            assertThatCode(() -> jdbc.update("UPDATE external_offers SET snippet = ? WHERE id = ?",
                    "x".repeat(1000), offer)).doesNotThrowAnyException();
            assertViolates("ck_external_offers_snippet_length", () -> jdbc.update(
                    "UPDATE external_offers SET snippet = ? WHERE id = ?", "x".repeat(1001), offer));
        }

        @Test
        void rechazaUnContadorDeCupoNegativo() {
            assertViolates("ck_job_source_daily_usage_requests_count", () -> jdbc.update("""
                    INSERT INTO job_source_daily_usage (source, usage_date, requests_count)
                    VALUES ('FAKE', DATE '2026-12-17', -1)"""));
        }

        @Test
        void rechazaUnaFuenteNoValidaEnElCupo() {
            assertViolates("ck_job_source_daily_usage_source", () -> jdbc.update(
                    "INSERT INTO job_source_daily_usage (source, usage_date) VALUES ('ADZUNA', DATE '2026-12-17')"));
        }

        @Test
        void rechazaDosContadoresDeLaMismaFuenteYDia() {
            String sql = "INSERT INTO job_source_daily_usage (source, usage_date) VALUES ('FAKE', DATE '2026-12-17')";
            jdbc.update(sql);
            assertViolates("pk_job_source_daily_usage", () -> jdbc.update(sql));
        }
    }

    /** JP-DB-02: sugerencias de cada usuario. */
    @Nested
    class OfferSuggestions {

        private static final String KEY = TestRows.DEDUP_KEY;

        @Test
        void rechazaUnaFiltradaSinMotivo() {
            assertViolates("ck_offer_suggestions_reason_only_if_filtered",
                    () -> rows.suggestion(rows.user(), "FILTRADA", null, KEY, null));
        }

        @Test
        void rechazaUnMotivoEnUnaNueva() {
            assertViolates("ck_offer_suggestions_reason_only_if_filtered",
                    () -> rows.suggestion(rows.user(), "NUEVA", "REMOTA", KEY, null));
        }

        @ParameterizedTest
        @ValueSource(strings = {"ANTIGUA", "REMOTA", "OTRA_UBICACION", "NIVEL_SENIOR", "SIN_COINCIDENCIAS",
                "DUPLICADA"})
        void aceptaLosSeisMotivosDeFiltrado(String reason) {
            assertThatCode(() -> rows.suggestion(rows.user(), "FILTRADA", reason, KEY, null))
                    .doesNotThrowAnyException();
        }

        @Test
        void rechazaUnMotivoNoValido() {
            assertViolates("ck_offer_suggestions_filter_reason",
                    () -> rows.suggestion(rows.user(), "FILTRADA", "OTRO", KEY, null));
        }

        @Test
        void rechazaUnEstadoNoValido() {
            assertViolates("ck_offer_suggestions_status",
                    () -> rows.suggestion(rows.user(), "VISTA", null, KEY, null));
        }

        @Test
        void rechazaUnaOfertaImportadaDeOtroUsuario() {
            UUID foreignOffer = rows.offer(rows.user());
            assertViolates("fk_offer_suggestions_job_offer_owner",
                    () -> rows.suggestion(rows.user(), "INTERESA", null, KEY, foreignOffer));
        }

        @ParameterizedTest
        @ValueSource(strings = {"INTERESA", "DESCARTADA"})
        void aceptaUnaOfertaImportadaPropia(String status) {
            UUID user = rows.user();
            UUID offer = rows.offer(user);
            assertThatCode(() -> rows.suggestion(user, status, null, KEY, offer)).doesNotThrowAnyException();
        }

        @Test
        void rechazaUnaOfertaImportadaEnUnaNueva() {
            UUID user = rows.user();
            UUID offer = rows.offer(user);
            assertViolates("ck_offer_suggestions_job_offer_status",
                    () -> rows.suggestion(user, "NUEVA", null, KEY, offer));
        }

        @Test
        void rechazaDosSugerenciasConLaMismaOfertaImportada() {
            UUID user = rows.user();
            UUID offer = rows.offer(user);
            rows.suggestion(user, "INTERESA", null, KEY, offer);
            assertViolates("uq_offer_suggestions_job_offer",
                    () -> rows.suggestion(user, "INTERESA", null, "b".repeat(64), offer));
        }

        @Test
        void borrarLaOfertaImportadaDejaLaSugerenciaEnInteresaSinOferta() {
            UUID user = rows.user();
            UUID offer = rows.offer(user);
            UUID suggestion = rows.suggestion(user, "INTERESA", null, KEY, offer);

            jdbc.update("DELETE FROM job_offers WHERE id = ?", offer);

            assertThat(jdbc.queryForMap("SELECT status, user_id, job_offer_id FROM offer_suggestions WHERE id = ?",
                    suggestion))
                    .containsEntry("status", "INTERESA")
                    .containsEntry("user_id", user)
                    .containsEntry("job_offer_id", null);
        }

        @Test
        void rechazaProcesarDosVecesLaMismaOfertaExternaParaUnUsuario() {
            UUID user = rows.user();
            UUID suggestion = rows.suggestion(user, "FILTRADA", "REMOTA", KEY, null);
            assertViolates("uq_offer_suggestions_user_external_offer", () -> jdbc.update("""
                    INSERT INTO offer_suggestions (id, user_id, external_offer_id, status, filter_reason, dedup_key,
                                                   match_count, search_location, search_radius_km)
                    SELECT ?, user_id, external_offer_id, status, filter_reason, dedup_key, match_count,
                           search_location, search_radius_km
                    FROM offer_suggestions WHERE id = ?""", UUID.randomUUID(), suggestion));
        }

        @ParameterizedTest
        @ValueSource(strings = {"NUEVA", "INTERESA", "DESCARTADA"})
        void rechazaUnaSegundaSugerenciaVisibleConLaMismaClave(String firstStatus) {
            UUID user = rows.user();
            rows.suggestion(user, firstStatus, null, KEY, null);
            assertViolates("ux_offer_suggestions_user_dedup_key",
                    () -> rows.suggestion(user, "NUEVA", null, KEY, null));
        }

        @Test
        void aceptaVariasFiltradasConLaMismaClaveYLaMismaClaveEnOtroUsuario() {
            UUID user = rows.user();
            rows.suggestion(user, "NUEVA", null, KEY, null);
            assertThatCode(() -> {
                rows.suggestion(user, "FILTRADA", "DUPLICADA", KEY, null);
                rows.suggestion(user, "FILTRADA", "DUPLICADA", KEY, null);
                rows.suggestion(rows.user(), "NUEVA", null, KEY, null);
            }).doesNotThrowAnyException();
        }

        /** CHAR(64) rellena con espacios una clave corta: sin el CHECK, se guardaría sin avisar. */
        @Test
        void rechazaUnaClaveQueNoEsUnSha256EnHexadecimal() {
            assertViolates("ck_offer_suggestions_dedup_key_format",
                    () -> rows.suggestion(rows.user(), "NUEVA", null, "abc", null));
        }

        @Test
        void rechazaUnNumeroDeCoincidenciasNegativo() {
            UUID suggestion = rows.suggestion(rows.user(), "NUEVA", null, KEY, null);
            assertViolates("ck_offer_suggestions_match_count", () -> jdbc.update(
                    "UPDATE offer_suggestions SET match_count = -1 WHERE id = ?", suggestion));
        }

        @Test
        void rechazaHabilidadesQueNoSonUnArray() {
            UUID suggestion = rows.suggestion(rows.user(), "NUEVA", null, KEY, null);
            assertViolates("ck_offer_suggestions_matched_skills_array", () -> jdbc.update(
                    "UPDATE offer_suggestions SET matched_skills = '{}'::jsonb WHERE id = ?", suggestion));
        }

        @Test
        void rechazaUnRadioDeBusquedaDe10Km() {
            UUID suggestion = rows.suggestion(rows.user(), "NUEVA", null, KEY, null);
            assertViolates("ck_offer_suggestions_search_radius_km", () -> jdbc.update(
                    "UPDATE offer_suggestions SET search_radius_km = 10 WHERE id = ?", suggestion));
        }

        @ParameterizedTest
        @ValueSource(ints = {0, 4, 8, 16, 26, 40, 80})
        void aceptaLosRadiosDeLaFuente(int radiusKm) {
            UUID suggestion = rows.suggestion(rows.user(), "NUEVA", null, KEY, null);
            assertThatCode(() -> jdbc.update("UPDATE offer_suggestions SET search_radius_km = ? WHERE id = ?",
                    radiusKm, suggestion)).doesNotThrowAnyException();
        }

        @ParameterizedTest
        @ValueSource(strings = {"search_location", "search_radius_km"})
        void laCiudadYElRadioDeLaBusquedaSonObligatorios(String column) {
            UUID suggestion = rows.suggestion(rows.user(), "NUEVA", null, KEY, null);
            assertViolates("null value in column \"" + column + "\"", () -> jdbc.update(
                    "UPDATE offer_suggestions SET " + column + " = NULL WHERE id = ?", suggestion));
        }
    }
}

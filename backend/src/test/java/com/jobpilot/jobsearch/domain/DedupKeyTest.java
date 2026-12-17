package com.jobpilot.jobsearch.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** JP-DB-02: clave de la segunda deduplicación, con la normalización de la sección 3.2. */
class DedupKeyTest {

    private static final String KEY = DedupKey.of("Técnico Informático Java", "Compañía Ágil", "Sevilla");

    /** SHA-256 de "tecnico informatico java|compania agil|sevilla", calculado fuera de Java con hashlib de Python. */
    @Test
    void esElSha256EnHexadecimalDelTextoNormalizado() {
        assertThat(KEY).isEqualTo("01594ac189ea2b296dfdd23da312f4cdbd4a938a458bd214d366cacc9510ab35");
    }

    @ParameterizedTest
    @CsvSource(ignoreLeadingAndTrailingWhitespace = false, value = {
            "TÉCNICO INFORMÁTICO JAVA,COMPAÑÍA ÁGIL,SEVILLA",
            "Tecnico Informatico Java,Compania Agil,Sevilla",
            "  Técnico   Informático\tJava ,Compañía  Ágil, Sevilla ",
            "Técnico\u00A0Informático Java,Compañía\u00A0Ágil,Sevilla",
            "Te\u0301cnico Informa\u0301tico Java,Compan\u0303i\u0301a A\u0301gil,Sevilla"
    })
    void noDistingueMayusculasTildesNiEspacios(String title, String company, String location) {
        assertThat(DedupKey.of(title, company, location)).isEqualTo(KEY);
    }

    @ParameterizedTest
    @CsvSource({
            "Técnico Informático PHP,Compañía Ágil,Sevilla",
            "Técnico Informático Java,Otra Empresa,Sevilla",
            "Técnico Informático Java,Compañía Ágil,Madrid"
    })
    void distingueElTituloLaEmpresaYLaUbicacion(String title, String company, String location) {
        assertThat(DedupKey.of(title, company, location)).isNotEqualTo(KEY);
    }

    /** Los signos se conservan: en un título distinguen tecnologías. */
    @Test
    void distingueLosSignos() {
        assertThat(DedupKey.of("Desarrollador C#", null, null))
                .isNotEqualTo(DedupKey.of("Desarrollador C++", null, null));
    }

    @Test
    void unaEmpresaOUbicacionNulaEquivaleAVacia() {
        assertThat(DedupKey.of("Java", null, null)).isEqualTo(DedupKey.of("Java", "", "  "));
        assertThat(DedupKey.of("Java", "Sevilla", null)).isNotEqualTo(DedupKey.of("Java", null, "Sevilla"));
    }

    @Test
    void conLosTextosMasLargosSigueMidiendo64Caracteres() {
        assertThat(DedupKey.of("á".repeat(300), "b".repeat(200), "c".repeat(200))).matches("[0-9a-f]{64}");
    }

    @Test
    void elTituloEsObligatorio() {
        assertThatThrownBy(() -> DedupKey.of(null, "Empresa", "Sevilla")).isInstanceOf(NullPointerException.class);
    }
}

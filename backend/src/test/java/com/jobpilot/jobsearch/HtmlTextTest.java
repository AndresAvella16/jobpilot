package com.jobpilot.jobsearch;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** JP-BE-09: los textos de la fuente llegan con HTML y se guardan como texto plano, recortados a su longitud. */
class HtmlTextTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "&nbsp;...equipo <b>Java</b> y <b>Spring</b>...&nbsp; | ...equipo Java y Spring...",
            "<b>Java</b>Script                                    | JavaScript",
            "Requisitos:<br>Java<br/>SQL                          | Requisitos: Java SQL",
            "<p>Uno</p><p>Dos</p>                                 | Uno Dos",
            "I&#43;D &amp; formaci&oacute;n                       | I+D & formación",
            "Menos de &lt; 3 años                                 | Menos de < 3 años",
            "Sueldo < 30000 y > 20000                             | Sueldo < 30000 y > 20000",
            "C# / C++ / .NET                                      | C# / C++ / .NET"
    })
    void quitaElHtmlDecodificaLasEntidadesYColapsaLosEspacios(String html, String expected) {
        assertThat(HtmlText.toPlainText(html, 1000)).isEqualTo(expected);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "&nbsp;", "<b></b>"})
    void unTextoVacioEsNull(String html) {
        assertThat(HtmlText.toPlainText(html, 1000)).isNull();
    }

    /** PostgreSQL rechaza el carácter nulo en una columna de texto. */
    @Test
    void quitaLosCaracteresDeControl() {
        assertThat(HtmlText.toPlainText("Java\u0000\u0007 SQL&#0;", 1000)).isEqualTo("Java SQL");
    }

    @Test
    void recortaDespuesDeLimpiarElHtml() {
        assertThat(HtmlText.toPlainText("<b>" + "x".repeat(300) + "</b>", 300)).hasSize(300);
        assertThat(HtmlText.toPlainText("x".repeat(301), 300)).hasSize(300);
    }

    @Test
    void noParteUnCaracterDeDosUnidades() {
        assertThat(HtmlText.toPlainText("ab\uD83D\uDE80", 3)).isEqualTo("ab");
    }
}

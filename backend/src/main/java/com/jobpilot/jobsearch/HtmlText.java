package com.jobpilot.jobsearch;

import java.util.regex.Pattern;
import org.springframework.web.util.HtmlUtils;

/** Convierte a texto plano los textos con HTML de una fuente de ofertas. */
final class HtmlText {

    /** Etiquetas que separan textos: se cambian por un espacio. Las demás ({@code <b>}) se quitan sin más. */
    private static final Pattern BLOCK_TAG =
            Pattern.compile("</?(?:br|p|div|li|ul|ol|h[1-6]|tr|td)\\b[^>]*>", Pattern.CASE_INSENSITIVE);

    /** Exige una letra tras el signo: "{@code < 30000}" no es una etiqueta. */
    private static final Pattern TAG = Pattern.compile("</?[a-zA-Z][^>]*>");

    private static final Pattern SPACES =
            Pattern.compile("[\\s\\p{Cntrl}]+", Pattern.UNICODE_CHARACTER_CLASS);

    private HtmlText() {
    }

    /**
     * Quita las etiquetas, decodifica las entidades y deja espacios simples, sin caracteres de control (PostgreSQL
     * rechaza el nulo). Después recorta a {@code maxLength}. Un texto que se queda vacío es null.
     */
    static String toPlainText(String html, int maxLength) {
        if (html == null) {
            return null;
        }
        String withoutTags = TAG.matcher(BLOCK_TAG.matcher(html).replaceAll(" ")).replaceAll("");
        String text = SPACES.matcher(HtmlUtils.htmlUnescape(withoutTags)).replaceAll(" ").strip();
        return text.isEmpty() ? null : truncate(text, maxLength);
    }

    /** No parte un carácter de dos unidades UTF-16 (p. ej. un emoji). */
    private static String truncate(String text, int maxLength) {
        if (text.length() <= maxLength) {
            return text;
        }
        int end = Character.isHighSurrogate(text.charAt(maxLength - 1)) ? maxLength - 1 : maxLength;
        return text.substring(0, end).strip();
    }
}

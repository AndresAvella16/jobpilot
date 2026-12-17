package com.jobpilot.jobsearch.domain;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Normalización de textos para compararlos sin distinguir mayúsculas, tildes ni espacios (sección 3.2). */
final class TextNormalizer {

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");

    /** Con UNICODE_CHARACTER_CLASS incluye el espacio de no separación (nbsp) del HTML de la fuente. */
    private static final Pattern SPACES = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);

    private TextNormalizer() {
    }

    /** Minúsculas, sin tildes ni otros diacríticos y con espacios simples. Los signos se conservan (C#, C++). */
    static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String withoutDiacritics = DIACRITICS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("");
        return SPACES.matcher(withoutDiacritics).replaceAll(" ").strip().toLowerCase(Locale.ROOT);
    }
}

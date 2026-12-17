package com.jobpilot.jobsearch.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** JP-BE-09: detección de remoto en el título, la ubicación o el extracto (regla REMOTA de la HU-06). */
class RemoteDetectorTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "Desarrollador Java (remoto)", "Programadora Java REMOTA", "Puestos remotos", "Posiciones remotas",
            "Java con teletrabajo", "Java Developer - Remote", "Java (Hybrid/Remote)", "Java en remóto", "100% remoto."})
    void detectaRemotoComoPalabraCompletaSinDistinguirMayusculasNiTildes(String text) {
        assertThat(RemoteDetector.isRemote(text, null, null)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Desarrollador Java híbrido", "Java Hybrid", "Presencial en Sevilla", "Control remotamente asistido",
            "Teletrabajadores", "Remoter"})
    void noDetectaRemotoEnOtrasPalabras(String text) {
        assertThat(RemoteDetector.isRemote(text, null, null)).isFalse();
    }

    @Test
    void miraEnLosTresCampos() {
        assertThat(RemoteDetector.isRemote("Java (remoto)", "Sevilla", "Texto")).isTrue();
        assertThat(RemoteDetector.isRemote("Java", "Remoto, España", "Texto")).isTrue();
        assertThat(RemoteDetector.isRemote("Java", "Sevilla", "Ofrecemos teletrabajo")).isTrue();
        assertThat(RemoteDetector.isRemote("Java", "Sevilla", "Texto")).isFalse();
        assertThat(RemoteDetector.isRemote("Java", null, null)).isFalse();
    }
}

package com.sodepa.erp.discussions.application;

import com.sodepa.erp.discussions.application.Retranscription.Intervention;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RetranscriptionTest {

    @Test
    @DisplayName("les phrases enchaînées sont réunies ; après un silence, un nouveau paragraphe donne son heure")
    void regrouper() {
        List<Intervention> paragraphes = Retranscription.enParagraphes(List.of(
                new Intervention(0, 3_000, "Anne", "Bonjour à tous."),
                new Intervention(5_000, 8_000, "Anne", "Nous commençons."),
                new Intervention(20_000, 22_000, "Anne", "Le budget, maintenant.")));

        assertEquals(List.of(
                new Intervention(0, 8_000, "Anne", "Bonjour à tous. Nous commençons."),
                new Intervention(20_000, 22_000, "Anne", "Le budget, maintenant.")), paragraphes);
    }

    @Test
    @DisplayName("les voix se suivent dans l'ordre où elles ont parlé, même avant le début de la vidéo")
    void ordonner() {
        List<Intervention> paragraphes = Retranscription.enParagraphes(List.of(
                new Intervention(-2_000, 500, "Bruno", "Bonjour."),
                new Intervention(1_000, 2_000, "Bruno", "Oui."),
                new Intervention(-4_000, -3_000, "Anne", "Vous m'entendez ?"),
                new Intervention(600, 900, "Anne", "Très bien.")));

        assertEquals(List.of("Vous m'entendez ?", "Bonjour.", "Très bien.", "Oui."),
                paragraphes.stream().map(Intervention::texte).toList());
    }
}

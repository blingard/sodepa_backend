package com.sodepa.erp.share.password;

import jakarta.validation.ConstraintValidatorContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;

/**
 * #219 : chaque compte reçoit un mot de passe provisoire propre, conforme à
 * la politique {@code @StrongPassword}.
 */
class GenerateurMotDePasseTest {

    private static final int TIRAGES = 2_000;

    private final GenerateurMotDePasse generateur = new GenerateurMotDePasse();

    @Test
    @DisplayName("tout mot de passe tiré passe la politique de mot de passe fort")
    void conformeALaPolitique() {
        StrongPasswordValidator politique = new StrongPasswordValidator();
        ConstraintValidatorContext contexte = mock(ConstraintValidatorContext.class, RETURNS_DEEP_STUBS);
        for (int i = 0; i < TIRAGES; i++) {
            String motDePasse = generateur.generer();
            assertEquals(GenerateurMotDePasse.LONGUEUR, motDePasse.length());
            StrongPasswordSubject sujet = () -> motDePasse;
            assertTrue(politique.isValid(sujet, contexte), "refusé par la politique : " + motDePasse);
        }
    }

    @Test
    @DisplayName("deux comptes ne reçoivent pas le même mot de passe")
    void propreAChaqueCompte() {
        Set<String> tires = new HashSet<>();
        for (int i = 0; i < TIRAGES; i++) {
            assertTrue(tires.add(generateur.generer()), "mot de passe tiré deux fois");
        }
    }

    @Test
    @DisplayName("ni caractère ambigu à la lecture, ni guillemet, ni barre oblique inverse")
    void lisibleEtTranscriptible() {
        for (int i = 0; i < TIRAGES; i++) {
            String motDePasse = generateur.generer();
            assertFalse(motDePasse.matches(".*[Il1O0\"'\\\\ ].*"), motDePasse);
        }
    }
}

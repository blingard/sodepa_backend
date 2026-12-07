package com.sodepa.erp.authentication;

import com.sodepa.erp.authentication.presentation.requests.PremierMotDePasseRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * #219 : la politique de mot de passe fort porte sur le nouveau mot de passe,
 * et sa violation se rattache au champ {@code password} (400 champ par champ,
 * pas 500).
 */
class PremierMotDePasseRequestTest {

    private static ValidatorFactory fabrique;
    private static Validator validateur;

    @BeforeAll
    static void preparer() {
        fabrique = Validation.buildDefaultValidatorFactory();
        validateur = fabrique.getValidator();
    }

    @AfterAll
    static void fermer() {
        fabrique.close();
    }

    @Test
    @DisplayName("nouveau mot de passe faible : violation sur le champ password")
    void nouveauFaible() {
        Set<ConstraintViolation<PremierMotDePasseRequest>> violations = validateur.validate(
                new PremierMotDePasseRequest("j.dupont", "Provisoire#2026x", "faible"));
        assertEquals(1, violations.size());
        ConstraintViolation<PremierMotDePasseRequest> violation = violations.iterator().next();
        assertEquals("password", violation.getPropertyPath().toString());
        assertEquals("PASSWORD_TOO_SHORT", violation.getMessage());
    }

    @Test
    @DisplayName("seul le nouveau est soumis à la politique, pas le provisoire")
    void provisoireLibre() {
        assertTrue(validateur.validate(
                new PremierMotDePasseRequest("j.dupont", "ancien", "MonChoix#2027y")).isEmpty());
    }

    @Test
    @DisplayName("le toString ne livre aucun mot de passe")
    void journal() {
        String texte = new PremierMotDePasseRequest("j.dupont", "Provisoire#2026x", "MonChoix#2027y").toString();
        assertFalse(texte.contains("Provisoire#2026x") || texte.contains("MonChoix#2027y"), texte);
    }
}

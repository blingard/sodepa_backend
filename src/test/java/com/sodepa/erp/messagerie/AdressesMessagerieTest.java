package com.sodepa.erp.messagerie;

import com.sodepa.erp.messagerie.application.AdressesMessagerie;
import com.sodepa.erp.messagerie.config.MessagerieProperties;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieRepository;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Adresses professionnelles : forme, homonymes, adresse corrigée par l'administrateur. */
class AdressesMessagerieTest {

    private final Set<String> prises = new HashSet<>();
    private AdressesMessagerie adresses;

    @BeforeEach
    void preparer() {
        UserRepository utilisateurs = mock(UserRepository.class);
        BoiteMessagerieRepository boites = mock(BoiteMessagerieRepository.class);
        when(utilisateurs.findByEmail(anyString())).thenAnswer(i -> prises.contains(i.<String>getArgument(0))
                ? Optional.of(new UtilisateurEntity()) : Optional.empty());
        when(boites.existsByAdresse(anyString())).thenReturn(false);
        adresses = new AdressesMessagerie(new MessagerieProperties(), utilisateurs, boites);
    }

    @Test
    @DisplayName("prénom.nom sans accents, espaces ni apostrophes")
    void forme() {
        assertEquals("jean-paul.ella@sodepa.cm", adresses.proposer("Jean-Paul", "Élla"));
        assertEquals("marie-claire.ndongo@sodepa.cm", adresses.proposer(" Marie  Claire ", "N'Dongo"));
        assertEquals("francois.mbarga-ateba@sodepa.cm", adresses.proposer("François", "Mbarga Ateba"));
        assertEquals("oeuvre.lae@sodepa.cm", adresses.proposer("Œuvre", "Læ"));
        assertEquals("mbarga@sodepa.cm", adresses.proposer(null, "Mbarga"));
        assertThrows(ConflitMetierException.class, () -> adresses.proposer(" ", "  "));
    }

    @Test
    @DisplayName("un homonyme reçoit un numéro")
    void homonymes() {
        prises.add("paul.mbarga@sodepa.cm");
        assertEquals("paul.mbarga2@sodepa.cm", adresses.proposer("Paul", "Mbarga"));
        prises.add("paul.mbarga2@sodepa.cm");
        assertEquals("paul.mbarga3@sodepa.cm", adresses.proposer("Paul", "Mbarga"));
    }

    @Test
    @DisplayName("l'adresse corrigée doit être sous le domaine, bien formée et libre")
    void adresseCorrigee() {
        assertEquals("j.ella@sodepa.cm", adresses.exigerAdresseValable(" J.Ella@SODEPA.cm "));
        assertEquals("ADRESSE_HORS_DOMAINE", code(() -> adresses.exigerAdresseValable("jean@gmail.com")));
        assertEquals("ADRESSE_INVALIDE", code(() -> adresses.exigerAdresseValable("jean ella@sodepa.cm")));
        assertEquals("ADRESSE_INVALIDE", code(() -> adresses.exigerAdresseValable("élla@sodepa.cm")));
        prises.add("pris@sodepa.cm");
        assertEquals("ADRESSE_DEJA_UTILISEE", code(() -> adresses.exigerAdresseValable("pris@sodepa.cm")));
        assertTrue(adresses.professionnelle("X@Sodepa.cm"));
        assertFalse(adresses.professionnelle("x@sodepa.cm.example"));
    }

    private static String code(Runnable action) {
        return assertThrows(ConflitMetierException.class, action::run).getCode();
    }
}

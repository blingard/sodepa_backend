package com.sodepa.erp.messagerie;

import com.sodepa.erp.authentication.application.ports.KeycloakProvisioningPort;
import com.sodepa.erp.messagerie.application.AdressesMessagerie;
import com.sodepa.erp.messagerie.application.BoitesMessagerie;
import com.sodepa.erp.messagerie.application.ChiffrementSecrets;
import com.sodepa.erp.messagerie.config.MessagerieProperties;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieEntity;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieEntity.Statut;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieRepository;
import com.sodepa.erp.messagerie.spi.ServeurMessageriePort;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.util.List;

import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Création des boîtes sur le serveur de mail, hors de la transaction du recrutement. */
class BoitesMessagerieTest {

    private final Map<UUID, BoiteMessagerieEntity> enBase = new HashMap<>();
    private final ServeurMessageriePort serveur = mock(ServeurMessageriePort.class);
    private final UtilsService utilsService = mock(UtilsService.class);
    private MessagerieProperties proprietes;
    private ChiffrementSecrets chiffrement;
    private BoitesMessagerie service;
    private ServeurMessageriePort serveurDisponible;
    private UserRepository utilisateurs;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void preparer() {
        proprietes = new MessagerieProperties();
        proprietes.setCle(Base64.getEncoder().encodeToString(new byte[32]));
        chiffrement = new ChiffrementSecrets(proprietes);
        serveurDisponible = serveur;
        BoiteMessagerieRepository boites = mock(BoiteMessagerieRepository.class);
        when(boites.save(any())).thenAnswer(i -> {
            BoiteMessagerieEntity b = i.getArgument(0);
            enBase.put(b.getId(), b);
            return b;
        });
        when(boites.findById(any())).thenAnswer(i -> Optional.ofNullable(enBase.get(i.<UUID>getArgument(0))));
        when(boites.findByUtilisateurId(any())).thenAnswer(i -> enBase.values().stream()
                .filter(b -> i.getArgument(0).equals(b.getUtilisateurId())).findFirst());
        utilisateurs = mock(UserRepository.class);
        when(utilisateurs.findByEmail(anyString())).thenReturn(Optional.empty());
        AdressesMessagerie adresses = new AdressesMessagerie(proprietes, utilisateurs, boites);
        ObjectProvider<ServeurMessageriePort> fournisseurServeur = mock(ObjectProvider.class);
        when(fournisseurServeur.getIfAvailable()).thenAnswer(i -> serveurDisponible);
        ObjectProvider<KeycloakProvisioningPort> fournisseurKeycloak = mock(ObjectProvider.class);
        when(serveur.nom()).thenReturn("essai");
        service = new BoitesMessagerie(boites, utilisateurs, adresses, chiffrement, proprietes, fournisseurServeur,
                fournisseurKeycloak, utilsService, mock(PlatformTransactionManager.class));
    }

    private static UtilisateurEntity compte(String email) {
        UtilisateurEntity u = new UtilisateurEntity();
        u.setId(UUID.randomUUID());
        u.setUsername(email.split("@")[0]);
        u.setPrenom("Paul");
        u.setNom("Mbarga");
        u.setEmail(email);
        return u;
    }

    @Test
    @DisplayName("la boîte créée garde un mot de passe propre, chiffré, connu du serveur sous la même valeur")
    void creationReussie() {
        BoiteMessagerieEntity b = service.preparerBoitePersonnelle(compte("paul.mbarga@sodepa.cm"));
        assertEquals(Statut.A_CREER, b.getStatut());
        service.provisionnerLesBoitesEnAttente();
        // Le dépôt simulé ne liste rien : la création passe par la nouvelle tentative.
        service.reessayer(b.getId());

        ArgumentCaptor<String> secret = ArgumentCaptor.forClass(String.class);
        verify(serveur).creerBoite(eq("paul.mbarga@sodepa.cm"), eq("Paul Mbarga"), eq(1024), secret.capture());
        verify(utilsService).hasPermission(Permissions.MESSAGERIE_ADMINISTRER);
        BoiteMessagerieEntity creee = enBase.get(b.getId());
        assertEquals(Statut.ACTIVE, creee.getStatut());
        assertTrue(creee.getSecretChiffre().startsWith("v1:"));
        assertFalse(creee.getSecretChiffre().contains(secret.getValue()));
        assertEquals(secret.getValue(), service.secretDe(creee));
        assertTrue(secret.getValue().length() >= 32);
        assertNull(creee.getDerniereErreur());
    }

    @Test
    @DisplayName("un échec du serveur est noté et compté ; la boîte sera retentée")
    void echecDuServeur() {
        doThrow(new ServeurMessageriePort.ServeurMessagerieException("serveur injoignable"))
                .when(serveur).creerBoite(anyString(), anyString(), anyInt(), anyString());
        BoiteMessagerieEntity b = service.preparerBoitePersonnelle(compte("paul.mbarga@sodepa.cm"));
        service.reessayer(b.getId());
        BoiteMessagerieEntity apres = enBase.get(b.getId());
        assertEquals(Statut.EN_ERREUR, apres.getStatut());
        assertEquals(1, apres.getTentatives());
        assertEquals("serveur injoignable", apres.getDerniereErreur());
        assertNull(apres.getSecretChiffre());
    }

    @Test
    @DisplayName("sans serveur ni clé, rien n'est tenté : la boîte attend, avec la raison")
    void configurationManquante() {
        serveurDisponible = null;
        BoiteMessagerieEntity b = service.preparerBoitePersonnelle(compte("paul.mbarga@sodepa.cm"));
        service.reessayer(b.getId());
        assertEquals(Statut.A_CREER, enBase.get(b.getId()).getStatut());
        assertEquals(0, enBase.get(b.getId()).getTentatives());
        assertTrue(enBase.get(b.getId()).getDerniereErreur().contains("Aucun serveur"));

        serveurDisponible = serveur;
        proprietes.setCle(null);
        service.reessayer(b.getId());
        assertTrue(enBase.get(b.getId()).getDerniereErreur().contains("MESSAGERIE_CLE"));
        verify(serveur, never()).creerBoite(anyString(), anyString(), anyInt(), anyString());
    }

    @Test
    @DisplayName("une boîte n'est préparée que pour une adresse professionnelle, une seule fois")
    void adresseProfessionnelle() {
        assertThrows(ConflitMetierException.class, () -> service.preparerBoitePersonnelle(compte("paul@gmail.com")));
        UtilisateurEntity c = compte("paul.mbarga@sodepa.cm");
        BoiteMessagerieEntity premiere = service.preparerBoitePersonnelle(c);
        assertSame(premiere, service.preparerBoitePersonnelle(c));
        assertEquals(1, enBase.size());
    }

    @Test
    @DisplayName("après le peuplement de démonstration, chaque employé retrouve sa boîte, sans session ni permission")
    @SuppressWarnings("unchecked")
    void dotationApresPeuplement() {
        UtilisateurEntity employe = compte("paul.mbarga@sodepa.cm");
        when(utilisateurs.findById(employe.getId())).thenReturn(Optional.of(employe));
        EntityManager em = mock(EntityManager.class);
        TypedQuery<UUID> requete = mock(TypedQuery.class);
        when(em.createQuery(anyString(), eq(UUID.class))).thenReturn(requete);
        when(requete.getResultList()).thenReturn(List.of(employe.getId()));
        ReflectionTestUtils.setField(service, "em", em);

        BoitesMessagerie.Dotation dotation = service.doterApresPeuplement();

        assertEquals(1, dotation.comptesEmployes());
        assertEquals(1, dotation.boitesPreparees());
        assertTrue(dotation.echecs().isEmpty());
        assertEquals("paul.mbarga@sodepa.cm", enBase.values().iterator().next().getAdresse());
        verify(utilsService, never()).hasPermission(any());
        // Une seconde dotation ne prépare rien de plus.
        assertEquals(0, service.doterApresPeuplement().boitesPreparees());
    }
}

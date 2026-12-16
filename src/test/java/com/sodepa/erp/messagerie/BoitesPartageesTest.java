package com.sodepa.erp.messagerie;

import com.sodepa.erp.messagerie.application.AdressesMessagerie;
import com.sodepa.erp.messagerie.application.BoitesMessagerie;
import com.sodepa.erp.messagerie.application.BoitesPartagees;
import com.sodepa.erp.messagerie.config.MessagerieProperties;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieEntity;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieRepository;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BoitesPartageesTest {

    private final Map<UUID, BoiteMessagerieEntity> enBase = new HashMap<>();
    private final Map<UUID, PosteEntity> organigramme = new HashMap<>();
    private final BoitesMessagerie cycleDeVie = mock(BoitesMessagerie.class);
    private final UtilsService utilsService = mock(UtilsService.class);
    private BoitesPartagees service;
    private UUID secretaire;
    private UUID assistante;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void preparer() {
        MessagerieProperties proprietes = new MessagerieProperties();
        BoiteMessagerieRepository boites = mock(BoiteMessagerieRepository.class);
        when(boites.save(any())).thenAnswer(i -> {
            BoiteMessagerieEntity b = i.getArgument(0);
            enBase.put(b.getId(), b);
            return b;
        });
        when(boites.findById(any())).thenAnswer(i -> Optional.ofNullable(enBase.get(i.<UUID>getArgument(0))));
        when(boites.existsByAdresse(anyString())).thenAnswer(i -> enBase.values().stream()
                .anyMatch(b -> b.getAdresse().equals(i.getArgument(0))));
        UserRepository utilisateurs = mock(UserRepository.class);
        when(utilisateurs.findByEmail(anyString())).thenReturn(Optional.empty());
        PosteRepository postes = mock(PosteRepository.class);
        when(postes.findAllById(any())).thenAnswer(i -> ((Collection<UUID>) i.getArgument(0)).stream()
                .map(organigramme::get).filter(java.util.Objects::nonNull).toList());
        secretaire = poste("PST-SEC-DG", "Secrétaire du DG");
        assistante = poste("PST-AST-DG", "Assistante du DG");
        service = new BoitesPartagees(boites, new AdressesMessagerie(proprietes, utilisateurs, boites), postes,
                cycleDeVie, proprietes, utilsService);
    }

    private UUID poste(String code, String intitule) {
        PosteEntity p = new PosteEntity();
        p.setId(UUID.randomUUID());
        p.setCodePoste(code);
        p.setIntitule(intitule);
        organigramme.put(p.getId(), p);
        return p.getId();
    }

    @Test
    @DisplayName("une boîte partagée se crée rattachée à ses postes, puis s'ouvre sur le serveur de mail")
    void creation() {
        BoiteMessagerieEntity b = service.creer(" Secretariat.DG@sodepa.cm ", " Secrétariat DG ",
                List.of(secretaire, assistante));

        assertEquals("secretariat.dg@sodepa.cm", b.getAdresse());
        assertEquals("Secrétariat DG", b.getNomAffiche());
        assertEquals(BoiteMessagerieEntity.Type.PARTAGEE, b.getType());
        assertEquals(BoiteMessagerieEntity.Statut.A_CREER, b.getStatut());
        assertEquals(Set.of(secretaire, assistante), b.getPostes());
        assertNull(b.getUtilisateurId());
        verify(cycleDeVie).provisionnerApresValidation(b.getId());
        verify(utilsService).hasPermission(Permissions.MESSAGERIE_ADMINISTRER);
        assertEquals("Secrétaire du DG", service.postes(b.getPostes()).get(secretaire).intitule());
    }

    @Test
    @DisplayName("adresse prise, réservée ou hors domaine, sans poste ou avec un poste inconnu : refusée")
    void refus() {
        service.creer("courrier@sodepa.cm", "Courrier", List.of(secretaire));
        assertEquals("ADRESSE_DEJA_UTILISEE", assertThrows(ConflitMetierException.class,
                () -> service.creer("courrier@sodepa.cm", "Courrier", List.of(secretaire))).getCode());
        assertEquals("ADRESSE_RESERVEE", assertThrows(ConflitMetierException.class,
                () -> service.creer("postmaster@sodepa.cm", "Poste", List.of(secretaire))).getCode());
        assertEquals("ADRESSE_HORS_DOMAINE", assertThrows(ConflitMetierException.class,
                () -> service.creer("dg@exemple.cm", "DG", List.of(secretaire))).getCode());
        assertEquals("POSTES_REQUIS", assertThrows(RequeteInvalideException.class,
                () -> service.creer("dg@sodepa.cm", "DG", List.of())).getCode());
        assertEquals("POSTE_INCONNU", assertThrows(RequeteInvalideException.class,
                () -> service.creer("dg@sodepa.cm", "DG", List.of(UUID.randomUUID()))).getCode());
        assertEquals("NOM_BOITE_INVALIDE", assertThrows(RequeteInvalideException.class,
                () -> service.creer("dg@sodepa.cm", "DG\r\nBcc: x@y", List.of(secretaire))).getCode());
        verify(cycleDeVie, times(1)).provisionnerApresValidation(any());
    }

    @Test
    @DisplayName("les postes d'une boîte partagée changent ; une boîte personnelle ne se rattache à aucun poste")
    void modification() {
        BoiteMessagerieEntity b = service.creer("courrier@sodepa.cm", "Courrier", List.of(secretaire));
        BoiteMessagerieEntity modifiee = service.modifier(b.getId(), "Courrier arrivée", List.of(assistante));
        assertEquals(Set.of(assistante), modifiee.getPostes());
        assertEquals("Courrier arrivée", modifiee.getNomAffiche());

        BoiteMessagerieEntity perso = BoiteMessagerieEntity.builder().id(UUID.randomUUID())
                .adresse("awa.ngo@sodepa.cm").type(BoiteMessagerieEntity.Type.PERSONNELLE)
                .utilisateurId(UUID.randomUUID()).nomAffiche("Awa Ngo").build();
        enBase.put(perso.getId(), perso);
        assertEquals("BOITE_PERSONNELLE", assertThrows(ConflitMetierException.class,
                () -> service.modifier(perso.getId(), "Awa", List.of(secretaire))).getCode());
        verify(cycleDeVie, never()).provisionnerApresValidation(perso.getId());
    }
}

package com.sodepa.erp.messagerie;

import com.icegreen.greenmail.configuration.GreenMailConfiguration;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetup;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.sodepa.erp.messagerie.application.ChiffrementSecrets;
import com.sodepa.erp.messagerie.application.ConnexionBoite;
import com.sodepa.erp.messagerie.application.DepartsMessagerie;
import com.sodepa.erp.messagerie.application.OrganigrammeDesDeparts;
import com.sodepa.erp.messagerie.config.MessagerieProperties;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieEntity;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieRepository;
import com.sodepa.erp.messagerie.infrastructure.DepartMessagerieEntity;
import com.sodepa.erp.messagerie.infrastructure.DepartMessagerieRepository;
import com.sodepa.erp.messagerie.infrastructure.TransfertMessagerieEntity;
import com.sodepa.erp.messagerie.spi.ServeurMessageriePort;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.PlatformTransactionManager;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Départs de bout en bout contre un vrai serveur IMAP (GreenMail) : base et
 * organigramme en mémoire, serveur de mail simulé pour les redirections,
 * fermetures et quotas.
 */
class DepartsMessagerieTest {

    private static final String DESIRE = "desire.wetjeng@sodepa.cm";
    private static final String AWA = "awa.ngo@sodepa.cm";
    private static final String PAUL = "paul.mbia@sodepa.cm";
    private static final String MDP = "Ms7-essai";
    private static final String ARCHIVE = "Archives — Désiré Wetjeng";

    @RegisterExtension
    static final GreenMailExtension SERVEUR = new GreenMailExtension(ServerSetup.dynamicPort(ServerSetupTest.SMTP_IMAP))
            .withConfiguration(GreenMailConfiguration.aConfig().withUser(DESIRE, DESIRE, MDP)
                    .withUser(AWA, AWA, MDP).withUser(PAUL, PAUL, MDP));

    private final UUID desireId = UUID.randomUUID();
    private final UUID awaId = UUID.randomUUID();
    private final UUID paulId = UUID.randomUUID();
    private final UUID posteDaf = UUID.randomUUID();
    private final UUID posteAdjoint = UUID.randomUUID();

    private final Map<UUID, BoiteMessagerieEntity> boites = new HashMap<>();
    private final Map<UUID, DepartMessagerieEntity> departs = new HashMap<>();
    private final Set<UUID> inactifs = new HashSet<>();
    private final Map<UUID, List<UUID>> postesQuittes = new HashMap<>();
    private final Map<UUID, List<OrganigrammeDesDeparts.Occupant>> occupants = new HashMap<>();

    private final ServeurMessageriePort port = mock(ServeurMessageriePort.class);
    private final UtilsService utilsService = mock(UtilsService.class);
    private final MessagerieProperties proprietes = new MessagerieProperties();
    private ChiffrementSecrets chiffrement;
    private DepartsMessagerie service;
    private BoiteMessagerieEntity boiteDesire;
    private BoiteMessagerieEntity boiteAwa;
    private BoiteMessagerieEntity boitePaul;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void preparer() {
        byte[] cle = new byte[32];
        new SecureRandom().nextBytes(cle);
        proprietes.setCle(Base64.getEncoder().encodeToString(cle));
        proprietes.getImap().setHote("127.0.0.1");
        proprietes.getImap().setPort(SERVEUR.getImap().getPort());
        proprietes.setMessagesParPassage(500);
        chiffrement = new ChiffrementSecrets(proprietes);

        boiteDesire = boite(DESIRE, "Désiré Wetjeng", desireId, 1024);
        boiteAwa = boite(AWA, "Awa Ngo", awaId, 1024);
        boitePaul = boite(PAUL, "Paul Mbia", paulId, 1024);

        BoiteMessagerieRepository depotBoites = mock(BoiteMessagerieRepository.class);
        when(depotBoites.findById(any())).thenAnswer(a -> Optional.ofNullable(boites.get(a.<UUID>getArgument(0))));
        when(depotBoites.findByUtilisateurId(any())).thenAnswer(a -> boites.values().stream()
                .filter(b -> a.getArgument(0).equals(b.getUtilisateurId())).findFirst());
        when(depotBoites.findAllById(any())).thenAnswer(a -> ((Collection<UUID>) a.getArgument(0)).stream()
                .map(boites::get).filter(java.util.Objects::nonNull).toList());

        DepartMessagerieRepository depotDeparts = mock(DepartMessagerieRepository.class);
        when(depotDeparts.findById(any())).thenAnswer(a -> Optional.ofNullable(departs.get(a.<UUID>getArgument(0))));
        when(depotDeparts.save(any())).thenAnswer(a -> {
            DepartMessagerieEntity d = a.getArgument(0);
            departs.put(d.getId(), d);
            return d;
        });
        when(depotDeparts.findByStatutInOrderByDateDepartAsc(any())).thenAnswer(a -> departs.values().stream()
                .filter(d -> ((Collection<?>) a.getArgument(0)).contains(d.getStatut()))
                .sorted(Comparator.comparing(DepartMessagerieEntity::getDateDepart)).toList());
        when(depotDeparts.findAllByOrderByDateDepartDesc()).thenAnswer(a -> List.copyOf(departs.values()));
        when(depotDeparts.boitesDeComptesDesactives()).thenAnswer(a -> boites.values().stream()
                .filter(b -> b.getType() == BoiteMessagerieEntity.Type.PERSONNELLE)
                .filter(b -> b.getStatut() == BoiteMessagerieEntity.Statut.ACTIVE)
                .filter(b -> inactifs.contains(b.getUtilisateurId()))
                .filter(b -> departs.values().stream().noneMatch(d -> d.getBoiteId().equals(b.getId())
                        && d.getStatut() == DepartMessagerieEntity.Statut.EN_COURS))
                .map(BoiteMessagerieEntity::getId).toList());

        OrganigrammeDesDeparts organigramme = new OrganigrammeDesDeparts() {
            @Override
            public List<UUID> postesAuDepart(UUID utilisateurId) {
                return postesQuittes.getOrDefault(utilisateurId, List.of());
            }

            @Override
            public List<Occupant> occupants(UUID posteId) {
                return occupants.getOrDefault(posteId, List.of()).stream()
                        .filter(o -> !inactifs.contains(o.utilisateurId())).toList();
            }

            @Override
            public String libelle(UUID posteId) {
                return posteId.equals(posteDaf) ? "Directeur administratif et financier" : "Adjoint";
            }

            @Override
            public Set<UUID> actifs(Collection<UUID> ids) {
                Set<UUID> actifs = new HashSet<>(ids);
                actifs.removeAll(inactifs);
                return actifs;
            }
        };

        ObjectProvider<ServeurMessageriePort> fournisseur = mock(ObjectProvider.class);
        when(fournisseur.getObject()).thenReturn(port);
        when(fournisseur.getIfAvailable()).thenReturn(port);
        when(utilsService.getCurrentUserData()).thenReturn(UserData.builder().userId(UUID.randomUUID().toString())
                .username("admin").build());

        ConnexionBoite connexion = new ConnexionBoite(depotBoites, chiffrement, proprietes, utilsService,
                compte -> Set.of());
        service = new DepartsMessagerie(depotDeparts, depotBoites, organigramme, connexion, proprietes, fournisseur,
                utilsService, mock(PlatformTransactionManager.class));
    }

    private BoiteMessagerieEntity boite(String adresse, String nom, UUID compte, int quotaMo) {
        BoiteMessagerieEntity b = BoiteMessagerieEntity.builder()
                .id(UUID.randomUUID())
                .adresse(adresse)
                .nomAffiche(nom)
                .type(BoiteMessagerieEntity.Type.PERSONNELLE)
                .utilisateurId(compte)
                .statut(BoiteMessagerieEntity.Statut.ACTIVE)
                .quotaMo(quotaMo)
                .secretChiffre(chiffrement.chiffrer(MDP))
                .build();
        boites.put(b.getId(), b);
        return b;
    }

    /** Trois messages reçus et un rangé dans « Projets ». */
    private void remplirLaBoiteDeDesire() throws Exception {
        for (int i = 1; i <= 3; i++) {
            GreenMailUtil.sendTextEmail(DESIRE, PAUL, "Reçu " + i, "corps " + i, SERVEUR.getSmtp().getServerSetup());
        }
        SERVEUR.waitForIncomingEmail(5_000, 3);
        try (Store s = ouvrir(DESIRE)) {
            Folder projets = s.getFolder("Projets");
            projets.create(Folder.HOLDS_MESSAGES);
            MimeMessage plan = new MimeMessage(Session.getInstance(new Properties()));
            plan.setFrom(new InternetAddress(DESIRE));
            plan.setSubject("Plan 2026");
            plan.setText("x");
            projets.appendMessages(new Message[]{plan});
        }
    }

    private Store ouvrir(String adresse) throws Exception {
        Store store = Session.getInstance(new Properties()).getStore("imap");
        store.connect("127.0.0.1", SERVEUR.getImap().getPort(), adresse, MDP);
        return store;
    }

    private List<String> dossiers(String adresse) throws Exception {
        try (Store s = ouvrir(adresse)) {
            List<String> noms = new ArrayList<>();
            for (Folder f : s.getDefaultFolder().list("*")) {
                noms.add(f.getFullName());
            }
            return noms;
        }
    }

    private int nombre(String adresse, String dossier) throws Exception {
        try (Store s = ouvrir(adresse)) {
            Folder f = s.getFolder(dossier.replace('/', s.getDefaultFolder().getSeparator()));
            f.open(Folder.READ_ONLY);
            try {
                return f.getMessageCount();
            } finally {
                f.close(false);
            }
        }
    }

    private DepartMessagerieEntity seulDepart() {
        assertEquals(1, departs.size());
        return departs.values().iterator().next();
    }

    @Test
    @DisplayName("intérim puis titulaire : redirection, copie complète, quota agrandi, fermeture, puis déplacement")
    void interimPuisTitulaire() throws Exception {
        remplirLaBoiteDeDesire();
        boiteAwa.setQuotaMo(0);
        postesQuittes.put(desireId, List.of(posteDaf));
        occupants.put(posteDaf, List.of(new OrganigrammeDesDeparts.Occupant(awaId, false)));
        inactifs.add(desireId);

        service.traiter();
        DepartMessagerieEntity d = seulDepart();
        TransfertMessagerieEntity t = d.getTransferts().getFirst();
        assertEquals(TransfertMessagerieEntity.Statut.EN_COPIE, t.getStatut());
        assertEquals(TransfertMessagerieEntity.Occupation.INTERIM, t.getOccupation());
        assertEquals(ARCHIVE, t.getRacineCible());
        verify(port).rediriger(DESIRE, List.of(AWA));
        // L'archive ne tenait pas : le quota d'Awa grandit de sa taille.
        verify(port).changerQuota(AWA, 1);
        assertEquals(1, boiteAwa.getQuotaMo());
        assertEquals(1, t.getQuotaAjouteMo());
        assertEquals(0, t.getCopies(), "la copie commence au passage suivant");

        service.traiter();
        assertEquals(TransfertMessagerieEntity.Statut.COPIE, t.getStatut());
        assertEquals(4, t.getCopies());
        assertEquals(3, nombre(AWA, ARCHIVE + "/Réception"));
        assertEquals(1, nombre(AWA, ARCHIVE + "/Projets"));
        verify(port).activer(DESIRE, false);
        assertEquals(BoiteMessagerieEntity.Statut.FERMEE, boiteDesire.getStatut());
        assertEquals(DepartMessagerieEntity.Statut.TERMINE, d.getStatut());

        // Paul est nommé titulaire : le courrier va à lui, l'archive le suit.
        occupants.put(posteDaf, List.of(new OrganigrammeDesDeparts.Occupant(paulId, true),
                new OrganigrammeDesDeparts.Occupant(awaId, false)));
        service.traiter();
        verify(port).rediriger(DESIRE, List.of(PAUL));
        assertEquals(TransfertMessagerieEntity.Statut.REMPLACE, t.getStatut());
        TransfertMessagerieEntity deplacement = d.getTransferts().get(1);
        assertEquals(TransfertMessagerieEntity.Nature.DEPLACEMENT, deplacement.getNature());
        assertEquals(boiteAwa.getId(), deplacement.getBoiteSourceId());
        assertEquals(boitePaul.getId(), deplacement.getBoiteCibleId());
        assertNull(deplacement.getQuotaAjouteMo(), "l'archive tient dans la boîte de Paul");

        service.traiter();
        assertEquals(TransfertMessagerieEntity.Statut.COPIE, deplacement.getStatut());
        assertEquals(3, nombre(PAUL, ARCHIVE + "/Réception"));
        assertEquals(1, nombre(PAUL, ARCHIVE + "/Projets"));
        assertFalse(deplacement.getSourceASupprimer());
        assertTrue(dossiers(AWA).stream().noneMatch(n -> n.startsWith(ARCHIVE)), "retirée de chez Awa");
        verify(port, never()).changerQuota(PAUL, 1024);
    }

    @Test
    @DisplayName("deux postes, un même destinataire : une seule copie")
    void memeDestinataire() throws Exception {
        remplirLaBoiteDeDesire();
        postesQuittes.put(desireId, List.of(posteDaf, posteAdjoint));
        occupants.put(posteDaf, List.of(new OrganigrammeDesDeparts.Occupant(paulId, true)));
        occupants.put(posteAdjoint, List.of(new OrganigrammeDesDeparts.Occupant(paulId, false)));
        inactifs.add(desireId);

        service.traiter();
        service.traiter();
        DepartMessagerieEntity d = seulDepart();
        assertEquals(TransfertMessagerieEntity.Statut.COPIE, d.getTransferts().get(0).getStatut());
        assertEquals(TransfertMessagerieEntity.Statut.DOUBLON, d.getTransferts().get(1).getStatut());
        assertEquals(ARCHIVE, d.getTransferts().get(1).getRacineCible());
        assertEquals(3, nombre(PAUL, ARCHIVE + "/Réception"));
        assertTrue(dossiers(PAUL).stream().noneMatch(n -> n.startsWith(ARCHIVE + " (2)")));
        verify(port).rediriger(DESIRE, List.of(PAUL));
        assertEquals(DepartMessagerieEntity.Statut.TERMINE, d.getStatut());
    }

    @Test
    @DisplayName("sans poste : l'administrateur choisit ; au retour, boîte rouverte, courrier rendu, copie gardée")
    void sansPosteEtRetour() throws Exception {
        remplirLaBoiteDeDesire();
        inactifs.add(desireId);

        service.traiter();
        service.traiter();
        DepartMessagerieEntity d = seulDepart();
        TransfertMessagerieEntity t = d.getTransferts().getFirst();
        assertEquals(TransfertMessagerieEntity.Statut.EN_ATTENTE, t.getStatut());
        verify(port, never()).rediriger(anyString(), any());
        verify(port, never()).activer(anyString(), org.mockito.ArgumentMatchers.anyBoolean());

        assertThrows(ConflitMetierException.class,
                () -> service.choisirDestinataire(d.getId(), t.getId(), boiteDesire.getId()));
        service.choisirDestinataire(d.getId(), t.getId(), boiteAwa.getId());
        assertEquals(TransfertMessagerieEntity.Occupation.ADMIN, t.getOccupation());
        service.traiter();
        service.traiter();
        assertEquals(TransfertMessagerieEntity.Statut.COPIE, t.getStatut());
        assertEquals(DepartMessagerieEntity.Statut.TERMINE, d.getStatut());
        verify(port).rediriger(DESIRE, List.of(AWA));
        assertThrows(ConflitMetierException.class,
                () -> service.choisirDestinataire(d.getId(), t.getId(), boitePaul.getId()));

        inactifs.remove(desireId);
        service.traiter();
        verify(port).activer(DESIRE, true);
        verify(port).rediriger(DESIRE, List.of());
        assertEquals(BoiteMessagerieEntity.Statut.ACTIVE, boiteDesire.getStatut());
        assertEquals(DepartMessagerieEntity.Statut.REVENU, d.getStatut());
        assertNull(d.getRedirection());
        assertEquals(3, nombre(AWA, ARCHIVE + "/Réception"), "la copie reste");
        verify(port, never()).changerQuota(anyString(), anyInt());
    }

    @Test
    @DisplayName("poste vacant : le courrier reste dans la boîte ouverte jusqu'à l'arrivée d'un occupant")
    void posteVacant() throws Exception {
        remplirLaBoiteDeDesire();
        postesQuittes.put(desireId, List.of(posteDaf));
        inactifs.add(desireId);

        service.traiter();
        DepartMessagerieEntity d = seulDepart();
        assertEquals(TransfertMessagerieEntity.Statut.EN_ATTENTE, d.getTransferts().getFirst().getStatut());
        assertEquals(BoiteMessagerieEntity.Statut.ACTIVE, boiteDesire.getStatut());
        verify(port, never()).rediriger(anyString(), any());

        occupants.put(posteDaf, List.of(new OrganigrammeDesDeparts.Occupant(paulId, true)));
        service.traiter();
        service.traiter();
        assertEquals(DepartMessagerieEntity.Statut.TERMINE, d.getStatut());
        assertEquals(TransfertMessagerieEntity.Occupation.TITULAIRE, d.getTransferts().getFirst().getOccupation());
        assertEquals(3, nombre(PAUL, ARCHIVE + "/Réception"));
    }
}

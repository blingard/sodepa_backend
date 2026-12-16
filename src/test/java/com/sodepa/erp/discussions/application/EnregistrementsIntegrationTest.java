package com.sodepa.erp.discussions.application;

import com.sodepa.erp.discussions.application.ArchivesReunions.Dossier;
import com.sodepa.erp.discussions.application.ArchivesReunions.Fichier;
import com.sodepa.erp.discussions.application.Enregistreur.Avancement;
import com.sodepa.erp.discussions.application.Enregistreur.Capture;
import com.sodepa.erp.discussions.application.Enregistreur.Micro;
import com.sodepa.erp.discussions.application.MesReunions.Demande;
import com.sodepa.erp.discussions.application.Transcripteur.Phrase;
import com.sodepa.erp.discussions.application.VuesDiscussions.Enregistrement;
import com.sodepa.erp.discussions.application.VuesDiscussions.Entree;
import com.sodepa.erp.discussions.config.VisioProperties;
import com.sodepa.erp.discussions.infrastructure.EnregistrementEntity;
import com.sodepa.erp.discussions.infrastructure.EnregistrementEntity.Etat;
import com.sodepa.erp.discussions.infrastructure.EnregistrementEntity.Texte;
import com.sodepa.erp.discussions.infrastructure.SonEntity;
import com.sodepa.erp.discussions.infrastructure.UnitesDesComptesOrganigramme;
import com.sodepa.erp.notification.application.NotificationService;
import com.sodepa.erp.notification.presentation.dto.DispatchNotificationRequest;
import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.share.MinioService;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.share.erreurs.ServiceIndisponibleException;
import com.sodepa.erp.support.PostgresIntegrationTest;
import com.sodepa.erp.tempsreel.application.SignauxTempsReel;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import jakarta.persistence.EntityManager;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** L'enregistrement d'une réunion, du bouton de l'organisateur jusqu'à la GED, sur un vrai PostgreSQL. */
@Import({Enregistrements.class, TravauxEnregistrements.class, JetonsLecture.class, VisioProperties.class,
        MesReunions.class, AnnoncesReunions.class, MesDiscussions.class, MesAppels.class, LectureDiscussions.class,
        InvitesExternes.class, UnitesDesComptesOrganigramme.class, PostesOccupes.class})
class EnregistrementsIntegrationTest extends PostgresIntegrationTest {

    private static final Instant DEBUT = Instant.parse("2026-12-16T09:00:00Z");

    @Autowired
    private Enregistrements enregistrements;
    @Autowired
    private TravauxEnregistrements travaux;
    @Autowired
    private JetonsLecture jetons;
    @Autowired
    private VisioProperties proprietes;
    @Autowired
    private MesReunions reunions;
    @Autowired
    private MesAppels appels;
    @Autowired
    private EntityManager em;
    @MockitoBean
    private Enregistreur enregistreur;
    @MockitoBean
    private Transcripteur transcripteur;
    @MockitoBean
    private DepotEnregistrements fichiers;
    @MockitoBean
    private ArchivesReunions archives;
    @MockitoBean
    private NotificationService notifications;
    @MockitoBean
    private MinioService stockage;
    @MockitoBean
    private Visio visio;
    @MockitoBean
    private SignauxTempsReel signaux;
    @MockitoBean
    private UtilsService utilsService;

    private UUID connecte;
    private UUID anne;
    private UUID bruno;
    private UUID reunion;

    @BeforeEach
    void preparer() {
        proprietes.setSecret("un-secret-d-essai-de-plus-de-32-caracteres");
        when(utilsService.getCurrentUserData()).thenAnswer(i -> new UserData("u", "Test", connecte.toString(),
                Set.of(), "u@it.sodepa.cm", Set.of(), "s", "j", "iam", Set.of()));
        when(visio.jeton(any(), any(), any(), anyBoolean())).thenReturn("jeton");
        when(visio.ouvertes(any())).thenAnswer(i -> Set.copyOf(i.getArgument(0)));
        when(enregistreur.filmer(any(), any())).thenReturn("EG_video");
        when(transcripteur.installe()).thenReturn(true);
        anne = compte("Anne");
        bruno = compte("Bruno");
        comme(anne);
        Instant demain = Instant.now().truncatedTo(ChronoUnit.MINUTES).plus(1, ChronoUnit.DAYS);
        reunion = reunions.planifier(new Demande("Budget 2027", null, demain, demain.plus(1, ChronoUnit.HOURS),
                List.of(bruno), List.of())).id();
        // L'annulation du test précédent arrête sa capture après la remise à zéro des bouchons.
        clearInvocations(notifications, signaux, enregistreur);
    }

    private UUID compte(String prenom) {
        UUID id = UUID.randomUUID();
        em.persist(UtilisateurEntity.builder().id(id).username(prenom + "." + id).nom("Essai").prenom(prenom)
                .email(id + "@it.sodepa.cm").iam(UUID.randomUUID()).actif(true)
                .natureCompte(NatureCompte.EMPLOYE).build());
        return id;
    }

    private Enregistrements comme(UUID compte) {
        em.flush();
        em.clear();
        connecte = compte;
        return enregistrements;
    }

    /** Ouvre la réunion et l'enregistre, avec ces micros. */
    private Entree enregistrer(Micro... micros) {
        comme(anne);
        Entree entree = appels.rejoindre(reunion, true);
        when(enregistreur.micros(entree.appelId())).thenReturn(List.of(micros));
        when(enregistreur.garderLeSon(any(), any(), any())).thenAnswer(i -> "EG_" + i.getArgument(1));
        comme(anne).demarrer(reunion);
        return entree;
    }

    private void releve(UUID salle, Map<String, Capture> captures) {
        when(enregistreur.captures(salle)).thenReturn(captures);
        em.flush();
        enregistrements.suivre(salle);
        em.flush();
        em.clear();
    }

    private static Capture finie(Instant debut) {
        return new Capture(Avancement.FINIE, debut, Duration.ofMinutes(10));
    }

    private static Capture enCours() {
        return new Capture(Avancement.EN_COURS, null, Duration.ZERO);
    }

    private Enregistrement seul() {
        List<Enregistrement> tous = comme(bruno).lister(reunion);
        assertEquals(1, tous.size());
        return tous.getFirst();
    }

    private List<SonEntity> sons() {
        return em.createQuery("SELECT s FROM SonEntity s ORDER BY s.piste", SonEntity.class).getResultList();
    }

    private List<DispatchNotificationRequest> envois() {
        ArgumentCaptor<DispatchNotificationRequest> envois = ArgumentCaptor.forClass(DispatchNotificationRequest.class);
        verify(notifications, atLeast(0)).dispatchMultiChannel(envois.capture(), any());
        clearInvocations(notifications);
        return envois.getAllValues();
    }

    @Test
    @DisplayName("l'organisateur seul enregistre, une fois la réunion ouverte, et un seul enregistrement à la fois")
    void demarrer() {
        assertThrows(ConflitMetierException.class, () -> comme(anne).demarrer(reunion));

        comme(anne);
        Entree entree = appels.rejoindre(reunion, true);
        assertTrue(entree.peutEnregistrer());
        assertFalse(entree.enregistree());
        assertThrows(AccesRefuseException.class, () -> comme(bruno).demarrer(reunion));
        UUID inconnu = compte("Claire");
        assertThrows(RessourceIntrouvableException.class, () -> comme(inconnu).demarrer(reunion));
        assertThrows(RessourceIntrouvableException.class, () -> comme(inconnu).lister(reunion));

        assertEquals(Etat.EN_COURS, comme(anne).demarrer(reunion).etat());
        assertThrows(ConflitMetierException.class, () -> comme(anne).demarrer(reunion));
        verify(enregistreur, times(1)).filmer(any(), any());

        comme(bruno);
        Entree deBruno = appels.rejoindre(reunion, true);
        assertTrue(deBruno.enregistree());
        assertFalse(deBruno.peutEnregistrer());

        assertThrows(AccesRefuseException.class, () -> comme(bruno).arreter(reunion));
        comme(anne).arreter(reunion);
        verify(enregistreur).arreter("EG_video");
    }

    @Test
    @DisplayName("chaque micro est gardé à part, une seule fois, y compris ceux qui arrivent en cours de route")
    void microsGardes() throws Exception {
        UUID salle = enregistrer(new Micro("TR_anne", "Anne Essai")).appelId();
        assertEquals(List.of("TR_anne"), sons().stream().map(SonEntity::getPiste).toList());

        when(enregistreur.micros(salle)).thenReturn(
                List.of(new Micro("TR_anne", "Anne Essai"), new Micro("TR_paul", "Paul Client")));
        releve(salle, Map.of("EG_video", enCours(), "EG_TR_anne", enCours()));
        releve(salle, Map.of("EG_video", enCours(), "EG_TR_anne", enCours(), "EG_TR_paul", enCours()));

        assertEquals(List.of("Anne Essai", "Paul Client"), sons().stream().map(SonEntity::getNom).toList());
        verify(enregistreur, times(2)).garderLeSon(eq(salle), any(), any());
        assertEquals(Etat.EN_COURS, seul().etat());
    }

    @Test
    @DisplayName("la vidéo finie est à ranger ; les sons encore ouverts sont arrêtés, et le texte les attend")
    void fin() {
        UUID salle = enregistrer(new Micro("TR_anne", "Anne Essai")).appelId();
        releve(salle, Map.of("EG_video", finie(DEBUT), "EG_TR_anne", enCours()));

        Enregistrement e = seul();
        assertEquals(Etat.A_RANGER, e.etat());
        assertEquals(Texte.ATTENTE, e.texte());
        assertEquals(600, e.dureeSecondes());
        verify(enregistreur).arreter("EG_TR_anne");
        assertThrows(ConflitMetierException.class, () -> comme(anne).lireVideo(reunion, e.id()));

        releve(salle, Map.of("EG_video", finie(DEBUT), "EG_TR_anne", finie(DEBUT.plusSeconds(5))));
        assertEquals(SonEntity.Etat.PRET, sons().getFirst().getEtat());
    }

    @Test
    @DisplayName("une capture ratée le dit à l'organisateur ; sans service de retranscription, la vidéo suffit")
    void echecs() {
        UUID salle = enregistrer().appelId();
        Map<String, Capture> ratee = Map.of("EG_video", new Capture(Avancement.RATEE, null, Duration.ZERO));
        releve(salle, ratee);
        releve(salle, ratee);
        assertEquals(Etat.EN_COURS, seul().etat(), "elle est relancée");
        assertTrue(envois().isEmpty());
        releve(salle, ratee);
        verify(enregistreur, times(3)).filmer(eq(salle), any());
        assertEquals(Etat.ECHEC, seul().etat());
        List<DispatchNotificationRequest> envois = envois();
        assertEquals(List.of(anne), envois.stream().map(DispatchNotificationRequest::utilisateurId).toList());

        when(transcripteur.installe()).thenReturn(false);
        comme(anne).demarrer(reunion);
        releve(salle, Map.of("EG_video", finie(DEBUT)));
        assertEquals(Texte.AUCUN, comme(anne).lister(reunion).getLast().texte());
    }

    @Test
    @DisplayName("arrêtée avant d'avoir démarré, ou interrompue en route, une capture n'est pas relancée")
    void sansRelance() {
        UUID salle = enregistrer().appelId();
        comme(anne).arreter(reunion);
        releve(salle, Map.of("EG_video", new Capture(Avancement.RATEE, null, Duration.ZERO)));
        assertEquals(Etat.ECHEC, seul().etat());

        comme(anne).demarrer(reunion);
        releve(salle, Map.of("EG_video", new Capture(Avancement.RATEE, DEBUT, Duration.ZERO)));
        assertEquals(Etat.ECHEC, comme(anne).lister(reunion).getLast().etat());
        verify(enregistreur, times(2)).filmer(eq(salle), any());
    }

    @Test
    @DisplayName("lancement sans réponse : la capture partie quand même est arrêtée, et rien n'est gardé")
    void lancementSansReponse() {
        comme(anne);
        appels.rejoindre(reunion, true);
        when(enregistreur.filmer(any(), any())).thenThrow(new ServiceIndisponibleException("X", "trop long"));
        when(enregistreur.captures(any())).thenReturn(Map.of("EG_perdue", enCours(), "EG_vieille", finie(DEBUT)));

        assertThrows(ServiceIndisponibleException.class, () -> enregistrements.demarrer(reunion));
        verify(enregistreur).arreter("EG_perdue");
        verify(enregistreur, never()).arreter("EG_vieille");
        assertTrue(enregistrements.lister(reunion).isEmpty());
    }

    /** Un enregistrement fini, dont Anne puis Bruno ont parlé. */
    private Enregistrement fini() {
        UUID salle = enregistrer(new Micro("TR_anne", "Anne Essai"), new Micro("TR_bruno", "Bruno Essai")).appelId();
        releve(salle, Map.of("EG_video", finie(DEBUT), "EG_TR_anne", finie(DEBUT.plusSeconds(2)),
                "EG_TR_bruno", finie(DEBUT.plusSeconds(60))));
        clearInvocations(notifications);
        return seul();
    }

    @Test
    @DisplayName("la vidéo est rangée pour l'organisateur et les invités, qui sont prévenus ; la capture est effacée")
    void ranger() {
        Enregistrement e = fini();
        UUID document = UUID.randomUUID();
        when(fichiers.ouvrir(any())).thenReturn(new ByteArrayInputStream(new byte[3]));
        when(fichiers.taille(any())).thenReturn(3L);
        when(archives.rangerVideo(any(), any(), anyLong())).thenReturn(document);

        travaux.rangerVideo(e.id());

        ArgumentCaptor<Dossier> dossier = ArgumentCaptor.forClass(Dossier.class);
        verify(archives).rangerVideo(dossier.capture(), any(), eq(3L));
        assertEquals(anne, dossier.getValue().organisateur());
        assertEquals(Set.of(bruno), dossier.getValue().invites());
        assertEquals("Budget 2027", dossier.getValue().sujet());
        assertEquals(Etat.PRET, seul().etat());
        assertEquals(document, seul().videoDocumentId());
        verify(fichiers).supprimer(e.id() + "/video.mp4");
        assertEquals(Set.of(anne, bruno), Set.copyOf(envois().stream()
                .map(DispatchNotificationRequest::utilisateurId).toList()));

        when(archives.ouvrir(document)).thenReturn(Optional.of(new Fichier("v.mp4", "video/mp4", 3, null)));
        String jeton = comme(bruno).lireVideo(reunion, e.id());
        assertEquals(Optional.of(document), jetons.lire(jeton));
        assertTrue(jetons.lire(jeton.substring(0, jeton.length() - 2) + "AA").isEmpty());
        assertTrue(jetons.lire(jetons.pour(document, Instant.now().minusSeconds(1))).isEmpty());
        assertTrue(jetons.lire("n'importe quoi").isEmpty());
    }

    @Test
    @DisplayName("une GED en panne laisse la capture en place, pour un nouvel essai")
    void rangerPlusTard() {
        Enregistrement e = fini();
        when(fichiers.ouvrir(any())).thenReturn(new ByteArrayInputStream(new byte[3]));
        when(archives.rangerVideo(any(), any(), anyLong())).thenThrow(new IllegalStateException("panne"));

        travaux.rangerVideo(e.id());

        assertEquals(Etat.A_RANGER, seul().etat());
        verify(fichiers, never()).supprimer(anyString());
        assertTrue(envois().isEmpty());
    }

    @Test
    @DisplayName("le texte remet les paroles de chacun dans l'ordre de la réunion, avec son nom")
    void retranscrire() throws IOException {
        Enregistrement e = fini();
        UUID document = UUID.randomUUID();
        when(fichiers.ouvrir(any())).thenAnswer(i -> new ByteArrayInputStream(i.getArgument(0, String.class).getBytes()));
        String sonAnne = sons().stream().filter(s -> s.getNom().startsWith("Anne")).findFirst().orElseThrow().cle();
        when(transcripteur.transcrire(any())).thenAnswer(i -> new String(
                i.getArgument(0, java.io.InputStream.class).readAllBytes()).equals(sonAnne)
                ? List.of(new Phrase(1_000, 3_000, "Bonjour à tous."), new Phrase(3_500, 6_000, "Voici le budget."),
                new Phrase(90_000, 92_000, "Merci Bruno."))
                : List.of(new Phrase(2_000, 5_000, "Je propose une baisse.")));
        when(archives.rangerTexte(any(), any())).thenReturn(document);

        travaux.retranscrire(e.id());

        ArgumentCaptor<byte[]> docx = ArgumentCaptor.forClass(byte[].class);
        verify(archives).rangerTexte(any(), docx.capture());
        String texte;
        try (XWPFWordExtractor lu = new XWPFWordExtractor(
                new XWPFDocument(new ByteArrayInputStream(docx.getValue())))) {
            texte = lu.getText();
        }
        assertTrue(texte.contains("Budget 2027"), texte);
        assertTrue(texte.contains("mercredi 16 décembre 2026 à 10h00"), texte);
        int anneAvant = texte.indexOf("[00:00:03] Anne Essai : Bonjour à tous. Voici le budget.");
        int brunoApres = texte.indexOf("[00:01:02] Bruno Essai : Je propose une baisse.");
        int anneFin = texte.indexOf("[00:01:32] Anne Essai : Merci Bruno.");
        assertTrue(anneAvant > 0 && anneAvant < brunoApres && brunoApres < anneFin, texte);

        assertEquals(Texte.PRET, seul().texte());
        assertEquals(document, seul().texteDocumentId());
        verify(fichiers, times(2)).supprimer(any());
        assertTrue(sons().stream().allMatch(s -> s.getPhrases() == null));
    }

    @Test
    @DisplayName("service arrêté : l'essai ne compte pas ; après trois échecs, l'organisateur peut relancer")
    void retranscrirePlusTard() {
        Enregistrement e = fini();
        when(fichiers.ouvrir(any())).thenAnswer(i -> new ByteArrayInputStream(new byte[1]));
        when(transcripteur.transcrire(any())).thenThrow(new ServiceIndisponibleException("X", "arrêté"));
        essais(e.id(), 3);
        travaux.retranscrire(e.id());
        assertEquals(Texte.ATTENTE, seul().texte());
        em.clear();
        assertEquals(2, em.find(EnregistrementEntity.class, e.id()).getTexteEssais());
        assertThrows(ConflitMetierException.class, () -> comme(anne).retranscrire(reunion, e.id()));

        doThrow(new IllegalStateException("son illisible")).when(transcripteur).transcrire(any());
        essais(e.id(), 3);
        travaux.retranscrire(e.id());
        assertEquals(Texte.ECHEC, seul().texte());
        assertEquals(List.of(anne), envois().stream().map(DispatchNotificationRequest::utilisateurId).toList());
        verify(fichiers, never()).supprimer(any());

        assertThrows(AccesRefuseException.class, () -> comme(bruno).retranscrire(reunion, e.id()));
        assertEquals(Texte.ATTENTE, comme(anne).retranscrire(reunion, e.id()).texte());
    }

    private void essais(UUID id, int essais) {
        em.createQuery("UPDATE EnregistrementEntity e SET e.texteEssais = :n WHERE e.id = :id")
                .setParameter("n", essais).setParameter("id", id).executeUpdate();
        em.clear();
    }
}

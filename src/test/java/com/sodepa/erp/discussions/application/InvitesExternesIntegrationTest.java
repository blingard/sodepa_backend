package com.sodepa.erp.discussions.application;

import com.sodepa.erp.discussions.application.InvitesExternes.Saisie;
import com.sodepa.erp.discussions.application.MesReunions.Demande;
import com.sodepa.erp.discussions.application.VuesDiscussions.EtatExterne;
import com.sodepa.erp.discussions.application.VuesDiscussions.Invitation;
import com.sodepa.erp.discussions.application.VuesDiscussions.InviteExterne;
import com.sodepa.erp.discussions.application.VuesDiscussions.PhaseInvitation;
import com.sodepa.erp.discussions.application.VuesDiscussions.Reunion;
import com.sodepa.erp.discussions.infrastructure.UnitesDesComptesOrganigramme;
import com.sodepa.erp.notification.application.NotificationService;
import com.sodepa.erp.notification.infrastructure.entities.CanalNotification;
import com.sodepa.erp.notification.presentation.dto.DispatchNotificationRequest;
import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.share.MinioService;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.support.PostgresIntegrationTest;
import com.sodepa.erp.tempsreel.application.SignauxTempsReel;
import com.sodepa.erp.tempsreel.application.Sujet;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Les invités sans compte, sur un vrai PostgreSQL : ce que leur lien ouvre, quand, et qui en décide. */
@Import({MesReunions.class, AnnoncesReunions.class, MesDiscussions.class, MesAppels.class, Enregistrements.class, LectureDiscussions.class,
        InvitesExternes.class, UnitesDesComptesOrganigramme.class, PostesOccupes.class})
class InvitesExternesIntegrationTest extends PostgresIntegrationTest {

    private static final Saisie PAUL = new Saisie(" Paul Client ", "Paul@Client.cm ");
    private static final Saisie MARIE = new Saisie("Marie Banque", "marie@banque.cm");

    @Autowired
    private MesReunions reunions;
    @Autowired
    private MesAppels appels;
    @Autowired
    private InvitesExternes externes;
    @Autowired
    private EntityManager em;
    @MockitoBean
    private NotificationService notifications;
    @MockitoBean
    private MinioService stockage;
    @MockitoBean
    private Visio visio;
    @MockitoBean
    private Enregistreur enregistreur;
    @MockitoBean
    private Transcripteur transcripteur;
    @MockitoBean
    private ArchivesReunions archives;
    @MockitoBean
    private JetonsLecture jetonsLecture;
    @MockitoBean
    private SignauxTempsReel signaux;
    @MockitoBean
    private UtilsService utilsService;

    private UUID connecte;
    private UUID anne;
    private UUID bruno;
    private final Instant maintenant = Instant.now().truncatedTo(ChronoUnit.MINUTES);
    private final Instant demain = maintenant.plus(1, ChronoUnit.DAYS);

    @BeforeEach
    void preparer() {
        when(utilsService.getCurrentUserData()).thenAnswer(i -> new UserData("u", "Test", connecte.toString(),
                Set.of(), "u@it.sodepa.cm", Set.of(), "s", "j", "iam", Set.of()));
        when(visio.jeton(any(), any(), any(), anyBoolean())).thenReturn("jeton");
        anne = compte("Anne");
        bruno = compte("Bruno");
    }

    private UUID compte(String prenom) {
        UUID id = UUID.randomUUID();
        em.persist(UtilisateurEntity.builder().id(id).username(prenom + "." + id).nom("Essai").prenom(prenom)
                .email(id + "@it.sodepa.cm").iam(UUID.randomUUID()).actif(true)
                .natureCompte(NatureCompte.EMPLOYE).build());
        return id;
    }

    private MesReunions comme(UUID compte) {
        em.flush();
        em.clear();
        connecte = compte;
        return reunions;
    }

    private static Demande demande(Instant debut, List<UUID> invites, Saisie... externes) {
        return new Demande("Budget 2027", null, debut, debut.plus(1, ChronoUnit.HOURS), invites, List.of(externes));
    }

    private static String jeton(InviteExterne externe) {
        return externe.lien().substring(externe.lien().indexOf('#') + 1);
    }

    private PhaseInvitation phase(String jeton) {
        em.flush();
        em.clear();
        return externes.consulter(jeton).phase();
    }

    /** Déplace la réunion dans le passé ou l'avenir sans passer par les règles de l'organisateur. */
    private void decaler(UUID reunion, Instant debut) {
        em.flush();
        em.createQuery("UPDATE ReunionEntity r SET r.debut = :debut, r.fin = :fin WHERE r.discussionId = :id")
                .setParameter("debut", debut).setParameter("fin", debut.plus(1, ChronoUnit.HOURS))
                .setParameter("id", reunion).executeUpdate();
        em.clear();
    }

    private List<DispatchNotificationRequest> envois() {
        ArgumentCaptor<DispatchNotificationRequest> envois = ArgumentCaptor.forClass(DispatchNotificationRequest.class);
        verify(notifications, atLeast(0)).dispatchMultiChannel(envois.capture(), any());
        clearInvocations(notifications);
        return envois.getAllValues();
    }

    @Test
    @DisplayName("l'invité externe reçoit son lien par e-mail seulement ; ses collègues de réunion ne le voient pas")
    void inviter() {
        Reunion r = comme(anne).planifier(demande(demain, List.of(bruno), PAUL, MARIE, MARIE));

        assertEquals(List.of("Marie Banque", "Paul Client"), r.externes().stream().map(InviteExterne::nom).toList());
        InviteExterne paul = r.externes().get(1);
        assertEquals("paul@client.cm", paul.email());
        assertEquals(EtatExterne.INVITE, paul.etat());
        assertNotEquals(paul.lien(), r.externes().getFirst().lien());

        List<DispatchNotificationRequest> envois = envois();
        assertEquals(3, envois.size());
        DispatchNotificationRequest aPaul = envois.stream().filter(e -> "paul@client.cm".equals(e.email())).findFirst()
                .orElseThrow();
        assertNull(aPaul.utilisateurId());
        assertEquals(List.of(CanalNotification.EMAIL), aPaul.canaux());
        assertTrue(aPaul.messageCorps().contains("/invitation#" + jeton(paul)), aPaul.messageCorps());
        assertFalse(aPaul.messageCorps().contains("/discussions/reunions"));
        assertTrue(envois.stream().filter(e -> Objects.equals(e.utilisateurId(), bruno))
                .noneMatch(e -> e.messageCorps().contains("/invitation#")));

        InviteExterne vuParBruno = comme(bruno).lister(demain, demain.plusSeconds(60)).getFirst().externes().get(1);
        assertEquals("Paul Client", vuParBruno.nom());
        assertNull(vuParBruno.lien());
        assertNull(vuParBruno.email());
        assertNull(vuParBruno.etat());
    }

    @Test
    @DisplayName("une réunion peut n'avoir que des invités externes ; un nom vide ou une adresse fausse est refusé")
    void saisie() {
        assertTrue(comme(anne).planifier(demande(demain, List.of(), PAUL)).invites().isEmpty());
        for (Saisie fausse : List.of(new Saisie("", "a@b.cm"), new Saisie("Paul", "paul"), new Saisie("Paul", null),
                new Saisie("Paul", "paul@client.cm, autre@client.cm"), new Saisie("Paul", "Paul <p@client.cm>"),
                new Saisie("x".repeat(101), "a@b.cm"))) {
            assertThrows(RequeteInvalideException.class,
                    () -> comme(anne).planifier(demande(demain, List.of(bruno), fausse)), fausse.toString());
        }
    }

    @Test
    @DisplayName("il demande à entrer à partir du quart d'heure d'avant ; l'organisateur seul l'accepte ; la salle doit être ouverte")
    void entrer() {
        UUID id = comme(anne).planifier(demande(demain, List.of(bruno), PAUL)).id();
        InviteExterne paul = comme(anne).lister(demain, demain.plusSeconds(60)).getFirst().externes().getFirst();
        String jeton = jeton(paul);
        assertEquals(PhaseInvitation.TROP_TOT, phase(jeton));
        assertEquals(PhaseInvitation.TROP_TOT, externes.demander(jeton).phase());

        decaler(id, maintenant.plus(10, ChronoUnit.MINUTES));
        Invitation invitation = externes.consulter(jeton);
        assertEquals(PhaseInvitation.A_DEMANDER, invitation.phase());
        assertEquals("Anne Essai", invitation.organisateur());
        assertThrows(ConflitMetierException.class, () -> externes.entrer(jeton));
        clearInvocations(signaux);
        assertEquals(PhaseInvitation.ATTENTE, externes.demander(jeton).phase());
        verify(signaux).prevenir(Sujet.REUNIONS, anne);
        assertEquals(PhaseInvitation.ATTENTE, phase(jeton));
        verifyNoMoreInteractions(signaux);

        assertEquals(EtatExterne.ATTENTE, comme(anne).lister(maintenant, demain).getFirst().externes().getFirst().etat());
        assertThrows(AccesRefuseException.class, () -> comme(bruno).decider(id, paul.id(), true));
        assertEquals(EtatExterne.ADMIS, comme(anne).decider(id, paul.id(), true).externes().getFirst().etat());

        assertEquals(PhaseInvitation.ADMIS, phase(jeton));
        assertThrows(ConflitMetierException.class, () -> externes.entrer(jeton), "la salle n'est pas ouverte");
        UUID appel = appels.rejoindre(id, true).appelId();
        assertEquals(PhaseInvitation.PRET, phase(jeton));
        assertEquals("jeton", externes.entrer(jeton).jeton());
        verify(visio).jeton(appel, paul.id(), "Paul Client", true);
        verify(visio).jeton(eq(appel), eq(anne), any(), eq(false));

        comme(anne).decider(id, paul.id(), false);
        assertEquals(PhaseInvitation.REFUSE, phase(jeton));
        assertEquals(PhaseInvitation.REFUSE, externes.demander(jeton).phase());
        assertThrows(ConflitMetierException.class, () -> externes.entrer(jeton));
    }

    @Test
    @DisplayName("qui a fermé sa page n'attend plus ; qui revient attend de nouveau")
    void reparti() {
        UUID id = comme(anne).planifier(demande(maintenant.plus(10, ChronoUnit.MINUTES), List.of(), PAUL)).id();
        InviteExterne paul = comme(anne).lister(maintenant, demain).getFirst().externes().getFirst();
        externes.demander(jeton(paul));
        em.flush();
        em.createQuery("UPDATE InviteExterneEntity e SET e.vuLe = :avant WHERE e.reunionId = :id")
                .setParameter("avant", Instant.now().minus(InvitesExternes.ABSENCE).minusSeconds(1))
                .setParameter("id", id).executeUpdate();
        assertEquals(EtatExterne.INVITE, comme(anne).lister(maintenant, demain).getFirst().externes().getFirst().etat());

        clearInvocations(signaux);
        assertEquals(PhaseInvitation.ATTENTE, phase(jeton(paul)));
        verify(signaux).prevenir(Sujet.REUNIONS, anne);
        assertEquals(EtatExterne.ATTENTE, comme(anne).lister(maintenant, demain).getFirst().externes().getFirst().etat());
    }

    @Test
    @DisplayName("le lien meurt avec l'invitation, l'annulation ou la fin ; un horaire changé efface l'accord donné")
    void finDuLien() {
        Reunion r = comme(anne).planifier(demande(maintenant.plus(10, ChronoUnit.MINUTES), List.of(bruno), PAUL, MARIE));
        String marie = jeton(r.externes().getFirst());
        String paul = jeton(r.externes().get(1));
        comme(anne).decider(r.id(), r.externes().getFirst().id(), true);
        envois();

        Reunion sansPaul = comme(anne).modifier(r.id(), demande(demain, List.of(bruno), MARIE));
        assertEquals(marie, jeton(sansPaul.externes().getFirst()), "le lien déjà reçu reste bon");
        assertEquals(EtatExterne.INVITE, sansPaul.externes().getFirst().etat());
        assertThrows(RessourceIntrouvableException.class, () -> phase(paul));
        assertThrows(RessourceIntrouvableException.class, () -> externes.consulter(null));
        List<DispatchNotificationRequest> envois = envois();
        assertEquals(Set.of("paul@client.cm REUNION_ANNULATION", "marie@banque.cm REUNION_MODIFICATION"),
                envois.stream().filter(e -> e.utilisateurId() == null)
                        .map(e -> e.email() + " " + e.typeEvenement()).collect(java.util.stream.Collectors.toSet()));
        assertTrue(envois.stream().filter(e -> "marie@banque.cm".equals(e.email()))
                .noneMatch(e -> e.messageCorps().contains("Indiquez de nouveau")));

        decaler(r.id(), maintenant.minus(90, ChronoUnit.MINUTES));
        assertEquals(PhaseInvitation.A_DEMANDER, phase(marie), "la réunion déborde");
        assertEquals(EtatExterne.ADMIS,
                comme(anne).decider(r.id(), r.externes().getFirst().id(), true).externes().getFirst().etat());
        decaler(r.id(), maintenant.minus(3, ChronoUnit.HOURS));
        assertEquals(PhaseInvitation.TERMINEE, phase(marie));
        assertThrows(ConflitMetierException.class, () -> externes.entrer(marie));

        decaler(r.id(), demain);
        comme(anne).annuler(r.id(), "Reportée");
        assertEquals(PhaseInvitation.ANNULEE, phase(marie));
        assertTrue(envois().stream().anyMatch(e -> "marie@banque.cm".equals(e.email())
                && e.typeEvenement().equals("REUNION_ANNULATION") && !e.messageCorps().contains("/invitation#")));
        assertThrows(ConflitMetierException.class,
                () -> comme(anne).decider(r.id(), r.externes().getFirst().id(), true));
    }

    @Test
    @DisplayName("la salle se ferme quand n'y restent que des invités externes")
    void externesSeuls() {
        Reunion r = comme(anne).planifier(demande(maintenant.plus(10, ChronoUnit.MINUTES), List.of(bruno), PAUL));
        UUID paul = r.externes().getFirst().id();
        UUID appel = appels.rejoindre(r.id(), true).appelId();
        em.flush();
        em.createQuery("UPDATE AppelEntity a SET a.debut = :avant").setParameter("avant", maintenant.minusSeconds(300))
                .executeUpdate();
        em.clear();
        when(visio.ouvertes(any())).thenReturn(Set.of(appel));

        when(visio.presents(appel)).thenReturn(Set.of(paul, anne));
        appels.cloreLesAppelsPerdus();
        assertEquals(1, appels.enCours().size());
        when(visio.presents(appel)).thenReturn(Set.of());
        appels.cloreLesAppelsPerdus();
        assertEquals(1, appels.enCours().size(), "personne encore : le serveur vidéo s'en charge");
        when(visio.presents(appel)).thenReturn(Set.of(paul));
        appels.cloreLesAppelsPerdus();
        assertTrue(appels.enCours().isEmpty());
    }
}

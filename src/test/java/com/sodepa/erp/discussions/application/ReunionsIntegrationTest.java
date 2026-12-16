package com.sodepa.erp.discussions.application;

import com.sodepa.erp.discussions.application.MesReunions.Demande;
import com.sodepa.erp.discussions.application.VuesDiscussions.Invite;
import com.sodepa.erp.discussions.application.VuesDiscussions.Reunion;
import com.sodepa.erp.discussions.infrastructure.DiscussionEntity.Type;
import com.sodepa.erp.discussions.infrastructure.ParticipantEntity.Reponse;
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

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Les réunions planifiées sur un vrai PostgreSQL : qui fait quoi, et qui est prévenu de quoi. */
@Import({MesReunions.class, AnnoncesReunions.class, MesDiscussions.class, MesAppels.class, Enregistrements.class, LectureDiscussions.class,
        InvitesExternes.class, UnitesDesComptesOrganigramme.class, PostesOccupes.class})
class ReunionsIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MesReunions reunions;
    @Autowired
    private MesDiscussions discussions;
    @Autowired
    private MesAppels appels;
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
    private UUID carine;
    private final Instant demain = Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES);

    @BeforeEach
    void preparer() {
        when(utilsService.getCurrentUserData()).thenAnswer(i -> new UserData("u", "Test", connecte.toString(),
                Set.of(), "u@it.sodepa.cm", Set.of(), "s", "j", "iam", Set.of()));
        anne = compte("Anne");
        bruno = compte("Bruno");
        carine = compte("Carine");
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

    private Demande demande(Instant debut, UUID... invites) {
        return new Demande("Budget 2027", "Ordre du jour", debut, debut.plus(1, ChronoUnit.HOURS), List.of(invites),
                List.of());
    }

    /** Ce qui vient d'être annoncé, à qui, et l'effet sur son agenda ; puis on oublie. */
    private Map<UUID, String> annonces() {
        ArgumentCaptor<DispatchNotificationRequest> envois = ArgumentCaptor.forClass(DispatchNotificationRequest.class);
        ArgumentCaptor<String> agendas = ArgumentCaptor.forClass(String.class);
        verify(notifications, atLeast(0)).dispatchMultiChannel(envois.capture(), agendas.capture());
        clearInvocations(notifications);
        return IntStream.range(0, envois.getAllValues().size()).boxed().collect(Collectors.toMap(
                i -> envois.getAllValues().get(i).utilisateurId(), i -> {
                    String agenda = agendas.getAllValues().get(i);
                    return envois.getAllValues().get(i).typeEvenement() + (agenda == null ? ""
                            : agenda.contains("METHOD:CANCEL") ? " -agenda" : " +agenda");
                }));
    }

    @Test
    @DisplayName("planifier invite chacun par l'ERP et par e-mail ; la discussion n'apparaît qu'avec un message")
    void planifier() {
        Reunion r = comme(anne).planifier(demande(demain, bruno, carine));

        assertTrue(r.jOrganise());
        assertEquals("Anne Essai", r.organisateur());
        assertEquals(List.of("Bruno Essai", "Carine Essai"), r.invites().stream().map(Invite::nom).toList());
        ArgumentCaptor<DispatchNotificationRequest> envoi = ArgumentCaptor.forClass(DispatchNotificationRequest.class);
        verify(notifications, times(2)).dispatchMultiChannel(envoi.capture(), any());
        DispatchNotificationRequest recu = envoi.getAllValues().getFirst();
        assertEquals(List.of(CanalNotification.IN_APP, CanalNotification.EMAIL), recu.canaux());
        assertTrue(recu.messageCorps().startsWith("Anne Essai vous invite à une réunion."), recu.messageCorps());
        assertTrue(recu.messageCorps().contains("Ordre du jour"));
        assertTrue(recu.messageCorps().contains("/discussions/reunions?r=" + r.id()));
        assertEquals(Map.of(bruno, "REUNION_INVITATION +agenda", carine, "REUNION_INVITATION +agenda"), annonces());

        Reunion vue = comme(bruno).lister(demain, demain.plusSeconds(60)).getFirst();
        assertFalse(vue.jOrganise());
        assertNull(vue.maReponse());
        assertTrue(comme(bruno).lister(demain.plus(2, ChronoUnit.HOURS), demain.plus(1, ChronoUnit.DAYS)).isEmpty());
        assertTrue(discussions.lister().isEmpty());
        discussions.envoyer(r.id(), "J'apporte les chiffres", null);
        assertEquals(Type.REUNION, discussions.lister().getFirst().type());
        assertEquals("Budget 2027", discussions.lister().getFirst().nom());
        assertThrows(ConflitMetierException.class, () -> discussions.retirer(r.id(), bruno),
                "les invités se choisissent dans la réunion");
    }

    @Test
    @DisplayName("un horaire passé, inversé ou démesuré est refusé, comme une réunion sans invité ou sans sujet")
    void refus() {
        Instant hier = Instant.now().minus(1, ChronoUnit.DAYS);
        Instant plusTard = demain.plusSeconds(600);
        List<UUID> invites = List.of(bruno);
        assertThrows(RequeteInvalideException.class, () -> comme(anne).planifier(demande(hier, bruno)));
        assertThrows(RequeteInvalideException.class, () -> comme(anne).planifier(demande(demain)));
        assertThrows(RequeteInvalideException.class, () -> comme(anne).planifier(demande(demain, anne)));
        assertThrows(RequeteInvalideException.class,
                () -> comme(anne).planifier(new Demande("X", null, demain, demain, invites, null)));
        assertThrows(RequeteInvalideException.class,
                () -> comme(anne).planifier(new Demande("X", null, demain, demain.plus(13, ChronoUnit.HOURS), invites, null)));
        assertThrows(RequeteInvalideException.class,
                () -> comme(anne).planifier(new Demande(" \n ", null, demain, plusTard, invites, null)));
        assertThrows(RequeteInvalideException.class,
                () -> comme(anne).planifier(new Demande("X", null, null, demain, invites, null)));
        assertThrows(RequeteInvalideException.class,
                () -> comme(anne).lister(demain, demain.plus(500, ChronoUnit.DAYS)));
        assertTrue(annonces().isEmpty());
    }

    @Test
    @DisplayName("un invité répond ; son refus est dit à l'organisateur ; un étranger ne voit rien")
    void repondre() {
        UUID id = comme(anne).planifier(demande(demain, bruno)).id();
        annonces();

        assertEquals(Reponse.ACCEPTEE, comme(bruno).repondre(id, Reponse.ACCEPTEE).maReponse());
        assertTrue(annonces().isEmpty());
        comme(bruno).repondre(id, Reponse.REFUSEE);
        assertEquals(Map.of(anne, "REUNION_REFUS"), annonces());
        assertEquals(Reponse.REFUSEE, comme(anne).lister(demain, demain.plusSeconds(60)).getFirst().invites()
                .getFirst().reponse());

        assertThrows(ConflitMetierException.class, () -> comme(anne).repondre(id, Reponse.ACCEPTEE));
        assertThrows(RessourceIntrouvableException.class, () -> comme(carine).repondre(id, Reponse.ACCEPTEE));
        assertTrue(comme(carine).lister(demain, demain.plusSeconds(60)).isEmpty());
        assertThrows(AccesRefuseException.class, () -> comme(bruno).modifier(id, demande(demain, bruno)));
        assertThrows(AccesRefuseException.class, () -> comme(bruno).annuler(id, null));
    }

    @Test
    @DisplayName("ajouter quelqu'un n'annonce rien aux autres ; déplacer redemande une réponse ; retirer l'annonce")
    void modifier() {
        UUID id = comme(anne).planifier(demande(demain, bruno)).id();
        comme(bruno).repondre(id, Reponse.ACCEPTEE);
        annonces();

        comme(anne).modifier(id, demande(demain, bruno, carine));
        assertEquals(Map.of(carine, "REUNION_INVITATION +agenda"), annonces());

        Reunion deplacee = comme(anne).modifier(id, demande(demain.plus(1, ChronoUnit.HOURS), bruno, carine));
        assertEquals(Map.of(bruno, "REUNION_MODIFICATION +agenda", carine, "REUNION_MODIFICATION +agenda"), annonces());
        assertTrue(deplacee.invites().stream().allMatch(i -> i.reponse() == null));

        comme(bruno).repondre(id, Reponse.ACCEPTEE);
        Reunion renommee = comme(anne).modifier(id, new Demande("Budget révisé", "Ordre du jour", deplacee.debut(),
                deplacee.fin(), List.of(bruno), null));
        assertEquals(Map.of(bruno, "REUNION_MODIFICATION +agenda", carine, "REUNION_ANNULATION -agenda"), annonces());
        assertEquals("Budget révisé", renommee.sujet());
        assertEquals(Reponse.ACCEPTEE, renommee.invites().getFirst().reponse(), "l'horaire n'a pas changé");
        assertTrue(comme(carine).lister(demain, demain.plus(1, ChronoUnit.DAYS)).isEmpty());
    }

    @Test
    @DisplayName("annulée, la réunion l'annonce avec son motif, met fin à l'appel et ne s'ouvre plus")
    void annuler() {
        UUID id = comme(anne).planifier(demande(demain, bruno)).id();
        appels.rejoindre(id, true);
        assertEquals(1, appels.enCours().size());
        annonces();

        Reunion annulee = comme(anne).annuler(id, "Salle prise");
        assertNotNull(annulee.annuleeLe());
        assertEquals("Salle prise", annulee.motifAnnulation());
        assertEquals(Map.of(bruno, "REUNION_ANNULATION -agenda"), annonces());
        assertTrue(appels.enCours().isEmpty());
        assertThrows(ConflitMetierException.class, () -> appels.rejoindre(id, true));
        assertThrows(ConflitMetierException.class, () -> comme(anne).annuler(id, null));
        assertThrows(ConflitMetierException.class, () -> comme(bruno).repondre(id, Reponse.ACCEPTEE));
    }

    @Test
    @DisplayName("le rappel part une fois, un quart d'heure avant, sauf à qui a refusé")
    void rappeler() {
        UUID id = comme(anne).planifier(demande(demain, bruno, carine)).id();
        comme(anne).planifier(demande(Instant.now().plus(Duration.ofMinutes(5)), bruno));
        comme(carine).repondre(id, Reponse.REFUSEE);
        clearInvocations(notifications);

        comme(anne).rappeler();
        assertTrue(annonces().isEmpty(), "trop tôt pour l'une ; l'invitation vient de partir pour l'autre");

        em.createQuery("UPDATE ReunionEntity r SET r.debut = :bientot WHERE r.discussionId = :id")
                .setParameter("bientot", Instant.now().plus(Duration.ofMinutes(14))).setParameter("id", id)
                .executeUpdate();
        comme(anne).rappeler();
        assertEquals(Map.of(anne, "REUNION_RAPPEL", bruno, "REUNION_RAPPEL"), annonces());
        comme(anne).rappeler();
        assertTrue(annonces().isEmpty());
    }
}

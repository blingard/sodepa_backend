package com.sodepa.erp.discussions.application;

import com.sodepa.erp.share.UserData;
import com.sodepa.erp.discussions.application.VuesDiscussions.AppelEnCours;
import com.sodepa.erp.discussions.application.VuesDiscussions.Consultation;
import com.sodepa.erp.discussions.application.VuesDiscussions.Detail;
import com.sodepa.erp.discussions.application.VuesDiscussions.Entree;
import com.sodepa.erp.discussions.application.VuesDiscussions.Message;
import com.sodepa.erp.discussions.application.VuesDiscussions.Page;
import com.sodepa.erp.discussions.application.VuesDiscussions.Resume;
import com.sodepa.erp.discussions.infrastructure.DiscussionEntity.Type;
import com.sodepa.erp.discussions.infrastructure.UnitesDesComptesOrganigramme;
import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.organigramme.infrastructure.entities.*;
import com.sodepa.erp.rh.infrastructure.entities.*;
import com.sodepa.erp.share.MinioService;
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
import com.sodepa.erp.utils.Permissions;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Les discussions sur un vrai PostgreSQL : qui voit quoi, les non-lus, et la consultation sur motif. */
@Import({MesDiscussions.class, MesAppels.class, LectureDiscussions.class, ConsultationsSurMotif.class,
        UnitesDesComptesOrganigramme.class, PostesOccupes.class})
class DiscussionsIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private MesDiscussions discussions;
    @Autowired
    private MesAppels appels;
    @Autowired
    private ConsultationsSurMotif consultations;
    @Autowired
    private EntityManager em;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PlatformTransactionManager transactions;
    @MockitoBean
    private MinioService stockage;
    @MockitoBean
    private Visio visio;
    @MockitoBean
    private Enregistrements enregistrements;
    @MockitoBean
    private SignauxTempsReel signaux;
    @MockitoBean
    private UtilsService utilsService;

    private final ThreadLocal<UUID> connecte = new ThreadLocal<>();
    private UUID anne;
    private UUID bruno;
    private UUID carine;

    @BeforeEach
    void preparer() {
        when(utilsService.getCurrentUserData()).thenAnswer(i -> new UserData("u", "Test", connecte.get().toString(),
                Set.of(), "u@it.sodepa.cm", Set.of(), "s", "j", "iam", Set.of()));
    }

    private void personnes() {
        anne = compte("Anne", true);
        bruno = compte("Bruno", true);
        carine = compte("Carine", true);
        em.flush();
    }

    private UUID compte(String prenom, boolean actif) {
        UUID id = UUID.randomUUID();
        em.persist(UtilisateurEntity.builder().id(id).username(prenom + "." + id).nom("Essai").prenom(prenom)
                .email(id + "@it.sodepa.cm").iam(UUID.randomUUID()).actif(actif)
                .natureCompte(NatureCompte.EMPLOYE).build());
        return id;
    }

    private MesDiscussions comme(UUID compte) {
        em.flush();
        em.clear();
        connecte.set(compte);
        return discussions;
    }

    private static List<String> textes(Page page) {
        return page.messages().stream().map(Message::texte).toList();
    }

    @Test
    @DisplayName("une seule discussion par paire, ouverte de l'un ou de l'autre côté, au nom de l'autre")
    void privee() {
        personnes();
        Detail deAnne = comme(anne).ouvrirPrivee(bruno);
        Detail deBruno = comme(bruno).ouvrirPrivee(anne);

        assertEquals(deAnne.id(), deBruno.id());
        assertEquals("Bruno Essai", deAnne.nom());
        assertEquals("Anne Essai", deBruno.nom());
        assertEquals(2, deAnne.participants().size());
        assertThrows(RequeteInvalideException.class, () -> comme(anne).ouvrirPrivee(anne));
        UUID parti = compte("Parti", false);
        assertThrows(RequeteInvalideException.class, () -> comme(anne).ouvrirPrivee(parti));
    }

    @Test
    @DisplayName("qui n'y participe pas ne peut ni lire, ni écrire, ni télécharger")
    void etranger() {
        personnes();
        UUID id = comme(anne).ouvrirPrivee(bruno).id();
        UUID message = comme(anne).envoyer(id, "Entre nous", null).id();

        assertThrows(RessourceIntrouvableException.class, () -> comme(carine).messages(id, null, 50));
        assertThrows(RessourceIntrouvableException.class, () -> comme(carine).detail(id));
        assertThrows(RessourceIntrouvableException.class, () -> comme(carine).envoyer(id, "Coucou", null));
        assertThrows(RessourceIntrouvableException.class, () -> comme(carine).supprimer(id, message));
        assertThrows(RessourceIntrouvableException.class, () -> comme(carine).fichier(id, UUID.randomUUID()));
        assertTrue(comme(carine).lister().isEmpty());
    }

    @Test
    @DisplayName("les non-lus comptent les messages des autres, jusqu'à leur lecture")
    void nonLus() {
        personnes();
        UUID id = comme(anne).ouvrirPrivee(bruno).id();
        comme(anne).envoyer(id, "Un", null);
        Message dernier = comme(anne).envoyer(id, "Deux", null);

        assertEquals(0, comme(anne).nonLus());
        assertEquals(2, comme(bruno).nonLus());
        Resume vue = comme(bruno).lister().getFirst();
        assertEquals(2, vue.nonLus());
        assertEquals("Deux", vue.dernier().texte());
        assertFalse(vue.dernier().deMoi());

        comme(bruno).marquerLu(id, dernier.numero());
        assertEquals(0, comme(bruno).nonLus());
        comme(bruno).marquerLu(id, 1);
        assertEquals(0, comme(bruno).nonLus(), "la lecture ne revient pas en arrière");
        verify(signaux, times(2)).prevenir(Sujet.DISCUSSIONS, anne);
    }

    @Test
    @DisplayName("les messages se lisent par pages, du plus ancien au plus récent")
    void pages() {
        personnes();
        UUID id = comme(anne).ouvrirPrivee(bruno).id();
        for (int i = 1; i <= 5; i++) {
            comme(anne).envoyer(id, "m" + i, null);
        }
        Page recente = comme(bruno).messages(id, null, 2);
        assertEquals(List.of("m4", "m5"), textes(recente));
        assertTrue(recente.encore());
        Page debut = comme(bruno).messages(id, 4L, 10);
        assertEquals(List.of("m1", "m2", "m3"), textes(debut));
        assertFalse(debut.encore());
    }

    @Test
    @DisplayName("seul l'auteur modifie ou supprime ; supprimé, le message perd son texte et ses fichiers")
    void modifierEtSupprimer() {
        personnes();
        UUID id = comme(anne).ouvrirPrivee(bruno).id();
        Message envoye = comme(anne).envoyer(id, "Voici la note", List.of(new MockMultipartFile("fichiers",
                "C:\\docs\\note.txt", "text/html", "contenu".getBytes(StandardCharsets.UTF_8))));
        assertEquals("note.txt", envoye.fichiers().getFirst().nom());
        assertEquals("text/plain; charset=UTF-8", envoye.fichiers().getFirst().type(), "le type vient du contenu");

        assertThrows(AccesRefuseException.class, () -> comme(bruno).modifier(id, envoye.id(), "Autre"));
        assertThrows(AccesRefuseException.class, () -> comme(bruno).supprimer(id, envoye.id()));
        assertNotNull(comme(anne).modifier(id, envoye.id(), "Voici la bonne note").modifieLe());

        comme(anne).supprimer(id, envoye.id());
        Message vu = comme(bruno).messages(id, null, 50).messages().getFirst();
        assertTrue(vu.supprime());
        assertNull(vu.texte());
        assertTrue(vu.fichiers().isEmpty());
        assertEquals(0, comme(bruno).nonLus());
        assertThrows(ConflitMetierException.class, () -> comme(anne).modifier(id, envoye.id(), "Encore"));
    }

    @Test
    @DisplayName("un message vide, trop long ou un fichier déguisé est refusé avant tout dépôt")
    void refus() {
        personnes();
        UUID id = comme(anne).ouvrirPrivee(bruno).id();
        assertThrows(RequeteInvalideException.class, () -> comme(anne).envoyer(id, "  ", null));
        assertThrows(RequeteInvalideException.class,
                () -> comme(anne).envoyer(id, "x".repeat(MesDiscussions.TEXTE_MAX + 1), null));
        assertThrows(RequeteInvalideException.class, () -> comme(anne).envoyer(id, null, List.of(
                new MockMultipartFile("fichiers", "photo.png", "image/png", "MZ…".getBytes(StandardCharsets.UTF_8)))));
        verify(stockage, never()).uploadFile(any(), any());
    }

    @Test
    @DisplayName("un long texte s'abrège dans la liste sans couper un emoji en deux")
    void apercu() {
        personnes();
        UUID id = comme(anne).ouvrirPrivee(bruno).id();
        comme(anne).envoyer(id, "a".repeat(119) + "😀 suite", null);
        String texte = comme(bruno).lister().getFirst().dernier().texte();
        assertEquals("a".repeat(119) + "…", texte);
    }

    @Test
    @DisplayName("groupe : seul un gestionnaire change les participants ; un nouveau venu ne voit que la suite")
    void groupe() {
        personnes();
        UUID id = comme(anne).creerGroupe(" Budget 2027 ", List.of(bruno, anne)).id();
        comme(anne).envoyer(id, "Avant Carine", null);

        assertThrows(AccesRefuseException.class, () -> comme(bruno).ajouter(id, List.of(carine)));
        assertThrows(AccesRefuseException.class, () -> comme(bruno).renommer(id, "Autre"));
        assertThrows(AccesRefuseException.class, () -> comme(bruno).retirer(id, anne));
        assertEquals(3, comme(anne).ajouter(id, List.of(carine, bruno)).participants().size());

        assertTrue(comme(carine).messages(id, null, 50).messages().isEmpty());
        assertNull(comme(carine).lister().getFirst().dernier(), "l'aperçu ne révèle pas un message d'avant");
        assertEquals(0, comme(carine).nonLus());
        comme(bruno).envoyer(id, "Après Carine", null);
        assertEquals(List.of("Après Carine"), textes(comme(carine).messages(id, null, 50)));
        assertEquals(1, comme(carine).nonLus());
        assertEquals("Budget 2027", comme(carine).detail(id).nom());
    }

    @Test
    @DisplayName("groupe : quand le dernier gestionnaire part, le plus ancien prend sa suite")
    void quitter() {
        personnes();
        UUID id = comme(anne).creerGroupe("Budget", List.of(bruno)).id();
        comme(anne).ajouter(id, List.of(carine));
        comme(anne).retirer(id, anne);

        assertThrows(RessourceIntrouvableException.class, () -> comme(anne).detail(id));
        assertTrue(comme(bruno).detail(id).gestionnaire());
        assertFalse(comme(carine).detail(id).gestionnaire());

        UUID privee = comme(anne).ouvrirPrivee(bruno).id();
        assertThrows(ConflitMetierException.class, () -> comme(anne).retirer(privee, anne));
    }

    @Test
    @DisplayName("canal d'unité : ses membres sont les occupants des postes de l'unité, et changent avec eux")
    void canalDUnite() {
        personnes();
        UUID unite = UUID.randomUUID();
        em.persist(UniteOrganisationnelleEntity.builder().id(unite).code("IT_" + unite).intitule("Direction financière")
                .typeUnite(TypeUniteOrganisationnelle.DIRECTION).materializedPath("/IT")
                .dateCreation(LocalDate.of(2000, 1, 1)).build());
        AffectationPosteEntity deAnne = affecter(anne, unite);
        affecter(bruno, unite);

        Resume canal = comme(anne).lister().getFirst();
        assertEquals(unite, canal.id());
        assertEquals(Type.UNITE, canal.type());
        assertEquals("Direction financière", canal.nom());
        assertEquals(2, comme(anne).detail(unite).participants().size());
        assertTrue(comme(anne).messages(unite, null, 50).messages().isEmpty());
        assertThrows(RessourceIntrouvableException.class, () -> comme(carine).envoyer(unite, "Bonjour", null));

        comme(anne).envoyer(unite, "Bonjour à tous", null);
        assertEquals(1, comme(bruno).nonLus());

        // Carine arrive : elle lit l'historique sans qu'il compte comme non lu. Anne part : elle n'y accède plus.
        affecter(carine, unite);
        assertEquals(List.of("Bonjour à tous"), textes(comme(carine).messages(unite, null, 50)));
        assertEquals(0, comme(carine).nonLus());
        em.createQuery("UPDATE AffectationPosteEntity a SET a.dateFin = :hier WHERE a.id = :id")
                .setParameter("hier", LocalDate.now().minusDays(2)).setParameter("id", deAnne.getId()).executeUpdate();
        assertThrows(RessourceIntrouvableException.class, () -> comme(anne).messages(unite, null, 50));
        assertTrue(comme(anne).lister().isEmpty());

        comme(bruno).envoyer(unite, "Bienvenue", null);
        assertEquals(1, comme(carine).nonLus());
        assertEquals(0, comme(anne).nonLus());
    }

    private AffectationPosteEntity affecter(UUID compte, UUID unite) {
        UUID id = UUID.randomUUID();
        PosteEntity poste = PosteEntity.builder().id(id).codePoste("IT_" + id).intitule("Poste")
                .uniteOrganisationnelle(em.find(UniteOrganisationnelleEntity.class, unite))
                .categorieConvention(CategorieConvention.CADRE_DIRIGEANT).build();
        em.persist(poste);
        EmployeEntity employe = EmployeEntity.builder().id(id).matricule("IT-" + id.toString().substring(0, 8))
                .nom("Essai").prenom("Essai").sexe(Sexe.M).dateNaissance(LocalDate.of(1990, 1, 1))
                .situationMatrimoniale(SituationMatrimoniale.CELIBATAIRE).nombreEnfantsACharge(0)
                .typeContrat(TypeContrat.CDI).dateEmbauche(LocalDate.of(2026, 1, 1))
                .statutActivite(StatutActivite.EN_FONCTION)
                .utilisateur(em.find(UtilisateurEntity.class, compte)).build();
        em.persist(employe);
        AffectationPosteEntity affectation = AffectationPosteEntity.builder().id(id).employe(employe).poste(poste)
                .typeAffectation(TypeAffectation.TITULAIRE).dateDebut(LocalDate.of(2026, 1, 1))
                .statut(StatutAffectation.ACTIF).build();
        em.persist(affectation);
        return affectation;
    }

    // ---- Appels -----------------------------------------------------------------------------------------------

    private MesAppels appelsDe(UUID compte) {
        comme(compte);
        return appels;
    }

    /** Le serveur vidéo annonce ; la signature est vérifiée ailleurs (VisioLiveKitTest). */
    private void annonce(Visio.TypeAnnonce type, UUID salle, UUID compte) {
        em.flush();
        em.clear();
        when(visio.lire(any(), any())).thenReturn(Optional.of(new Visio.Annonce(type, salle, compte)));
        appels.annonce(new byte[0], "signature");
    }

    @Test
    @DisplayName("appel à deux : un seul par discussion, il sonne chez l'autre, et finit quand l'un raccroche")
    void appelPrive() {
        personnes();
        UUID id = comme(anne).ouvrirPrivee(bruno).id();
        when(visio.jeton(any(), any(), any(), anyBoolean())).thenReturn("jeton");
        Entree deAnne = appelsDe(anne).rejoindre(id, true);
        when(visio.ouvertes(any())).thenReturn(Set.of(deAnne.appelId()));

        assertEquals("Bruno Essai", deAnne.discussion());
        verify(visio).ouvrirSalle(deAnne.appelId());
        verify(signaux).prevenir(Sujet.APPELS, bruno);
        AppelEnCours sonne = appelsDe(bruno).enCours().getFirst();
        assertEquals("Anne Essai", sonne.lancePar());
        assertFalse(sonne.deMoi());
        assertTrue(appelsDe(carine).enCours().isEmpty());
        assertThrows(RessourceIntrouvableException.class, () -> appelsDe(carine).rejoindre(id, true));

        assertEquals(deAnne.appelId(), appelsDe(bruno).rejoindre(id, false).appelId());
        verify(visio, times(1)).ouvrirSalle(any());
        annonce(Visio.TypeAnnonce.ARRIVEE, deAnne.appelId(), anne);
        assertFalse(trace(anne, id).repondu(), "l'arrivée de qui appelle n'est pas une réponse");
        annonce(Visio.TypeAnnonce.ARRIVEE, deAnne.appelId(), bruno);
        assertTrue(trace(anne, id).enCours());
        annonce(Visio.TypeAnnonce.DEPART, deAnne.appelId(), bruno);

        VuesDiscussions.Appel fini = trace(anne, id);
        assertFalse(fini.enCours());
        assertTrue(fini.repondu());
        assertNotNull(fini.dureeSecondes());
        assertTrue(appelsDe(bruno).enCours().isEmpty());
        assertTrue(comme(bruno).lister().getFirst().dernier().appel());
        UUID message = comme(anne).messages(id, null, 1).messages().getFirst().id();
        assertThrows(ConflitMetierException.class, () -> comme(anne).supprimer(id, message));
    }

    private VuesDiscussions.Appel trace(UUID compte, UUID discussion) {
        return comme(compte).messages(discussion, null, 1).messages().getFirst().appel();
    }

    @Test
    @DisplayName("refuser un appel à deux y met fin ; dans un groupe, il continue")
    void refuserUnAppel() {
        personnes();
        UUID privee = comme(anne).ouvrirPrivee(bruno).id();
        appelsDe(anne).rejoindre(privee, false);
        appelsDe(bruno).refuser(privee);
        assertTrue(appelsDe(anne).enCours().isEmpty());
        assertFalse(trace(anne, privee).repondu());

        UUID groupe = comme(anne).creerGroupe("Budget", List.of(bruno, carine)).id();
        UUID appel = appelsDe(anne).rejoindre(groupe, false).appelId();
        appelsDe(bruno).refuser(groupe);
        annonce(Visio.TypeAnnonce.DEPART, appel, carine);
        assertEquals(1, appelsDe(bruno).enCours().size());
        annonce(Visio.TypeAnnonce.SALLE_FERMEE, appel, null);
        assertTrue(appelsDe(bruno).enCours().isEmpty());
    }

    @Test
    @DisplayName("une salle disparue sans annonce ne bloque pas la discussion")
    void salleDisparue() {
        personnes();
        UUID id = comme(anne).ouvrirPrivee(bruno).id();
        UUID perdu = appelsDe(anne).rejoindre(id, false).appelId();
        when(visio.ouvertes(any())).thenReturn(Set.of());
        assertNotEquals(perdu, appelsDe(anne).rejoindre(id, false).appelId());

        em.flush();
        jdbc.update("update discussions_appels set debut = now() - interval '2 minutes' where fin is null");
        em.clear();
        appels.cloreLesAppelsPerdus();
        assertTrue(appelsDe(anne).enCours().isEmpty());
    }

    // ---- Consultation sur motif -------------------------------------------------------------------------------

    @Test
    @DisplayName("sans la permission, rien ne s'ouvre ; avec elle, il faut un motif, qui se garde")
    void consultation() {
        personnes();
        UUID id = comme(anne).creerGroupe("Budget", List.of(bruno)).id();
        comme(bruno).envoyer(id, "Un message", null);
        comme(bruno).retirer(id, bruno);

        comme(carine);
        doThrow(new AccesRefuseException("non")).when(utilsService).hasPermission(Permissions.DISCUSSIONS_CONSULTER);
        assertThrows(AccesRefuseException.class, () -> consultations.discussionsDe(bruno));
        assertThrows(AccesRefuseException.class, () -> consultations.ouvrir(id, "Enquête interne 12"));
        assertThrows(AccesRefuseException.class, () -> consultations.journal());
        assertThrows(AccesRefuseException.class, () -> consultations.messages(UUID.randomUUID(), null, 50));

        doNothing().when(utilsService).hasPermission(Permissions.DISCUSSIONS_CONSULTER);
        assertEquals(List.of(id), consultations.discussionsDe(bruno).stream()
                .map(VuesDiscussions.DiscussionConsultable::id).toList(), "quitter un groupe n'efface pas la trace");
        assertThrows(RequeteInvalideException.class, () -> consultations.ouvrir(id, "  voir   "));
        Consultation ouverte = consultations.ouvrir(id, "Enquête interne 12");
        assertEquals(List.of("Un message"), textes(consultations.messages(ouverte.id(), null, 50)));
        Consultation tracee = consultations.journal().getFirst();
        assertEquals("Enquête interne 12", tracee.motif());
        assertEquals("Carine Essai", tracee.consultePar());
        assertEquals("Budget", tracee.discussion());

        comme(anne);
        assertThrows(RessourceIntrouvableException.class, () -> consultations.messages(ouverte.id(), null, 50),
                "une consultation ne sert qu'à qui l'a ouverte");
        comme(carine);
        jdbc.update("update discussions_consultations set expire_le = now() - interval '1 minute' where id = ?",
                ouverte.id());
        em.clear();
        assertThrows(AccesRefuseException.class, () -> consultations.messages(ouverte.id(), null, 50));
    }

    // ---- Envois simultanés --------------------------------------------------------------------------------------

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @DisplayName("des envois simultanés reçoivent chacun leur numéro, sans trou ni doublon")
    void envoisSimultanes() throws Exception {
        TransactionTemplate tx = new TransactionTemplate(transactions);
        tx.executeWithoutResult(s -> personnes());
        UUID id = null;
        try (var fils = Executors.newFixedThreadPool(8)) {
            connecte.set(anne);
            id = discussions.ouvrirPrivee(bruno).id();
            UUID discussion = id;
            List<Callable<Long>> envois = new ArrayList<>();
            for (int i = 0; i < 24; i++) {
                UUID auteur = i % 2 == 0 ? anne : bruno;
                envois.add(() -> {
                    connecte.set(auteur);
                    return discussions.envoyer(discussion, "Bonjour", null).numero();
                });
            }
            List<Long> numeros = new ArrayList<>();
            for (Future<Long> f : fils.invokeAll(envois)) {
                numeros.add(f.get());
            }
            assertEquals(LongStream.rangeClosed(1, 24).boxed().toList(), numeros.stream().sorted().toList());
            verify(signaux, atLeast(24)).prevenir(eq(Sujet.DISCUSSIONS), eq(anne));
        } finally {
            jdbc.update("delete from discussions where id = ?", id);
            jdbc.update("delete from utilisateurs where id in (?, ?, ?)", anne, bruno, carine);
        }
    }
}

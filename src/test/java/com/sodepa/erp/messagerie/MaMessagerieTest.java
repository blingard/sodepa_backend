package com.sodepa.erp.messagerie;

import com.icegreen.greenmail.configuration.GreenMailConfiguration;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.user.GreenMailUser;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetup;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.sodepa.erp.messagerie.application.ChiffrementSecrets;
import com.sodepa.erp.messagerie.application.ConnexionBoite;
import com.sodepa.erp.messagerie.application.MesDossiers;
import com.sodepa.erp.messagerie.application.MaMessagerie;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.messagerie.application.LectureMime;
import com.sodepa.erp.messagerie.config.MessagerieProperties;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieEntity;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieRepository;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.share.erreurs.ServiceIndisponibleException;
import jakarta.activation.DataHandler;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import jakarta.mail.util.ByteArrayDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Collection;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Lecture et envoi contre un vrai serveur IMAP/SMTP, en mémoire, sur des ports
 * libres : le serveur de mail local peut tourner pendant les tests.
 */
class MaMessagerieTest {

    private static final String AWA = "awa.ngo@sodepa.cm";
    private static final String PAUL = "paul.mbia@sodepa.cm";
    private static final String MDP_AWA = "Ms7-mot-de-passe-awa";
    private static final String SECRETARIAT = "secretariat.dg@sodepa.cm";
    private static final String MDP_SECRETARIAT = "Ms7-mot-de-passe-secretariat";

    @RegisterExtension
    static final GreenMailExtension SERVEUR = new GreenMailExtension(ServerSetup.dynamicPort(ServerSetupTest.SMTP_IMAP))
            .withConfiguration(GreenMailConfiguration.aConfig().withUser(AWA, AWA, MDP_AWA)
                    .withUser(PAUL, PAUL, "Ms7-mot-de-passe-paul")
                    .withUser(SECRETARIAT, SECRETARIAT, MDP_SECRETARIAT));

    private final UUID awaId = UUID.randomUUID();
    private final BoiteMessagerieRepository boites = mock(BoiteMessagerieRepository.class);
    private final UtilsService utilsService = mock(UtilsService.class);
    private final MessagerieProperties proprietes = new MessagerieProperties();
    private ChiffrementSecrets chiffrement;
    private MaMessagerie messagerie;
    private MesDossiers dossiers;
    private BoiteMessagerieEntity boiteAwa;
    private BoiteMessagerieEntity boiteSecretariat;
    private final UUID posteSecretaire = UUID.randomUUID();
    /** Postes occupés aujourd'hui, par compte : ce que l'organigramme répondrait. */
    private final Map<UUID, Set<UUID>> affectations = new HashMap<>();

    @BeforeEach
    void preparer() {
        byte[] cle = new byte[32];
        new SecureRandom().nextBytes(cle);
        proprietes.setCle(Base64.getEncoder().encodeToString(cle));
        proprietes.getImap().setHote("127.0.0.1");
        proprietes.getImap().setPort(SERVEUR.getImap().getPort());
        proprietes.getSmtp().setHote("127.0.0.1");
        proprietes.getSmtp().setPort(SERVEUR.getSmtp().getPort());
        chiffrement = new ChiffrementSecrets(proprietes);

        boiteAwa = new BoiteMessagerieEntity();
        boiteAwa.setId(UUID.randomUUID());
        boiteAwa.setAdresse(AWA);
        boiteAwa.setNomAffiche("Awa Ngo");
        boiteAwa.setUtilisateurId(awaId);
        boiteAwa.setType(BoiteMessagerieEntity.Type.PERSONNELLE);
        boiteAwa.setStatut(BoiteMessagerieEntity.Statut.ACTIVE);
        boiteAwa.setSecretChiffre(chiffrement.chiffrer(MDP_AWA));
        when(boites.findByUtilisateurId(any())).thenReturn(Optional.empty());
        when(boites.findByUtilisateurId(awaId)).thenReturn(Optional.of(boiteAwa));
        when(boites.findById(boiteAwa.getId())).thenReturn(Optional.of(boiteAwa));

        boiteSecretariat = new BoiteMessagerieEntity();
        boiteSecretariat.setId(UUID.randomUUID());
        boiteSecretariat.setAdresse(SECRETARIAT);
        boiteSecretariat.setNomAffiche("Secrétariat DG");
        boiteSecretariat.setType(BoiteMessagerieEntity.Type.PARTAGEE);
        boiteSecretariat.setPostes(new HashSet<>(Set.of(posteSecretaire)));
        boiteSecretariat.setStatut(BoiteMessagerieEntity.Statut.ACTIVE);
        boiteSecretariat.setSecretChiffre(chiffrement.chiffrer(MDP_SECRETARIAT));
        when(boites.findById(boiteSecretariat.getId())).thenReturn(Optional.of(boiteSecretariat));
        when(boites.findPartageesDesPostes(any())).thenAnswer(appel -> {
            Collection<?> postes = appel.getArgument(0);
            return postes.contains(posteSecretaire) ? List.of(boiteSecretariat) : List.of();
        });
        connecter(awaId);

        ConnexionBoite connexion = new ConnexionBoite(boites, chiffrement, proprietes, utilsService,
                compte -> affectations.getOrDefault(compte, Set.of()));
        messagerie = new MaMessagerie(connexion, proprietes);
        dossiers = new MesDossiers(connexion);
    }

    private void connecter(UUID id) {
        when(utilsService.getCurrentUserData()).thenReturn(UserData.builder().userId(id.toString())
                .username("u").build());
    }

    @Test
    @DisplayName("le compteur donne les non-lus de ma boîte de réception")
    void compteur() {
        GreenMailUtil.sendTextEmail(AWA, PAUL, "Réunion", "À 10 h.", SERVEUR.getSmtp().getServerSetup());
        GreenMailUtil.sendTextEmail(AWA, PAUL, "Budget", "Voir pièce.", SERVEUR.getSmtp().getServerSetup());

        MaMessagerie.Resume resume = messagerie.resume();
        assertTrue(resume.disponible());
        assertEquals(AWA, resume.adresse());
        assertEquals(2, resume.nonLus());
    }

    @Test
    @DisplayName("la liste va du plus récent au plus ancien ; lire un message le marque lu et nettoie son HTML")
    void lireUnMessage() throws Exception {
        GreenMailUtil.sendTextEmail(AWA, PAUL, "Premier", "un", SERVEUR.getSmtp().getServerSetup());
        livrer(messageHtml());

        MaMessagerie.Page page = messagerie.messages(null, MaMessagerie.RECEPTION, 0, 30);
        assertEquals(2, page.total());
        MaMessagerie.Apercu recent = page.messages().getFirst();
        assertEquals("Facture de décembre", recent.objet());
        assertEquals(PAUL, recent.de().getFirst().adresse());
        assertFalse(recent.lu());
        assertTrue(recent.piecesJointes());
        assertEquals("Premier", page.messages().get(1).objet());

        MaMessagerie.Detail detail = messagerie.message(null, MaMessagerie.RECEPTION, recent.uid(), false);
        assertTrue(detail.html().contains("<b>12 000 FCFA</b>"), detail.html());
        assertFalse(detail.html().contains("script"), detail.html());
        assertFalse(detail.html().contains("suivi.example"), detail.html());
        assertEquals(1, detail.imagesBloquees());
        assertEquals("Montant : 12 000 FCFA", detail.texte());
        assertEquals(1, detail.piecesJointes().size());
        assertEquals("facture-décembre.pdf", detail.piecesJointes().getFirst().nom());
        assertEquals(1, messagerie.resume().nonLus());

        messagerie.marquerLu(null, MaMessagerie.RECEPTION, recent.uid(), false);
        assertEquals(2, messagerie.resume().nonLus());
        assertThrows(RessourceIntrouvableException.class,
                () -> messagerie.message(null, MaMessagerie.RECEPTION, 9_999, false));
    }

    @Test
    @DisplayName("une réponse part de ma boîte, garde le fil, une copie dans mes envoyés et marque l'original")
    void repondre() throws Exception {
        GreenMailUtil.sendTextEmail(AWA, PAUL, "Congés", "Vous partez quand ?", SERVEUR.getSmtp().getServerSetup());
        long uid = messagerie.messages(null, MaMessagerie.RECEPTION, 0, 30).messages().getFirst().uid();

        MaMessagerie.Envoye envoye = messagerie.envoyer(null, new MaMessagerie.Envoi(List.of(PAUL), List.of(),
                "Re: Congés", "Le 20 décembre.", new MaMessagerie.ReponseA(MaMessagerie.RECEPTION, uid)));
        assertNotNull(envoye.messageId());

        MimeMessage recu = boiteDe(PAUL).getFirst();
        assertEquals("Re: Congés", recu.getSubject());
        assertEquals("Awa Ngo", ((InternetAddress) recu.getFrom()[0]).getPersonal());
        assertEquals(AWA, ((InternetAddress) recu.getFrom()[0]).getAddress());
        assertNotNull(recu.getHeader("In-Reply-To"));

        MaMessagerie.Page envoyes = messagerie.messages(null, MaMessagerie.ENVOYES, 0, 30);
        assertEquals(1, envoyes.total());
        assertTrue(envoyes.messages().getFirst().lu());
        assertTrue(messagerie.messages(null, MaMessagerie.RECEPTION, 0, 30).messages().getFirst().repondu());
    }

    @Test
    @DisplayName("sans boîte, le compteur le dit et la lecture est refusée")
    void sansBoite() {
        connecter(UUID.randomUUID());
        MaMessagerie.Resume resume = messagerie.resume();
        assertFalse(resume.disponible());
        assertNull(resume.adresse());
        assertThrows(RessourceIntrouvableException.class, () -> messagerie.messages(null, MaMessagerie.RECEPTION, 0, 30));
    }

    @Test
    @DisplayName("un destinataire invalide ou absent est refusé avant tout envoi")
    void destinataires() {
        RequeteInvalideException invalide = assertThrows(RequeteInvalideException.class, () -> messagerie.envoyer(null, 
                new MaMessagerie.Envoi(List.of("pas une adresse"), List.of(), "x", "y", null)));
        assertEquals("ADRESSE_INVALIDE", invalide.getCode());
        RequeteInvalideException absent = assertThrows(RequeteInvalideException.class, () -> messagerie.envoyer(null, 
                new MaMessagerie.Envoi(List.of(), List.of(PAUL), "x", "y", null)));
        assertEquals("DESTINATAIRE_REQUIS", absent.getCode());
        assertEquals(0, SERVEUR.getReceivedMessages().length);
    }

    @Test
    @DisplayName("un mot de passe refusé par le serveur ne laisse rien fuir")
    void motDePasseRefuse() {
        boiteAwa.setSecretChiffre(chiffrement.chiffrer("faux"));
        ServiceIndisponibleException e = assertThrows(ServiceIndisponibleException.class,
                () -> messagerie.messages(null, MaMessagerie.RECEPTION, 0, 30));
        assertEquals("MESSAGERIE_ACCES_REFUSE", e.getCode());
        assertFalse(e.getMessage().contains("faux"));
    }

    // ---- Étape 3 : dossiers, corbeille, recherche, pièces ---------------------------------------------------

    @Test
    @DisplayName("mes dossiers : créer, ranger, renommer ; supprimer envoie ses messages à la corbeille")
    void dossiers() {
        GreenMailUtil.sendTextEmail(AWA, PAUL, "Projet Bétail", "Plan 2027", SERVEUR.getSmtp().getServerSetup());
        long uid = messagerie.messages(null, MaMessagerie.RECEPTION, 0, 30).messages().getFirst().uid();

        MesDossiers.Dossier projets = dossiers.creer(null, "Projets");
        assertEquals("Projets", projets.id());
        assertEquals("DOSSIER_EXISTANT",
                assertThrows(ConflitMetierException.class, () -> dossiers.creer(null, " Projets ")).getCode());
        assertEquals("NOM_DOSSIER_INVALIDE",
                assertThrows(RequeteInvalideException.class, () -> dossiers.creer(null, "a/b")).getCode());
        assertEquals("DOSSIER_EXISTANT",
                assertThrows(ConflitMetierException.class, () -> dossiers.creer(null, "Trash")).getCode());

        messagerie.deplacer(null, new MaMessagerie.Selection(MaMessagerie.RECEPTION, List.of(uid)), "Projets");
        assertEquals(0, messagerie.messages(null, MaMessagerie.RECEPTION, 0, 30).total());
        assertEquals(1, messagerie.messages(null, "Projets", 0, 30).total());

        List<MesDossiers.Dossier> liste = dossiers.lister(null);
        assertEquals("RECEPTION", liste.getFirst().id());
        MesDossiers.Dossier range = liste.stream().filter(d -> d.id().equals("Projets")).findFirst().orElseThrow();
        assertEquals(1, range.total());
        assertEquals(1, range.nonLus());

        assertEquals("Archives 2026", dossiers.renommer(null, "Projets", "Archives 2026").id());
        assertEquals("DOSSIER_PROTEGE", assertThrows(RequeteInvalideException.class,
                () -> dossiers.renommer(null, "RECEPTION", "Autre")).getCode());

        // GreenMail plante s'il supprime un dossier déjà ouvert par une session : la suppression
        // d'un dossier rempli (ses messages passent à la corbeille) est vérifiée sur Dovecot.
        dossiers.creer(null, "Brouillon de projet");
        dossiers.supprimer(null, "Brouillon de projet");
        assertTrue(dossiers.lister(null).stream().noneMatch(d -> d.nom().equals("Brouillon de projet")));
        assertThrows(RessourceIntrouvableException.class, () -> dossiers.supprimer(null, "Brouillon de projet"));
        assertEquals("DOSSIER_PROTEGE", assertThrows(RequeteInvalideException.class,
                () -> dossiers.supprimer(null, "CORBEILLE")).getCode());
    }

    @Test
    @DisplayName("supprimer met à la corbeille ; depuis la corbeille, le message est effacé pour de bon")
    void corbeille() {
        GreenMailUtil.sendTextEmail(AWA, PAUL, "À jeter", "x", SERVEUR.getSmtp().getServerSetup());
        GreenMailUtil.sendTextEmail(AWA, PAUL, "À garder", "y", SERVEUR.getSmtp().getServerSetup());
        MaMessagerie.Apercu jeter = messagerie.messages(null, MaMessagerie.RECEPTION, 0, 30).messages().stream()
                .filter(m -> m.objet().equals("À jeter")).findFirst().orElseThrow();

        messagerie.supprimer(null, new MaMessagerie.Selection(MaMessagerie.RECEPTION, List.of(jeter.uid())));
        assertEquals(1, messagerie.messages(null, MaMessagerie.RECEPTION, 0, 30).total());
        MaMessagerie.Page corbeille = messagerie.messages(null, "CORBEILLE", 0, 30);
        assertEquals("À jeter", corbeille.messages().getFirst().objet());
        assertEquals("CORBEILLE", corbeille.dossier());

        messagerie.supprimer(null, new MaMessagerie.Selection("CORBEILLE", List.of(corbeille.messages().getFirst().uid())));
        assertEquals(0, messagerie.messages(null, "CORBEILLE", 0, 30).total());
        assertEquals("SELECTION_VIDE", assertThrows(RequeteInvalideException.class,
                () -> messagerie.supprimer(null, new MaMessagerie.Selection(MaMessagerie.RECEPTION, List.of()))).getCode());
    }

    @Test
    @DisplayName("la recherche trouve par objet, corps ou expéditeur, dans tous mes dossiers sauf la corbeille")
    void recherche() {
        GreenMailUtil.sendTextEmail(AWA, PAUL, "Vaccination du cheptel", "Prévoir 40 doses.",
                SERVEUR.getSmtp().getServerSetup());
        GreenMailUtil.sendTextEmail(AWA, PAUL, "Réunion", "Ordre du jour : budget.", SERVEUR.getSmtp().getServerSetup());
        GreenMailUtil.sendTextEmail(AWA, PAUL, "Vieux", "cheptel ancien", SERVEUR.getSmtp().getServerSetup());
        dossiers.creer(null, "Élevage");
        long vacc = messagerie.messages(null, MaMessagerie.RECEPTION, 0, 30).messages().stream()
                .filter(m -> m.objet().startsWith("Vaccination")).findFirst().orElseThrow().uid();
        long vieux = messagerie.messages(null, MaMessagerie.RECEPTION, 0, 30).messages().stream()
                .filter(m -> m.objet().equals("Vieux")).findFirst().orElseThrow().uid();
        messagerie.deplacer(null, new MaMessagerie.Selection(MaMessagerie.RECEPTION, List.of(vacc)), "Élevage");
        messagerie.supprimer(null, new MaMessagerie.Selection(MaMessagerie.RECEPTION, List.of(vieux)));

        List<MaMessagerie.Apercu> parObjet = messagerie.rechercher(null, "CHEPTEL", null);
        assertEquals(1, parObjet.size(), "la corbeille n'est pas fouillée");
        assertEquals("Élevage", parObjet.getFirst().dossier());
        assertEquals("Réunion", messagerie.rechercher(null, "budget", null).getFirst().objet());
        // GreenMail compare l'expéditeur à l'adresse entière ; Dovecot accepte aussi un morceau.
        assertEquals(2, messagerie.rechercher(null, PAUL, null).size(), "deux hors corbeille");
        assertEquals(1, messagerie.rechercher(null, "cheptel", "CORBEILLE").size());
        assertEquals("RECHERCHE_INVALIDE",
                assertThrows(RequeteInvalideException.class, () -> messagerie.rechercher(null, "x", null)).getCode());
    }

    @Test
    @DisplayName("une pièce jointe se télécharge par son numéro, avec son nom et son contenu")
    void telechargerUnePiece() throws Exception {
        livrer(messageHtml());
        long uid = messagerie.messages(null, MaMessagerie.RECEPTION, 0, 30).messages().getFirst().uid();
        LectureMime.PieceJointe decrite = messagerie.message(null, MaMessagerie.RECEPTION, uid, false).piecesJointes()
                .getFirst();

        LectureMime.Fichier fichier = messagerie.piece(null, MaMessagerie.RECEPTION, uid, decrite.index());
        assertEquals("facture-décembre.pdf", fichier.nom());
        assertEquals("application/pdf", fichier.type());
        assertEquals("%PDF-1.4", new String(fichier.contenu(), StandardCharsets.US_ASCII));
        assertThrows(RessourceIntrouvableException.class, () -> messagerie.piece(null, MaMessagerie.RECEPTION, uid, 7));
    }

    @Test
    @DisplayName("un envoi porte ses pièces jointes et reprend celles d'un message transféré")
    void envoyerDesPieces() throws Exception {
        livrer(messageHtml());
        long uid = messagerie.messages(null, MaMessagerie.RECEPTION, 0, 30).messages().getFirst().uid();

        messagerie.envoyer(null, new MaMessagerie.Envoi(List.of(PAUL), List.of(), "Tr: Facture", "Voir les pièces.", null,
                        new MaMessagerie.Transfert(MaMessagerie.RECEPTION, uid, List.of(0))),
                List.of(new LectureMime.Fichier("note éclairée.txt", "text/plain",
                        "Bonjour".getBytes(StandardCharsets.UTF_8))));

        MimeMessage recu = boiteDe(PAUL).getFirst();
        MimeMultipart mixte = (MimeMultipart) recu.getContent();
        assertEquals(3, mixte.getCount());
        assertEquals("Voir les pièces.", ((String) mixte.getBodyPart(0).getContent()).strip());
        assertEquals("note éclairée.txt", jakarta.mail.internet.MimeUtility.decodeText(mixte.getBodyPart(1).getFileName()));
        assertEquals("facture-décembre.pdf",
                jakarta.mail.internet.MimeUtility.decodeText(mixte.getBodyPart(2).getFileName()));
    }

    @Test
    @DisplayName("un message trop gros une fois encodé est refusé avant tout envoi")
    void tropGros() {
        proprietes.setTailleMaxMessageMo(1);
        byte[] lourd = new byte[900 * 1024];
        new SecureRandom().nextBytes(lourd);
        RequeteInvalideException e = assertThrows(RequeteInvalideException.class, () -> messagerie.envoyer(null, 
                new MaMessagerie.Envoi(List.of(PAUL), List.of(), "Lourd", "x", null),
                List.of(new LectureMime.Fichier("donnees.bin", "application/octet-stream", lourd))));
        assertEquals("MESSAGE_TROP_GROS", e.getCode());
        assertEquals(0, SERVEUR.getReceivedMessages().length);
    }

    @Test
    @DisplayName("une image intégrée (cid:) s'affiche dans le corps, sans rien charger de distant")
    void imageIntegree() throws Exception {
        Session session = Session.getInstance(new Properties());
        MimeMessage m = new MimeMessage(session);
        m.setFrom(new InternetAddress(PAUL));
        m.setRecipient(Message.RecipientType.TO, new InternetAddress(AWA));
        m.setSubject("Logo");
        MimeBodyPart html = new MimeBodyPart();
        html.setContent("<p>Voici <img src=\"cid:logo@sodepa\" alt=\"logo\"></p>", "text/html; charset=UTF-8");
        MimeBodyPart image = new MimeBodyPart();
        image.setDataHandler(new DataHandler(new ByteArrayDataSource(new byte[]{(byte) 0x89, 'P', 'N', 'G'},
                "image/png")));
        image.setContentID("<logo@sodepa>");
        image.setDisposition(MimeBodyPart.INLINE);
        m.setContent(new MimeMultipart("related", html, image));
        m.saveChanges();
        livrer(m);

        long uid = messagerie.messages(null, MaMessagerie.RECEPTION, 0, 30).messages().getFirst().uid();
        MaMessagerie.Detail d = messagerie.message(null, MaMessagerie.RECEPTION, uid, false);
        // Le nettoyeur écrit « = » sous la forme &#61; : le navigateur le relit à l'identique.
        assertTrue(d.html().contains("src=\"data:image/png;base64,iVBORw&#61;&#61;\""), d.html());
        assertEquals(0, d.imagesBloquees());
        assertTrue(d.piecesJointes().getFirst().enLigne());
    }

    // ---- Outils ------------------------------------------------------------------------------------------

    private MimeMessage messageHtml() throws Exception {
        Session session = Session.getInstance(new Properties());
        MimeMessage m = new MimeMessage(session);
        m.setFrom(new InternetAddress(PAUL, "Paul Mbia", "UTF-8"));
        m.setRecipient(Message.RecipientType.TO, new InternetAddress(AWA));
        m.setSubject("Facture de décembre", "UTF-8");

        MimeBodyPart texte = new MimeBodyPart();
        texte.setText("Montant : 12 000 FCFA", "UTF-8");
        MimeBodyPart html = new MimeBodyPart();
        html.setContent("<p>Montant : <b>12 000 FCFA</b></p><script>alert(1)</script>"
                + "<img src=\"https://suivi.example/pixel.gif\">", "text/html; charset=UTF-8");
        MimeMultipart alternative = new MimeMultipart("alternative", texte, html);
        MimeBodyPart corps = new MimeBodyPart();
        corps.setContent(alternative);

        MimeBodyPart piece = new MimeBodyPart();
        piece.setDataHandler(new DataHandler(new ByteArrayDataSource("%PDF-1.4".getBytes(StandardCharsets.US_ASCII),
                "application/pdf")));
        piece.setFileName(jakarta.mail.internet.MimeUtility.encodeText("facture-décembre.pdf", "UTF-8", null));
        piece.setDisposition(MimeBodyPart.ATTACHMENT);

        m.setContent(new MimeMultipart("mixed", corps, piece));
        m.saveChanges();
        return m;
    }

    // ---- Boîtes partagées ----------------------------------------------------------------------------------

    @Test
    @DisplayName("l'occupant du poste ouvre la boîte partagée, y lit et en envoie au nom du service")
    void boitePartagee() throws Exception {
        affectations.put(awaId, Set.of(posteSecretaire));
        GreenMailUtil.sendTextEmail(SECRETARIAT, PAUL, "Audience du DG", "Mardi 9 h ?",
                SERVEUR.getSmtp().getServerSetup());

        List<MaMessagerie.BoiteOuverte> mes = messagerie.mesBoites();
        assertEquals(List.of(AWA, SECRETARIAT), mes.stream().map(MaMessagerie.BoiteOuverte::adresse).toList());
        assertEquals(1, mes.get(1).nonLus());
        assertTrue(mes.get(1).disponible());

        UUID id = boiteSecretariat.getId();
        MaMessagerie.Apercu recu = messagerie.messages(id, MaMessagerie.RECEPTION, 0, 30).messages().getFirst();
        assertEquals("Audience du DG", recu.objet());
        assertEquals(0, messagerie.messages(null, MaMessagerie.RECEPTION, 0, 30).total(),
                "ma boîte personnelle ne reçoit rien");
        assertEquals(1, dossiers.lister(id).stream().filter(d -> "RECEPTION".equals(d.id())).findFirst()
                .orElseThrow().total());

        messagerie.envoyer(id, new MaMessagerie.Envoi(List.of(PAUL), List.of(), "Re: Audience du DG",
                "Confirmé.", new MaMessagerie.ReponseA(MaMessagerie.RECEPTION, recu.uid())));
        MimeMessage parti = boiteDe(PAUL).getLast();
        InternetAddress de = (InternetAddress) parti.getFrom()[0];
        assertEquals(SECRETARIAT, de.getAddress());
        assertEquals("Secrétariat DG", de.getPersonal());
        assertTrue(parti.getHeader("From")[0].chars().allMatch(ch -> ch < 128),
                "nom encodé (RFC 2047), lisible par tout client : " + parti.getHeader("From")[0]);
        assertEquals(1, messagerie.messages(id, MaMessagerie.ENVOYES, 0, 30).total(), "copie chez le service");
        assertEquals(0, messagerie.messages(null, MaMessagerie.ENVOYES, 0, 30).total(), "rien dans mes envoyés");
    }

    @Test
    @DisplayName("fin d'affectation : la boîte partagée se ferme ; une boîte qui n'est pas à moi reste introuvable")
    void accesAuxBoites() {
        UUID id = boiteSecretariat.getId();
        affectations.put(awaId, Set.of(posteSecretaire));
        assertEquals(0, messagerie.messages(id, MaMessagerie.RECEPTION, 0, 30).total());

        affectations.put(awaId, Set.of(UUID.randomUUID()));
        assertThrows(RessourceIntrouvableException.class,
                () -> messagerie.messages(id, MaMessagerie.RECEPTION, 0, 30));
        assertEquals(List.of(AWA), messagerie.mesBoites().stream().map(MaMessagerie.BoiteOuverte::adresse).toList());

        // La boîte personnelle d'un autre, même désignée par son identifiant.
        BoiteMessagerieEntity paul = new BoiteMessagerieEntity();
        paul.setId(UUID.randomUUID());
        paul.setAdresse(PAUL);
        paul.setUtilisateurId(UUID.randomUUID());
        paul.setType(BoiteMessagerieEntity.Type.PERSONNELLE);
        paul.setStatut(BoiteMessagerieEntity.Statut.ACTIVE);
        when(boites.findById(paul.getId())).thenReturn(Optional.of(paul));
        assertThrows(RessourceIntrouvableException.class,
                () -> messagerie.messages(paul.getId(), MaMessagerie.RECEPTION, 0, 30));
        assertThrows(RessourceIntrouvableException.class, () -> dossiers.lister(UUID.randomUUID()));

        // Ma propre boîte, désignée par son identifiant, s'ouvre comme sans identifiant.
        assertEquals(0, messagerie.messages(boiteAwa.getId(), MaMessagerie.RECEPTION, 0, 30).total());

        boiteSecretariat.setStatut(BoiteMessagerieEntity.Statut.A_CREER);
        affectations.put(awaId, Set.of(posteSecretaire));
        assertEquals("MESSAGERIE_BOITE_INACTIVE", assertThrows(ServiceIndisponibleException.class,
                () -> messagerie.messages(id, MaMessagerie.RECEPTION, 0, 30)).getCode());
        assertFalse(messagerie.mesBoites().get(1).disponible());
    }

    private void livrer(MimeMessage message) {
        GreenMailUser awa = SERVEUR.getUserManager().getUser(AWA);
        awa.deliver(message);
    }

    private List<MimeMessage> boiteDe(String adresse) throws Exception {
        SERVEUR.waitForIncomingEmail(5_000, 1);
        Session session = Session.getInstance(new Properties());
        try (Store store = session.getStore("imap")) {
            store.connect("127.0.0.1", SERVEUR.getImap().getPort(), adresse, "Ms7-mot-de-passe-paul");
            Folder f = store.getFolder("INBOX");
            f.open(Folder.READ_ONLY);
            List<MimeMessage> copie = new java.util.ArrayList<>();
            for (Message m : f.getMessages()) {
                copie.add(new MimeMessage((MimeMessage) m));
            }
            f.close(false);
            return copie;
        }
    }
}

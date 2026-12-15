package com.sodepa.erp.messagerie;

import com.icegreen.greenmail.configuration.GreenMailConfiguration;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetup;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.sodepa.erp.ged.core.application.GedFileSecurityValidator;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.messagerie.application.ChiffrementSecrets;
import com.sodepa.erp.messagerie.application.ClassementDocumentaire;
import com.sodepa.erp.messagerie.application.ClassementMail;
import com.sodepa.erp.messagerie.application.ConnexionBoite;
import com.sodepa.erp.messagerie.application.MaMessagerie;
import com.sodepa.erp.messagerie.config.MessagerieProperties;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieEntity;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieRepository;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import jakarta.activation.DataHandler;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import jakarta.mail.util.ByteArrayDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Classement d'un mail en GEC ou en GED, contre un vrai serveur IMAP ; la GEC et la GED sont simulées. */
class ClassementMailTest {

    private static final String AWA = "awa.ngo@sodepa.cm";
    private static final String MDP = "Ms7-mot-de-passe-awa";

    @RegisterExtension
    static final GreenMailExtension SERVEUR = new GreenMailExtension(ServerSetup.dynamicPort(ServerSetupTest.SMTP_IMAP))
            .withConfiguration(GreenMailConfiguration.aConfig().withUser(AWA, AWA, MDP));

    /** Ce que la GEC et la GED ont reçu. */
    private final List<Object> recus = new ArrayList<>();
    private final List<String> pdfs = new ArrayList<>();
    private ClassementMail classement;
    private MaMessagerie messagerie;
    private UtilsService utilsService;

    private final ClassementDocumentaire documentaire = new ClassementDocumentaire() {
        @Override
        public byte[] pdf(String html) {
            pdfs.add(html);
            return "%PDF-1.7 rendu".getBytes(StandardCharsets.US_ASCII);
        }

        @Override
        public Optional<String> refus(Fichier fichier) {
            try {
                GedFileSecurityValidator.validateAndBuffer(fichier.nom(),
                        new ByteArrayInputStream(fichier.contenu()), 20);
                return Optional.empty();
            } catch (GedValidationException e) {
                return Optional.of(e.getMessage());
            }
        }

        @Override
        public Classe courrier(Courrier courrier, String adresseIp) {
            recus.add(courrier);
            return new Classe(UUID.randomUUID(), UUID.randomUUID(), "CA-2026-0001");
        }

        @Override
        public Classe document(Document document, String adresseIp) {
            recus.add(document);
            return new Classe(UUID.randomUUID(), UUID.randomUUID(), "DOC-2026-0001");
        }
    };

    @BeforeEach
    void preparer() {
        MessagerieProperties proprietes = new MessagerieProperties();
        byte[] cle = new byte[32];
        new SecureRandom().nextBytes(cle);
        proprietes.setCle(Base64.getEncoder().encodeToString(cle));
        proprietes.getImap().setHote("127.0.0.1");
        proprietes.getImap().setPort(SERVEUR.getImap().getPort());
        ChiffrementSecrets chiffrement = new ChiffrementSecrets(proprietes);

        UUID awaId = UUID.randomUUID();
        BoiteMessagerieEntity boite = BoiteMessagerieEntity.builder()
                .id(UUID.randomUUID()).adresse(AWA).nomAffiche("Awa Ngo").utilisateurId(awaId)
                .type(BoiteMessagerieEntity.Type.PERSONNELLE).statut(BoiteMessagerieEntity.Statut.ACTIVE)
                .secretChiffre(chiffrement.chiffrer(MDP)).quotaMo(1024).build();
        BoiteMessagerieRepository boites = mock(BoiteMessagerieRepository.class);
        when(boites.findByUtilisateurId(any())).thenReturn(Optional.empty());
        when(boites.findByUtilisateurId(awaId)).thenReturn(Optional.of(boite));
        UtilsService utilsService = mock(UtilsService.class);
        when(utilsService.getCurrentUserData()).thenReturn(UserData.builder().userId(awaId.toString())
                .username("awa").build());
        ConnexionBoite connexion = new ConnexionBoite(boites, chiffrement, proprietes, utilsService,
                compte -> Set.of());
        classement = new ClassementMail(connexion, documentaire, utilsService);
        this.utilsService = utilsService;
        messagerie = new MaMessagerie(connexion, proprietes);
    }

    /** Un mail HTML de Paul, avec un PDF, une archive et un objet piégé. */
    private long livrer() throws Exception {
        MimeMessage m = new MimeMessage(Session.getInstance(new Properties()));
        m.setFrom(new InternetAddress("paul.mbia@fournisseur.example", "Paul Mbia", "UTF-8"));
        m.setRecipient(Message.RecipientType.TO, new InternetAddress(AWA));
        m.setSubject("Offre <b>n° 12</b> — été", "UTF-8");
        MimeBodyPart html = new MimeBodyPart();
        html.setContent("<p>Voici <b>l'offre</b>.</p><script>alert(1)</script>"
                + "<img src=\"https://suivi.example/pixel.gif\">", "text/html; charset=UTF-8");
        MimeBodyPart pdf = piece("offre-été.pdf", "%PDF-1.4 offre".getBytes(StandardCharsets.US_ASCII),
                "application/pdf");
        MimeBodyPart zip = piece("sources.zip", new byte[]{0x50, 0x4B, 0x03, 0x04, 1, 2, 3}, "application/zip");
        m.setContent(new MimeMultipart("mixed", html, pdf, zip));
        m.saveChanges();
        SERVEUR.getUserManager().getUser(AWA).deliver(m);
        return messagerie.messages(null, MaMessagerie.RECEPTION, 0, 10).messages().getFirst().uid();
    }

    private static MimeBodyPart piece(String nom, byte[] octets, String type) throws Exception {
        MimeBodyPart p = new MimeBodyPart();
        p.setDataHandler(new DataHandler(new ByteArrayDataSource(octets, type)));
        p.setFileName(jakarta.mail.internet.MimeUtility.encodeText(nom, "UTF-8", null));
        p.setDisposition(MimeBodyPart.ATTACHMENT);
        return p;
    }

    private static ClassementMail.Demande demande(ClassementMail.Cible cible, String titre) {
        return new ClassementMail.Demande(cible, titre, null, null, null, null, "DAF", "URGENTE", null, null,
                "NOTE", null, Map.of("objet", "x"));
    }

    @Test
    @DisplayName("en courrier arrivé : PDF, mail d'origine et PDF joint en annexes, archive écartée, mail marqué")
    void courrier() throws Exception {
        long uid = livrer();
        assertFalse(messagerie.messages(null, MaMessagerie.RECEPTION, 0, 10).messages().getFirst().classe());

        ClassementMail.Resultat r = classement.classer(null, MaMessagerie.RECEPTION, uid,
                demande(ClassementMail.Cible.COURRIER, null), "127.0.0.1");

        assertEquals("CA-2026-0001", r.numero());
        assertTrue(r.marque());
        assertEquals(2, r.annexes());
        assertEquals(1, r.piecesEcartees().size());
        assertEquals("sources.zip", r.piecesEcartees().getFirst().nom());

        ClassementDocumentaire.Courrier c = (ClassementDocumentaire.Courrier) recus.getFirst();
        assertEquals("Offre <b>n° 12</b> — été", c.titre(), "le titre est l'objet du mail");
        assertEquals("Paul Mbia <paul.mbia@fournisseur.example>", c.expediteur());
        assertEquals("DAF", c.uniteDestinataireCode());
        assertEquals("URGENTE", c.priorite());
        assertTrue(c.principal().nom().endsWith(".pdf"), c.principal().nom());
        assertTrue(c.description().contains(AWA), c.description());
        assertEquals(List.of(".eml", "offre-été.pdf"), List.of(
                c.annexes().get(0).nom().substring(c.annexes().get(0).nom().lastIndexOf('.')),
                c.annexes().get(1).nom()));
        String eml = new String(c.annexes().getFirst().contenu(), StandardCharsets.UTF_8);
        assertTrue(eml.contains("sources.zip"), "le mail d'origine garde toutes ses pièces");
        assertDoesNotThrow(() -> GedFileSecurityValidator.validateAndBuffer("courriel.eml",
                new ByteArrayInputStream(c.annexes().getFirst().contenu()), 20));

        String html = pdfs.getFirst();
        assertTrue(html.contains("Offre &lt;b&gt;n° 12&lt;/b&gt; — été"), "l'objet est échappé");
        assertTrue(html.contains("Paul Mbia &lt;paul.mbia@fournisseur.example&gt;"));
        assertTrue(html.contains("<b>l&#39;offre</b>") || html.contains("<b>l'offre</b>"), html);
        assertFalse(html.contains("<script"), "aucun script");
        assertFalse(html.contains("suivi.example"), "aucune ressource distante");
        assertTrue(html.contains("sources.zip"), "la liste des pièces reste dans le PDF");

        MaMessagerie.Apercu apres = messagerie.messages(null, MaMessagerie.RECEPTION, 0, 10).messages().getFirst();
        assertTrue(apres.classe());
        assertTrue(messagerie.message(null, MaMessagerie.RECEPTION, uid, false).classe());
    }

    @Test
    @DisplayName("en document GED : titre choisi, type et métadonnées transmis ; reclasser reste possible")
    void document() throws Exception {
        long uid = livrer();
        ClassementMail.Resultat r = classement.classer(null, MaMessagerie.RECEPTION, uid,
                demande(ClassementMail.Cible.DOCUMENT, "  Offre du fournisseur  "), null);
        assertEquals("DOC-2026-0001", r.numero());
        ClassementDocumentaire.Document d = (ClassementDocumentaire.Document) recus.getFirst();
        assertEquals("Offre du fournisseur", d.titre());
        assertEquals("Offre_du_fournisseur.pdf", d.principal().nom());
        assertEquals("NOTE", d.typeDocumentCode());
        assertEquals(Map.of("objet", "x"), d.metadonnees());
        assertNull(d.dossierId());

        classement.classer(null, MaMessagerie.RECEPTION, uid, demande(ClassementMail.Cible.DOCUMENT, null), null);
        assertEquals(2, recus.size());
    }

    @Test
    @DisplayName("sans le droit de la cible : refusé avant toute lecture ou conversion")
    void sansDroit() throws Exception {
        long uid = livrer();
        org.mockito.Mockito.doThrow(new com.sodepa.erp.share.erreurs.AccesRefuseException("non"))
                .when(utilsService).hasPermission(com.sodepa.erp.utils.Permissions.MANAGE_GEC_COURRIER);
        assertThrows(com.sodepa.erp.share.erreurs.AccesRefuseException.class, () -> classement.classer(null,
                MaMessagerie.RECEPTION, uid, demande(ClassementMail.Cible.COURRIER, null), null));
        assertTrue(pdfs.isEmpty());
        assertTrue(recus.isEmpty());
        classement.classer(null, MaMessagerie.RECEPTION, uid, demande(ClassementMail.Cible.DOCUMENT, null), null);
        assertEquals(1, recus.size());
    }

    @Test
    @DisplayName("sans cible : refusé avant toute lecture")
    void sansCible() {
        RequeteInvalideException e = assertThrows(RequeteInvalideException.class,
                () -> classement.classer(null, MaMessagerie.RECEPTION, 1, demande(null, null), null));
        assertEquals("CIBLE_REQUISE", e.getCode());
        assertTrue(recus.isEmpty());
    }

    @Test
    @DisplayName("la GED accepte un vrai courriel en .eml, pas un autre contenu sous ce nom")
    void eml() {
        byte[] vrai = "Return-Path: <a@b.c>\r\nSubject: x\r\n\r\ncorps".getBytes(StandardCharsets.US_ASCII);
        assertEquals("message/rfc822", GedFileSecurityValidator.validateAndBuffer("m.eml",
                new ByteArrayInputStream(vrai), 20).canonicalMimeType());
        assertThrows(GedValidationException.class, () -> GedFileSecurityValidator.validateAndBuffer("m.eml",
                new ByteArrayInputStream("<html><script>x</script>".getBytes(StandardCharsets.US_ASCII)), 20));
        assertThrows(GedValidationException.class, () -> GedFileSecurityValidator.validateAndBuffer("m.eml",
                new ByteArrayInputStream("pas un courriel".getBytes(StandardCharsets.US_ASCII)), 20));
    }
}

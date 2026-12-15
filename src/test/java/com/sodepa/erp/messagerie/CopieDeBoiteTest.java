package com.sodepa.erp.messagerie;

import com.icegreen.greenmail.configuration.GreenMailConfiguration;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetup;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.sodepa.erp.messagerie.application.CopieDeBoite;
import jakarta.mail.Flags;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.Store;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Copie d'une boîte à l'autre, par lots, avec reprise : sur un vrai serveur IMAP (GreenMail). */
class CopieDeBoiteTest {

    private static final String DEPART = "desire.wetjeng@sodepa.cm";
    private static final String INTERIM = "awa.ngo@sodepa.cm";
    private static final String TITULAIRE = "paul.mbia@sodepa.cm";
    private static final String MDP = "Ms7-essai";
    private static final String ARCHIVE = "Archives — Désiré Wetjeng";

    @RegisterExtension
    static final GreenMailExtension SERVEUR = new GreenMailExtension(ServerSetup.dynamicPort(ServerSetupTest.SMTP_IMAP))
            .withConfiguration(GreenMailConfiguration.aConfig().withUser(DEPART, DEPART, MDP)
                    .withUser(INTERIM, INTERIM, MDP).withUser(TITULAIRE, TITULAIRE, MDP));

    private Store ouvrir(String adresse) throws Exception {
        Store store = Session.getInstance(new Properties()).getStore("imap");
        store.connect("127.0.0.1", SERVEUR.getImap().getPort(), adresse, MDP);
        return store;
    }

    private static List<String> objets(Store store, String dossier) throws Exception {
        Folder f = store.getFolder(dossier);
        f.open(Folder.READ_ONLY);
        try {
            List<String> liste = new ArrayList<>();
            for (Message m : f.getMessages()) {
                liste.add(m.getSubject());
            }
            return liste;
        } finally {
            f.close(false);
        }
    }

    @Test
    @DisplayName("toute la boîte, par lots : reprise sans perte ni doublon, drapeaux gardés, rôles nommés en français")
    void copieParLots() throws Exception {
        for (int i = 1; i <= 5; i++) {
            GreenMailUtil.sendTextEmail(DEPART, TITULAIRE, "Reçu " + i, "corps " + i, SERVEUR.getSmtp().getServerSetup());
        }
        SERVEUR.waitForIncomingEmail(5_000, 5);
        try (Store depart = ouvrir(DEPART); Store interim = ouvrir(INTERIM)) {
            Folder reception = depart.getFolder("INBOX");
            reception.open(Folder.READ_WRITE);
            reception.getMessage(1).setFlag(Flags.Flag.SEEN, true);
            reception.close(false);
            Folder projets = depart.getFolder("Projets");
            projets.create(Folder.HOLDS_MESSAGES | Folder.HOLDS_FOLDERS);
            Folder sous = depart.getFolder("Projets" + projets.getSeparator() + "2026");
            sous.create(Folder.HOLDS_MESSAGES);
            MimeMessage plan = new MimeMessage(Session.getInstance(new Properties()));
            plan.setFrom(new InternetAddress(DEPART));
            plan.setSubject("Plan 2026");
            plan.setText("x");
            sous.appendMessages(new Message[]{plan});

            List<CopieDeBoite.Avancement> etapes = new ArrayList<>();
            CopieDeBoite.Avancement a = CopieDeBoite.Avancement.DEBUT;
            boolean fini = false;
            int passages = 0;
            while (!fini) {
                CopieDeBoite.Avancement[] dernier = {a};
                fini = CopieDeBoite.copier(depart, null, interim, ARCHIVE, a, 2, x -> {
                    dernier[0] = x;
                    etapes.add(x);
                });
                a = dernier[0];
                passages++;
            }
            assertEquals(3, passages, "6 messages, 2 par passage");
            assertEquals(6, a.copies());

            char sep = interim.getDefaultFolder().getSeparator();
            assertEquals(List.of("Reçu 1", "Reçu 2", "Reçu 3", "Reçu 4", "Reçu 5"),
                    objets(interim, ARCHIVE + sep + "Réception"));
            assertEquals(List.of("Plan 2026"), objets(interim, ARCHIVE + sep + "Projets" + sep + "2026"));

            Folder copie = interim.getFolder(ARCHIVE + sep + "Réception");
            copie.open(Folder.READ_ONLY);
            assertTrue(copie.getMessage(1).isSet(Flags.Flag.SEEN), "lu reste lu");
            assertFalse(copie.getMessage(2).isSet(Flags.Flag.SEEN), "non lu reste non lu");
            copie.close(false);

            // Une reprise sur une copie terminée ne copie rien de plus.
            assertTrue(CopieDeBoite.copier(depart, null, interim, ARCHIVE, a, 50, x -> etapes.add(x)));
            assertEquals(5, objets(interim, ARCHIVE + sep + "Réception").size());
        }
    }

    @Test
    @DisplayName("une archive passe de la boîte de l'intérimaire à celle du titulaire, puis disparaît de la première")
    void deplacementDArchive() throws Exception {
        try (Store interim = ouvrir(INTERIM); Store titulaire = ouvrir(TITULAIRE)) {
            char sep = interim.getDefaultFolder().getSeparator();
            Folder racine = interim.getFolder(ARCHIVE);
            racine.create(Folder.HOLDS_MESSAGES | Folder.HOLDS_FOLDERS);
            Folder reception = interim.getFolder(ARCHIVE + sep + "Réception");
            reception.create(Folder.HOLDS_MESSAGES);
            MimeMessage m = new MimeMessage(Session.getInstance(new Properties()));
            m.setFrom(new InternetAddress(DEPART));
            m.setSubject("Dossier fournisseur");
            m.setText("x");
            reception.appendMessages(new Message[]{m});

            assertTrue(CopieDeBoite.copier(interim, ARCHIVE, titulaire, ARCHIVE, CopieDeBoite.Avancement.DEBUT,
                    100, x -> { }));
            CopieDeBoite.supprimerArborescence(interim, ARCHIVE);

            assertEquals(List.of("Dossier fournisseur"), objets(titulaire, ARCHIVE + sep + "Réception"));
            assertFalse(interim.getFolder(ARCHIVE).exists());
            assertTrue(Arrays.stream(interim.getDefaultFolder().list("*"))
                    .noneMatch(f -> f.getFullName().startsWith(ARCHIVE)));
        }
    }
}

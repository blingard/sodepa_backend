package com.sodepa.erp.messagerie;

import com.icegreen.greenmail.configuration.GreenMailConfiguration;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.GreenMailUtil;
import com.icegreen.greenmail.util.ServerSetup;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.sodepa.erp.messagerie.application.ChiffrementSecrets;
import com.sodepa.erp.messagerie.application.ConnexionBoite;
import com.sodepa.erp.messagerie.application.VeilleDesBoites;
import com.sodepa.erp.messagerie.config.MessagerieProperties;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieEntity;
import com.sodepa.erp.messagerie.infrastructure.BoiteMessagerieRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.tempsreel.application.ConnexionTempsReel;
import com.sodepa.erp.tempsreel.application.SignauxTempsReel;
import com.sodepa.erp.tempsreel.application.Sujet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** La veille des boîtes contre un vrai serveur IMAP en mémoire. */
class VeilleDesBoitesTest {

    private static final String AWA = "awa.ngo@sodepa.cm";
    private static final String MDP = "Ms7-mot-de-passe-awa";

    @RegisterExtension
    static final GreenMailExtension SERVEUR = new GreenMailExtension(ServerSetup.dynamicPort(ServerSetupTest.SMTP_IMAP))
            .withConfiguration(GreenMailConfiguration.aConfig().withUser(AWA, AWA, MDP));

    private final UUID awa = UUID.randomUUID();
    private final SignauxTempsReel signaux = mock(SignauxTempsReel.class);
    private final MessagerieProperties proprietes = new MessagerieProperties();
    private VeilleDesBoites veille;

    @BeforeEach
    void preparer() {
        byte[] cle = new byte[32];
        new SecureRandom().nextBytes(cle);
        proprietes.setCle(Base64.getEncoder().encodeToString(cle));
        proprietes.setServeur("mailcow");
        proprietes.getImap().setHote("127.0.0.1");
        proprietes.getImap().setPort(SERVEUR.getImap().getPort());
        ChiffrementSecrets chiffrement = new ChiffrementSecrets(proprietes);
        BoiteMessagerieEntity boite = new BoiteMessagerieEntity();
        boite.setId(UUID.randomUUID());
        boite.setAdresse(AWA);
        boite.setUtilisateurId(awa);
        boite.setType(BoiteMessagerieEntity.Type.PERSONNELLE);
        boite.setStatut(BoiteMessagerieEntity.Statut.ACTIVE);
        boite.setSecretChiffre(chiffrement.chiffrer(MDP));
        BoiteMessagerieRepository boites = mock(BoiteMessagerieRepository.class);
        when(boites.findByUtilisateurId(any())).thenReturn(Optional.empty());
        when(boites.findByUtilisateurId(awa)).thenReturn(Optional.of(boite));
        veille = new VeilleDesBoites(new ConnexionBoite(boites, chiffrement, proprietes, mock(UtilsService.class),
                compte -> Set.of()), proprietes, signaux);
    }

    @Test
    @DisplayName("un mail qui arrive prévient son titulaire connecté ; parti, il n'est plus veillé")
    void arriveePuisDepart() throws Exception {
        veille.surConnexion(new ConnexionTempsReel(awa, true));
        Thread.sleep(1500);
        recevoir();
        verify(signaux, timeout(5000).atLeastOnce()).prevenir(Sujet.MESSAGES, awa);

        veille.surConnexion(new ConnexionTempsReel(awa, false));
        Thread.sleep(1000);
        clearInvocations(signaux);
        recevoir();
        verify(signaux, after(1500).never()).prevenir(any(), any());
    }

    @Test
    @DisplayName("sans serveur de mail configuré, ou sans boîte, rien ne s'ouvre")
    void sansMessagerie() {
        veille.surConnexion(new ConnexionTempsReel(UUID.randomUUID(), true));
        proprietes.setServeur("aucun");
        veille.surConnexion(new ConnexionTempsReel(awa, true));
        recevoir();
        verify(signaux, after(1000).never()).prevenir(any(), any());
    }

    private static void recevoir() {
        GreenMailUtil.sendTextEmail(AWA, "paul@sodepa.cm", "Réunion", "À 10 h.", SERVEUR.getSmtp().getServerSetup());
    }
}

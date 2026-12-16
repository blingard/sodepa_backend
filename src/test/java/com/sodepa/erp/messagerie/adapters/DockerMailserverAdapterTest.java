package com.sodepa.erp.messagerie.adapters;

import com.sodepa.erp.messagerie.config.MessagerieProperties;
import com.sodepa.erp.messagerie.spi.ServeurMessageriePort.ServeurMessagerieException;
import org.apache.commons.codec.digest.Sha2Crypt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Fichiers de comptes de docker-mailserver, tels que l'ERP les écrit. */
class DockerMailserverAdapterTest {

    @TempDir
    Path dossier;

    private DockerMailserverAdapter adaptateur;

    @BeforeEach
    void preparer() {
        MessagerieProperties p = new MessagerieProperties();
        p.getDockerMailserver().setDossierConfig(dossier.toString());
        adaptateur = new DockerMailserverAdapter(p);
    }

    private List<String> lignes(String fichier) throws Exception {
        Path f = dossier.resolve(fichier);
        return Files.exists(f) ? Files.readAllLines(f, StandardCharsets.UTF_8) : List.of();
    }

    @Test
    @DisplayName("création : compte avec empreinte SHA512-CRYPT vérifiable, et quota")
    void creation() throws Exception {
        adaptateur.creerBoite("Paul.Mbarga@sodepa.cm", "Paul Mbarga", 1024, "Ms7-secret");
        List<String> comptes = lignes(DockerMailserverAdapter.COMPTES);
        assertEquals(1, comptes.size());
        String[] champs = comptes.get(0).split("\\|", 2);
        assertEquals("paul.mbarga@sodepa.cm", champs[0]);
        assertTrue(champs[1].startsWith("{SHA512-CRYPT}$6$"));
        String empreinte = champs[1].substring("{SHA512-CRYPT}".length());
        assertEquals(empreinte, Sha2Crypt.sha512Crypt("Ms7-secret".getBytes(StandardCharsets.UTF_8), empreinte));
        assertFalse(comptes.get(0).contains("Ms7-secret"));
        assertEquals(List.of("paul.mbarga@sodepa.cm:1024M"), lignes(DockerMailserverAdapter.QUOTAS));
        assertFalse(Files.readString(dossier.resolve(DockerMailserverAdapter.COMPTES)).contains("\r"));
        assertTrue(adaptateur.existe("paul.mbarga@sodepa.cm"));
    }

    @Test
    @DisplayName("rejouer la création ne duplique rien ; les autres boîtes restent")
    void idempotence() throws Exception {
        adaptateur.creerBoite("a@sodepa.cm", "A", 1024, "Ms7-un");
        adaptateur.creerBoite("b@sodepa.cm", "B", 1024, "Ms7-deux");
        adaptateur.creerBoite("a@sodepa.cm", "A", 2048, "Ms7-trois");
        assertEquals(2, lignes(DockerMailserverAdapter.COMPTES).size());
        assertEquals(List.of("a@sodepa.cm:2048M", "b@sodepa.cm:1024M"), lignes(DockerMailserverAdapter.QUOTAS));
    }

    @Test
    @DisplayName("fermer retire le compte et garde son empreinte ; rouvrir le rend tel quel")
    void fermerEtRouvrir() throws Exception {
        adaptateur.creerBoite("a@sodepa.cm", "A", 1024, "Ms7-un");
        String compte = lignes(DockerMailserverAdapter.COMPTES).get(0);
        adaptateur.activer("a@sodepa.cm", false);
        assertEquals(List.of(), lignes(DockerMailserverAdapter.COMPTES));
        assertTrue(adaptateur.existe("a@sodepa.cm"));
        adaptateur.activer("a@sodepa.cm", false);
        adaptateur.changerMotDePasse("a@sodepa.cm", "Ms7-deux");
        adaptateur.activer("a@sodepa.cm", true);
        String rouvert = lignes(DockerMailserverAdapter.COMPTES).get(0);
        assertNotEquals(compte, rouvert);
        assertEquals(List.of(), lignes(DockerMailserverAdapter.FERMEES));
        assertThrows(ServeurMessagerieException.class, () -> adaptateur.activer("inconnue@sodepa.cm", true));
        assertThrows(ServeurMessagerieException.class, () -> adaptateur.changerMotDePasse("inconnue@sodepa.cm", "x"));
    }

    @Test
    @DisplayName("redirection : posée, remplacée, retirée ; les redirections écrites à la main restent")
    void redirection() throws Exception {
        Files.writeString(dossier.resolve(DockerMailserverAdapter.REDIRECTIONS),
                "contact@sodepa.cm accueil@sodepa.cm\n", StandardCharsets.UTF_8);
        adaptateur.rediriger("Desire.Wetjeng@sodepa.cm", List.of("Awa.Ngo@sodepa.cm"));
        assertEquals(List.of("contact@sodepa.cm accueil@sodepa.cm", "desire.wetjeng@sodepa.cm awa.ngo@sodepa.cm"),
                lignes(DockerMailserverAdapter.REDIRECTIONS));
        adaptateur.rediriger("desire.wetjeng@sodepa.cm", List.of("paul.mbia@sodepa.cm", "awa.ngo@sodepa.cm",
                "paul.mbia@sodepa.cm"));
        assertEquals("desire.wetjeng@sodepa.cm paul.mbia@sodepa.cm,awa.ngo@sodepa.cm",
                lignes(DockerMailserverAdapter.REDIRECTIONS).get(1));
        adaptateur.rediriger("desire.wetjeng@sodepa.cm", List.of());
        assertEquals(List.of("contact@sodepa.cm accueil@sodepa.cm"), lignes(DockerMailserverAdapter.REDIRECTIONS));
        adaptateur.rediriger("personne@sodepa.cm", List.of());
        assertEquals(List.of("contact@sodepa.cm accueil@sodepa.cm"), lignes(DockerMailserverAdapter.REDIRECTIONS));
    }

    @Test
    @DisplayName("quota : changé pour une boîte ouverte ou fermée, refusé pour une boîte inconnue")
    void quota() throws Exception {
        adaptateur.creerBoite("a@sodepa.cm", "A", 1024, "Ms7-un");
        adaptateur.changerQuota("A@sodepa.cm", 1536);
        assertEquals(List.of("a@sodepa.cm:1536M"), lignes(DockerMailserverAdapter.QUOTAS));
        adaptateur.activer("a@sodepa.cm", false);
        adaptateur.changerQuota("a@sodepa.cm", 2048);
        assertEquals(List.of("a@sodepa.cm:2048M"), lignes(DockerMailserverAdapter.QUOTAS));
        assertThrows(ServeurMessagerieException.class, () -> adaptateur.changerQuota("x@sodepa.cm", 10));
    }

    @Test
    @DisplayName("les comptes écrits à la main sont conservés (pas les commentaires)")
    void lignesExistantes() throws Exception {
        Files.writeString(dossier.resolve(DockerMailserverAdapter.COMPTES),
                "# commentaire\nadmin@sodepa.cm|{SHA512-CRYPT}$6$x$y\n", StandardCharsets.UTF_8);
        adaptateur.creerBoite("a@sodepa.cm", "A", 1024, "Ms7-un");
        List<String> comptes = lignes(DockerMailserverAdapter.COMPTES);
        assertEquals("admin@sodepa.cm|{SHA512-CRYPT}$6$x$y", comptes.get(0));
        assertTrue(comptes.get(1).startsWith("a@sodepa.cm|"));
    }
}

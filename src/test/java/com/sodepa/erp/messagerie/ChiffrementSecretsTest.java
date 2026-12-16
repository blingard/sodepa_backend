package com.sodepa.erp.messagerie;

import com.sodepa.erp.messagerie.application.ChiffrementSecrets;
import com.sodepa.erp.messagerie.config.MessagerieProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

/** Mots de passe d'application chiffrés en base : AES-GCM, clé lue dans Vault. */
class ChiffrementSecretsTest {

    private static ChiffrementSecrets avecCle(String cle) {
        MessagerieProperties p = new MessagerieProperties();
        p.setCle(cle);
        return new ChiffrementSecrets(p);
    }

    private static String cle(int octet) {
        byte[] octets = new byte[32];
        java.util.Arrays.fill(octets, (byte) octet);
        return Base64.getEncoder().encodeToString(octets);
    }

    @Test
    @DisplayName("aller-retour, avec un vecteur différent à chaque chiffrement")
    void allerRetour() {
        ChiffrementSecrets c = avecCle(cle(7));
        String a = c.chiffrer("Ms7-secret");
        String b = c.chiffrer("Ms7-secret");
        assertTrue(a.startsWith("v1:"));
        assertNotEquals(a, b);
        assertFalse(a.contains("secret"));
        assertEquals("Ms7-secret", c.dechiffrer(a));
        assertEquals("Ms7-secret", c.dechiffrer(b));
    }

    @Test
    @DisplayName("une autre clé, ou une valeur altérée, ne déchiffre rien")
    void cleOuValeurInvalide() {
        String chiffre = avecCle(cle(7)).chiffrer("Ms7-secret");
        assertThrows(IllegalStateException.class, () -> avecCle(cle(8)).dechiffrer(chiffre));
        // On altère un octet du chiffré lui-même : toucher un caractère Base64
        // en fin de chaîne peut ne changer que des bits de remplissage, ignorés.
        byte[] octets = Base64.getDecoder().decode(chiffre.substring(3));
        octets[octets.length / 2] ^= 0x01;
        String altere = "v1:" + Base64.getEncoder().encodeToString(octets);
        assertThrows(IllegalStateException.class, () -> avecCle(cle(7)).dechiffrer(altere));
        assertThrows(IllegalStateException.class, () -> avecCle(cle(7)).dechiffrer("clair"));
        assertThrows(IllegalStateException.class, () -> avecCle(cle(7)).dechiffrer("v1:pas du base64 !"));
    }

    @Test
    @DisplayName("sans clé valable, la messagerie le dit au lieu de chiffrer")
    void sansCle() {
        assertFalse(avecCle(null).disponible());
        assertFalse(avecCle("pas du base64 !").disponible());
        assertFalse(avecCle(Base64.getEncoder().encodeToString(new byte[16])).disponible());
        assertTrue(avecCle(cle(1)).disponible());
        assertThrows(IllegalStateException.class, () -> avecCle(null).chiffrer("x"));
    }
}

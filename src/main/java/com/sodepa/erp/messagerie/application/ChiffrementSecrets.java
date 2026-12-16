package com.sodepa.erp.messagerie.application;

import com.sodepa.erp.messagerie.config.MessagerieProperties;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Chiffre les mots de passe d'application des boîtes, gardés en base.
 *
 * <p>AES-256-GCM, avec la clé {@code sodepa.messagerie.cle} lue dans Vault
 * (32 octets en Base64). Une copie de la base seule ne révèle donc aucun mot
 * de passe. Chaque valeur chiffrée porte son propre vecteur aléatoire et la
 * version du format : {@code v1:} suivi du vecteur et du chiffré, en Base64.</p>
 */
@Component
public class ChiffrementSecrets {

    private static final String VERSION = "v1:";
    private static final int TAILLE_VECTEUR = 12;
    private static final int TAILLE_ETIQUETTE = 128;
    private static final SecureRandom ALEA = new SecureRandom();

    private final MessagerieProperties proprietes;

    public ChiffrementSecrets(MessagerieProperties proprietes) {
        this.proprietes = proprietes;
    }

    /** Vrai si une clé valable est configurée. */
    public boolean disponible() {
        try {
            cle();
            return true;
        } catch (IllegalStateException e) {
            return false;
        }
    }

    public String chiffrer(String clair) {
        byte[] vecteur = new byte[TAILLE_VECTEUR];
        ALEA.nextBytes(vecteur);
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, cle(), new GCMParameterSpec(TAILLE_ETIQUETTE, vecteur));
            byte[] chiffre = c.doFinal(clair.getBytes(StandardCharsets.UTF_8));
            return VERSION + Base64.getEncoder().encodeToString(
                    ByteBuffer.allocate(vecteur.length + chiffre.length).put(vecteur).put(chiffre).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Chiffrement du secret de messagerie impossible.", e);
        }
    }

    /**
     * @throws IllegalStateException si la clé manque, a changé ou si la valeur
     *         a été altérée : le secret est alors à régénérer
     */
    public String dechiffrer(String chiffre) {
        if (chiffre == null || !chiffre.startsWith(VERSION)) {
            throw new IllegalStateException("Secret de messagerie illisible.");
        }
        byte[] octets;
        try {
            octets = Base64.getDecoder().decode(chiffre.substring(VERSION.length()));
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Secret de messagerie illisible.");
        }
        if (octets.length <= TAILLE_VECTEUR) {
            throw new IllegalStateException("Secret de messagerie illisible.");
        }
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, cle(), new GCMParameterSpec(TAILLE_ETIQUETTE, octets, 0, TAILLE_VECTEUR));
            return new String(c.doFinal(octets, TAILLE_VECTEUR, octets.length - TAILLE_VECTEUR), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Secret de messagerie indéchiffrable : clé changée ou valeur altérée.", e);
        }
    }

    private SecretKeySpec cle() {
        String valeur = proprietes.getCle();
        if (valeur == null || valeur.isBlank()) {
            throw new IllegalStateException("Clé de chiffrement de la messagerie absente (MESSAGERIE_CLE).");
        }
        byte[] octets;
        try {
            octets = Base64.getDecoder().decode(valeur.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Clé de chiffrement de la messagerie invalide : Base64 attendu.");
        }
        if (octets.length != 32) {
            throw new IllegalStateException("Clé de chiffrement de la messagerie invalide : 32 octets attendus.");
        }
        return new SecretKeySpec(octets, "AES");
    }
}

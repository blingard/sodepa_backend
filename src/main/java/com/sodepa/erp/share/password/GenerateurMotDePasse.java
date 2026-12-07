package com.sodepa.erp.share.password;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Mots de passe provisoires aléatoires, un par compte (#219, décision D1).
 *
 * <p>Avec HIGH-02 (#217), le mot de passe initial est la clé de la première
 * connexion : celui qui le connaît définit le mot de passe du compte. Un mot
 * de passe commun à tous les comptes ({@code KEYCLOAK_DEFAULT_PASSWORD})
 * livrait donc tous les comptes pas encore activés à quiconque le
 * connaissait. Chacun reçoit désormais le sien, tiré de {@link SecureRandom}.</p>
 *
 * <p>Le mot de passe respecte {@link StrongPassword} : Keycloak n'applique pas
 * forcément la même politique, et un provisoire refusé par la nôtre ne
 * pourrait pas être ressaisi tel quel. Les caractères ambigus à la lecture
 * (I, l, O, 0, 1) sont écartés, puisqu'il peut être recopié à la main ; les
 * guillemets et la barre oblique inverse aussi, qui se transcrivent mal dans
 * un courriel ou un JSON.</p>
 */
@Component
public class GenerateurMotDePasse {

    static final int LONGUEUR = 16;

    private static final String MAJUSCULES = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String MINUSCULES = "abcdefghijkmnopqrstuvwxyz";
    private static final String CHIFFRES = "23456789";
    private static final String SPECIAUX = "!#$%&*+-=?@_";
    private static final String TOUS = MAJUSCULES + MINUSCULES + CHIFFRES + SPECIAUX;

    private final SecureRandom aleatoire = new SecureRandom();

    /**
     * @return un mot de passe de {@value #LONGUEUR} caractères, avec au moins
     *         une majuscule, une minuscule, un chiffre et un caractère spécial,
     *         sans trois caractères identiques à la suite
     */
    public String generer() {
        while (true) {
            List<Character> caracteres = new ArrayList<>(LONGUEUR);
            caracteres.add(tirer(MAJUSCULES));
            caracteres.add(tirer(MINUSCULES));
            caracteres.add(tirer(CHIFFRES));
            caracteres.add(tirer(SPECIAUX));
            while (caracteres.size() < LONGUEUR) {
                caracteres.add(tirer(TOUS));
            }
            Collections.shuffle(caracteres, aleatoire);
            StringBuilder sb = new StringBuilder(LONGUEUR);
            caracteres.forEach(sb::append);
            String motDePasse = sb.toString();
            // La politique refuse trois caractères identiques à la suite : rare
            // sur 16 tirages, mais possible. On tire à nouveau plutôt que de
            // retoucher, ce qui biaiserait la distribution.
            if (!motDePasse.matches(".*(.)\\1{2,}.*")) {
                return motDePasse;
            }
        }
    }

    private char tirer(String alphabet) {
        return alphabet.charAt(aleatoire.nextInt(alphabet.length()));
    }
}

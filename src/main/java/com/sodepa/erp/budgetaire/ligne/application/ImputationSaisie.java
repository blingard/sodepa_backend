package com.sodepa.erp.budgetaire.ligne.application;

import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.share.doublons.VerificationCreation;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Contrôle de l'imputation budgétaire d'une saisie (expression de besoin,
 * dossier de commande, dépense de régie), commun aux règles de création.
 *
 * <ul>
 *   <li>Ligne choisie par son identifiant ({@code ligneBudgetaireId}) : elle
 *   doit exister dans un exercice non clos, sinon
 *   {@link LignesImputables#INTROUVABLE} sous {@code ligneBudgetaireId} ; elle
 *   fait foi, et le champ texte de la saisie reçoit sa référence (le texte
 *   envoyé est ignoré).</li>
 *   <li>Sans identifiant : la référence texte, facultative, doit désigner une
 *   ligne imputable ({@link LignesImputables#INTROUVABLE}) et une seule
 *   ({@link LignesImputables#AMBIGUE}), sous le champ texte.</li>
 * </ul>
 *
 * <p>Le remplacement du texte se fait dans le contrôle même : c'est le seul
 * passage commun à la vérification, à la soumission et à la création, avant
 * que la demande ne soit enregistrée.</p>
 */
public final class ImputationSaisie {

    /** Champ de la saisie qui porte la ligne choisie. */
    public static final String CHAMP_IDENTIFIANT = "ligneBudgetaireId";

    /** Refus d'une ligne choisie inconnue ou d'un exercice clos. */
    public static final String MESSAGE_LIGNE_INTROUVABLE =
            "La ligne budgétaire choisie n'existe pas ou son exercice n'est pas ouvert à la dépense.";

    private ImputationSaisie() {
    }

    /**
     * @param ligneId    ligne choisie, ou {@code null}
     * @param texte      référence saisie en texte
     * @param champTexte nom du champ texte de la saisie
     * @param sujet      début des messages (« L'imputation », « La ligne »)
     * @param fixerTexte écrit la référence de la ligne choisie dans le champ texte
     */
    public static void controler(LignesImputables lignes, Constats constats, UUID ligneId, String texte,
                                 String champTexte, String sujet, Consumer<String> fixerTexte) {
        if (ligneId != null) {
            Optional<LignesImputables.LigneImputable> ligne = lignes.imputable(ligneId);
            if (ligne.isEmpty()) {
                constats.refuser(CHAMP_IDENTIFIANT, LignesImputables.INTROUVABLE,
                        MESSAGE_LIGNE_INTROUVABLE);
            } else {
                fixerTexte.accept(ligne.get().reference());
            }
            return;
        }
        if (texte == null || texte.isBlank()) {
            return;
        }
        if (!lignes.existe(texte)) {
            constats.refuser(champTexte, LignesImputables.INTROUVABLE,
                    sujet + " « " + texte.strip() + " » ne désigne aucune ligne budgétaire d'un exercice ouvert.");
            return;
        }
        long nombre = lignes.compter(texte);
        if (nombre > 1) {
            constats.refuser(champTexte, LignesImputables.AMBIGUE,
                    sujet + " « " + texte.strip() + " » désigne " + nombre
                            + " lignes budgétaires d'exercices ouverts : choisissez la ligne dans la liste.");
        }
    }

    /**
     * Même contrôle, pour une saisie qui n'est pas une création (modification,
     * engagement, création au terme d'un circuit) : un refus est levé.
     *
     * @throws CreationContesteeException si l'imputation est refusée
     */
    public static void exiger(LignesImputables lignes, UUID ligneId, String texte, String champTexte, String sujet,
                              Consumer<String> fixerTexte) {
        Constats constats = new Constats();
        controler(lignes, constats, ligneId, texte, champTexte, sujet, fixerTexte);
        if (!constats.liste().isEmpty()) {
            throw new CreationContesteeException(new VerificationCreation(constats.liste()));
        }
    }

    /**
     * Champs modifiés par une étape de circuit sur l'entité : quand la ligne
     * ou le texte en font partie, même contrôle ; la ligne choisie réécrit le
     * texte, un texte saisi seul efface la ligne choisie auparavant. Rien
     * n'est contrôlé si aucun des deux champs n'est modifié.
     *
     * @param champs valeurs saisies, réécrites sur place
     * @throws CreationContesteeException si l'imputation est refusée
     */
    public static void exigerDansChamps(LignesImputables lignes, Map<String, Object> champs, String champTexte,
                                        String sujet) {
        if (champs == null || (!champs.containsKey(CHAMP_IDENTIFIANT) && !champs.containsKey(champTexte))) {
            return;
        }
        UUID ligneId = uuid(champs.get(CHAMP_IDENTIFIANT));
        Object brut = champs.get(champTexte);
        String texte = brut == null ? null : brut.toString();
        exiger(lignes, ligneId, texte, champTexte, sujet, reference -> champs.put(champTexte, reference));
        if (ligneId == null && champs.containsKey(champTexte)) {
            champs.put(CHAMP_IDENTIFIANT, null);
        }
    }

    /**
     * Étape de circuit sur un achat : la ligne choisie écrit la référence,
     * jamais l'inverse ; un texte saisi seul est écarté (US-BUD-241).
     *
     * @param champs valeurs saisies, réécrites sur place
     */
    public static void choisieDansChamps(LignesImputables lignes, Map<String, Object> champs, String champTexte,
                                         String sujet) {
        if (champs == null) {
            return;
        }
        champs.remove(champTexte);
        if (champs.containsKey(CHAMP_IDENTIFIANT)) {
            champs.put(champTexte, null);
            exiger(lignes, uuid(champs.get(CHAMP_IDENTIFIANT)), null, champTexte, sujet,
                    reference -> champs.put(champTexte, reference));
        }
    }

    private static UUID uuid(Object valeur) {
        if (valeur == null || valeur.toString().isBlank()) {
            return null;
        }
        if (valeur instanceof UUID u) {
            return u;
        }
        try {
            return UUID.fromString(valeur.toString().strip());
        } catch (IllegalArgumentException e) {
            Constats constats = new Constats().refuser(CHAMP_IDENTIFIANT, LignesImputables.INTROUVABLE,
                    MESSAGE_LIGNE_INTROUVABLE);
            throw new CreationContesteeException(new VerificationCreation(constats.liste()));
        }
    }
}

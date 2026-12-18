package com.sodepa.erp.budgetaire.ligne.application;

import com.sodepa.erp.share.doublons.Constats;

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
                        "La ligne budgétaire choisie n'existe pas ou appartient à un exercice clos.");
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
}

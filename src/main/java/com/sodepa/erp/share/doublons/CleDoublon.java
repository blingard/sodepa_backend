package com.sodepa.erp.share.doublons;

/**
 * Clé qui reconnaît « la même chose » pour un type d'entité.
 *
 * @param champ     champ du formulaire sous lequel signaler le doublon
 * @param valeur    clé normalisée (voir {@link CleMetier})
 * @param libelle   ce que la clé compare, pour le message (ex. « nom de la banque »)
 * @param bloquante vrai quand une contrainte unique en base rend le doublon impossible
 *                  (numéro de compte, code journal, année d'exercice…) ; faux : il se confirme avec un motif
 */
public record CleDoublon(String champ, String valeur, String libelle, boolean bloquante) {

    public static CleDoublon probable(String champ, String libelle, String valeur) {
        return new CleDoublon(champ, valeur, libelle, false);
    }

    public static CleDoublon certaine(String champ, String libelle, String valeur) {
        return new CleDoublon(champ, valeur, libelle, true);
    }
}

package com.sodepa.erp.workflow.presentation.responses;

import java.util.List;

/**
 * Champ que le valideur peut, ou doit, renseigner en approuvant une étape : un
 * champ du dossier à modifier, ou un champ de l'entité qu'il saisit pour création.
 *
 * @param cle             nom du champ, à renvoyer tel quel avec sa valeur
 * @param libelle         nom lisible du champ
 * @param type            nature de la valeur attendue ; le serveur refuse une valeur d'une autre nature
 * @param valeurActuelle  valeur du champ au moment de la décision, ou {@code null}
 * @param obligatoire     le champ doit être renseigné pour approuver
 * @param valeursPossibles pour une {@link TypeChamp#LISTE}, les valeurs admises ; sinon vide
 * @param reference       pour une {@link TypeChamp#REFERENCE}, le type d'entité visé ; sinon {@code null}
 * @param verrouille      valeur imposée par le circuit (lien vers l'entité du circuit) : non modifiable
 * @param longueurMax     longueur maximale d'un texte, ou {@code null}
 */
public record ChampModifiableResponse(String cle, String libelle, TypeChamp type, Object valeurActuelle,
                                      boolean obligatoire, List<String> valeursPossibles, String reference,
                                      boolean verrouille, Integer longueurMax) {

    public ChampModifiableResponse(String cle, String libelle, TypeChamp type, Object valeurActuelle,
                                   boolean obligatoire) {
        this(cle, libelle, type, valeurActuelle, obligatoire, List.of(), null, false, null);
    }

    public ChampModifiableResponse {
        valeursPossibles = valeursPossibles != null ? List.copyOf(valeursPossibles) : List.of();
    }

    /** Même champ, avec une autre valeur actuelle. */
    public ChampModifiableResponse avecValeur(Object valeur) {
        return new ChampModifiableResponse(cle, libelle, type, valeur, obligatoire, valeursPossibles, reference,
                verrouille, longueurMax);
    }

    /** Même champ, rendu obligatoire. */
    public ChampModifiableResponse rendreObligatoire() {
        return new ChampModifiableResponse(cle, libelle, type, valeurActuelle, true, valeursPossibles, reference,
                verrouille, longueurMax);
    }

    /** Même champ, imposé par le circuit avec cette valeur. */
    public ChampModifiableResponse verrouiller(Object valeur) {
        return new ChampModifiableResponse(cle, libelle, type, valeur, obligatoire, valeursPossibles, reference,
                true, longueurMax);
    }

    /** Nature d'une valeur de champ. */
    public enum TypeChamp {
        TEXTE,
        NOMBRE,
        BOOLEEN,
        /** Date seule, au format {@code AAAA-MM-JJ}. */
        DATE,
        /** Date et heure, au format ISO 8601. */
        DATE_HEURE,
        /** Une valeur parmi {@code valeursPossibles}. */
        LISTE,
        /** Une entité existante du type {@code reference}, choisie dans une liste avec recherche. */
        REFERENCE,
        /** Un fichier déposé avec la décision. */
        FICHIER
    }
}

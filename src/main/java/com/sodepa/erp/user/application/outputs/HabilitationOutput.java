package com.sodepa.erp.user.application.outputs;

import com.sodepa.erp.utils.Permissions;

import java.time.LocalDate;
import java.util.List;

/**
 * Une habilitation effective d'un compte et tout ce qui la lui donne.
 * <p>
 * La fiche d'un compte d'employé ne propose aucune action sur les droits :
 * pour comprendre pourquoi quelqu'un détient une habilitation, et où la lui
 * retirer, il faut en voir la provenance (poste, profil du poste, délégation,
 * dérogation, profil attribué).
 * </p>
 *
 * @param permission  l'habilitation
 * @param provenances ses sources, au moins une
 */
public record HabilitationOutput(Permissions permission, List<Provenance> provenances) {

    /** D'où vient une habilitation. */
    public enum TypeProvenance {
        /** Permission portée par un poste occupé. */
        POSTE,
        /** Profil rattaché à un poste occupé. */
        PROFIL_DE_POSTE,
        /** Poste ou profil de poste du délégant, transmis par une délégation active. */
        DELEGATION,
        /** Dérogation nominative, datée. */
        DEROGATION,
        /** Profil attribué au compte (comptes hors employé). */
        PROFIL,
        /** Circuit en service qui désigne ce compte, son poste ou son unité pour le lancer. */
        CIRCUIT
    }

    /**
     * @param type    nature de la source
     * @param libelle ce qui la désigne à l'écran (intitulé du poste, du profil, nom du délégant)
     * @param jusquAu dernier jour inclus où elle donne l'habilitation, vide si sans terme
     */
    public record Provenance(TypeProvenance type, String libelle, LocalDate jusquAu) {}
}

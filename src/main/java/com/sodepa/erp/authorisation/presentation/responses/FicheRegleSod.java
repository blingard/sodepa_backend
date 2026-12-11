package com.sodepa.erp.authorisation.presentation.responses;

import com.sodepa.erp.authorisation.infrastructure.entities.RegleSodEntity;

/**
 * Règle de la matrice de séparation des tâches, telle que le valideur la
 * compare : la fiche proposée par une demande face à la règle en vigueur (#221).
 *
 * @param codeRegle           code de la règle
 * @param libelle             libellé
 * @param typeIncompatibilite {@code PERMISSION_VS_PERMISSION} ou {@code PROFIL_VS_PROFIL}
 * @param elementA            premier élément incompatible (permission ou code de profil)
 * @param elementB            second élément incompatible
 * @param bloquant            la règle refuse-t-elle le cumul, ou le signale-t-elle seulement ?
 * @param socle               règle socle du contrôle interne : type, éléments et caractère bloquant inaltérables
 * @param regleGestionRef     règle de gestion d'origine
 * @param risqueMetier        risque que la règle prévient
 */
public record FicheRegleSod(
        String codeRegle,
        String libelle,
        String typeIncompatibilite,
        String elementA,
        String elementB,
        boolean bloquant,
        boolean socle,
        String regleGestionRef,
        String risqueMetier
) {

    /** Fiche d'une règle en vigueur. */
    public static FicheRegleSod depuis(RegleSodEntity regle) {
        return new FicheRegleSod(regle.getCodeRegle(), regle.getLibelle(), regle.getTypeIncompatibilite(),
                regle.getElementA(), regle.getElementB(), regle.isBloquant(), regle.isSocle(), regle.getRegleGestionRef(),
                regle.getRisqueMetier());
    }
}

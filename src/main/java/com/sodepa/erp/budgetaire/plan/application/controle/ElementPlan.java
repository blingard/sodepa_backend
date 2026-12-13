package com.sodepa.erp.budgetaire.plan.application.controle;

import com.sodepa.erp.budgetaire.nomenclature.application.IndicateurCible;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Élément d'un plan de codification, quelle que soit sa source : ligne du
 * fichier importé, élément de l'arbre en vigueur, élément de l'instantané d'une
 * version. C'est sur cette forme commune que se calculent les écarts.
 *
 * @param code             code, en majuscules
 * @param niveau           niveau
 * @param codeParent       code du parent ; {@code null} pour un programme
 * @param libelle          libellé
 * @param description      description, {@code null} si vide
 * @param responsableId    responsable, {@code null} s'il n'y en a pas
 * @param responsableLogin identifiant de connexion du responsable, pour l'affichage
 * @param indicateurs      indicateurs dans l'ordre, cibles sans zéros inutiles
 * @param actif            faux pour un élément désactivé de l'arbre ; vrai dans un fichier
 * @param ligne            ligne du fichier, {@code null} hors fichier
 */
public record ElementPlan(
        String code,
        NiveauProgrammatique niveau,
        String codeParent,
        String libelle,
        String description,
        UUID responsableId,
        String responsableLogin,
        List<IndicateurCible> indicateurs,
        boolean actif,
        Integer ligne
) {

    public ElementPlan {
        indicateurs = indicateurs == null ? List.of() : indicateurs.stream()
                .map(i -> new IndicateurCible(i.libelle(), i.unite(), sansZeros(i.cible())))
                .toList();
    }

    /** 95,0000 relu de la base et 95 lu dans le fichier sont la même cible, écrite 95. */
    public static BigDecimal sansZeros(BigDecimal valeur) {
        if (valeur == null) {
            return null;
        }
        BigDecimal v = valeur.stripTrailingZeros();
        return v.scale() < 0 ? v.setScale(0) : v;
    }
}

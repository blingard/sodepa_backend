package com.sodepa.erp.budgetaire.nomenclature.application.outputs;

import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.nomenclature.application.IndicateurCible;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Fiche d'un élément de la nomenclature.
 *
 * @param id                 identifiant
 * @param code               code du plan de codification
 * @param libelle            libellé
 * @param description        description, éventuellement vide
 * @param niveau             programme, action, activité ou tâche
 * @param parentId           parent, absent pour un programme
 * @param parentCode         code du parent, pour l'affichage
 * @param responsableId      utilisateur responsable
 * @param responsableNom     prénom et nom du responsable
 * @param actif              faux si l'élément a été désactivé
 * @param motifDesactivation motif de la désactivation en cours
 * @param retraitPrevuLe     date à laquelle un plan de codification retire ou a retiré l'élément
 * @param creePar            auteur de la demande de création
 * @param creeLe             date de la demande de création
 * @param validePar          validateur de la création
 * @param valideLe           date de validation de la création
 * @param modifiePar         auteur de la dernière modification validée
 * @param modifieLe          date de validation de la dernière modification
 * @param indicateurs        indicateurs et cibles, dans l'ordre de saisie
 * @param creeParNom         prénom et nom de l'auteur, {@code null} s'il est introuvable
 * @param valideParNom       prénom et nom du validateur
 * @param modifieParNom      prénom et nom de l'auteur de la dernière modification
 */
public record ElementProgrammatiqueOutput(
        UUID id,
        String code,
        String libelle,
        String description,
        NiveauProgrammatique niveau,
        UUID parentId,
        String parentCode,
        UUID responsableId,
        String responsableNom,
        boolean actif,
        String motifDesactivation,
        LocalDate retraitPrevuLe,
        String creePar,
        Instant creeLe,
        String validePar,
        Instant valideLe,
        String modifiePar,
        Instant modifieLe,
        List<IndicateurCible> indicateurs,
        String creeParNom,
        String valideParNom,
        String modifieParNom
) {

    public static ElementProgrammatiqueOutput depuis(ElementProgrammatiqueEntity e, String parentCode,
                                                     String responsableNom, NomsActeurs noms) {
        return new ElementProgrammatiqueOutput(
                e.getId(), e.getCode(), e.getLibelle(), e.getDescription(), e.getNiveau(), e.getParentId(),
                parentCode, e.getResponsableId(), responsableNom, e.isActif(), e.getMotifDesactivation(),
                e.getRetraitPrevuLe(),
                e.getCreePar(), e.getCreeLe(), e.getValidePar(), e.getValideLe(), e.getModifiePar(),
                e.getModifieLe(),
                e.getIndicateurs().stream()
                        .map(i -> new IndicateurCible(i.getLibelle(), i.getUnite(), sansZeros(i.getCible())))
                        .toList(),
                noms.de(e.getCreePar()), noms.de(e.getValidePar()), noms.de(e.getModifiePar()));
    }

    /** 95,0000 relu de la base s'affiche 95 ; sans notation scientifique (1E+2). */
    private static java.math.BigDecimal sansZeros(java.math.BigDecimal valeur) {
        java.math.BigDecimal v = valeur.stripTrailingZeros();
        return v.scale() < 0 ? v.setScale(0) : v;
    }
}

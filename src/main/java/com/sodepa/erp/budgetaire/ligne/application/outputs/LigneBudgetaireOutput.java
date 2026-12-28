package com.sodepa.erp.budgetaire.ligne.application.outputs;

import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Ligne budgétaire telle que la lit le client : ses quatre dimensions avec
 * leurs libellés, sa source, son compte et ses montants (RG-BUD-024).
 *
 * <p>
 * Les libellés sont résolus côté serveur : un tableau de lignes s'affiche sans
 * relire chaque référentiel. Les montants sont en FCFA, sans décimale.
 * </p>
 *
 * @param id                 identifiant
 * @param exerciceId         exercice
 * @param exerciceAnnee      année de l'exercice
 * @param exerciceEtat       état de l'exercice
 * @param modifiable         vrai tant que l'exercice est en préparation
 * @param structureId        structure budgétaire
 * @param structureCode      code de l'unité de l'organigramme
 * @param structureIntitule  intitulé de l'unité
 * @param elementId          élément de la nomenclature
 * @param elementCode        code de l'élément (« P01-A01-01-T01 »)
 * @param elementLibelle     libellé de l'élément
 * @param elementNiveau      niveau de l'élément
 * @param natureId           nature
 * @param natureCode         code de la nature
 * @param natureLibelle      libellé de la nature
 * @param section            fonctionnement, investissement ou produits
 * @param sens               dépense ou recette
 * @param compteId           compte SYSCOHADA de la nature
 * @param compteCode         code du compte
 * @param compteIntitule     intitulé du compte
 * @param sourceId           source de financement, absente pour une recette sans source
 * @param sourceCode         code de la source
 * @param sourceLibelle      libellé de la source
 * @param creditInitial      crédit voté
 * @param creditOuvert       crédit ouvert
 * @param misDeCote          crédits mis de côté par un visa
 * @param engage             engagé
 * @param liquide            liquidé (inclus dans l'engagé)
 * @param paye               payé (inclus dans le liquidé)
 * @param disponible         crédit ouvert − mis de côté − engagé
 * @param realise            recettes imputées, zéro pour une ligne de dépense (US-BUD-401)
 * @param tauxRealisation    réalisé / crédit voté, en pourcentage à deux décimales ; {@code null} pour une dépense
 *                           ou sans prévision
 * @param auDelaDesPrevisions vrai si le réalisé dépasse la prévision : signalé, jamais bloqué (RG-BUD-026)
 * @param creePar            auteur de la demande de création
 * @param creeLe             date de la demande
 * @param validePar          validateur de la création
 * @param valideLe           date de validation
 * @param modifiePar         auteur de la dernière modification validée
 * @param modifieLe          date de validation de la dernière modification
 */
public record LigneBudgetaireOutput(
        UUID id,
        UUID exerciceId,
        Integer exerciceAnnee,
        EtatExercice exerciceEtat,
        boolean modifiable,
        UUID structureId,
        String structureCode,
        String structureIntitule,
        UUID elementId,
        String elementCode,
        String elementLibelle,
        NiveauProgrammatique elementNiveau,
        UUID natureId,
        String natureCode,
        String natureLibelle,
        SectionBudgetaire section,
        SensBudgetaire sens,
        UUID compteId,
        String compteCode,
        String compteIntitule,
        UUID sourceId,
        String sourceCode,
        String sourceLibelle,
        long creditInitial,
        long creditOuvert,
        long misDeCote,
        long engage,
        long liquide,
        long paye,
        long disponible,
        long realise,
        BigDecimal tauxRealisation,
        boolean auDelaDesPrevisions,
        String creePar,
        Instant creeLe,
        String validePar,
        Instant valideLe,
        String modifiePar,
        Instant modifieLe
) {
}

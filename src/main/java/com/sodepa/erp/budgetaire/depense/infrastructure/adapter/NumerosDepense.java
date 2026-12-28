package com.sodepa.erp.budgetaire.depense.infrastructure.adapter;

import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.structure.infrastructure.repo.StructureBudgetaireRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Numéros des pièces de dépense, attribués par le système (RG-BUD-028, H-08) :
 * « BE-2027-NDOKAYO-0007 », le septième bon d'engagement du ranch en 2027.
 *
 * <p>
 * Le compteur s'incrémente dans la transaction de la pièce : si elle échoue, le
 * numéro est rendu, et la suite n'a pas de trou. Deux pièces simultanées de la
 * même structure s'attendent sur la ligne du compteur.
 * </p>
 */
@Component
@RequiredArgsConstructor
public class NumerosDepense {

    /** Pièces numérotées. */
    public enum Prefixe {
        /** Bon d'engagement. */
        BE,
        /** Bon de commande. */
        BC,
        /** Visa budgétaire. */
        VB,
        /** Liquidation. */
        LIQ,
        /** Demande de réallocation. */
        REA,
        /** Décision interne de réallocation. */
        DR
    }

    private final EntityManager entityManager;
    private final StructureBudgetaireRepository structureRepository;

    @Transactional(propagation = Propagation.MANDATORY)
    public String suivant(Prefixe prefixe, ExerciceBudgetaireEntity exercice, UUID structureId) {
        Number rang = (Number) entityManager.createNativeQuery(
                        "INSERT INTO budget_compteur_numero (prefixe, exercice_id, structure_id, dernier) "
                                + "VALUES (:prefixe, :exercice, :structure, 1) "
                                + "ON CONFLICT (prefixe, exercice_id, structure_id) "
                                + "DO UPDATE SET dernier = budget_compteur_numero.dernier + 1 RETURNING dernier")
                .setParameter("prefixe", prefixe.name())
                .setParameter("exercice", exercice.getId())
                .setParameter("structure", structureId)
                .getSingleResult();
        String structure = structureRepository.intitules(List.of(structureId)).stream()
                .map(r -> (String) r[1]).findFirst().orElse("?");
        return "%s-%d-%s-%04d".formatted(prefixe, exercice.getAnnee(), structure, rang.intValue());
    }
}

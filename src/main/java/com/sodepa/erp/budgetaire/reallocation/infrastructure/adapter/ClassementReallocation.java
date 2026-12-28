package com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.parametre.application.ParametresEnVigueur;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.CodeParametre;
import com.sodepa.erp.budgetaire.reallocation.application.CritereClassement;
import com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.LigneReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.NiveauReallocation;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.repo.ReallocationRepository;
import com.sodepa.erp.budgetaire.source.infrastructure.entities.TypeSourceFinancement;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Niveau de décision d'une réallocation (US-BUD-303, RG-BUD-018).
 *
 * <p>
 * La table de décision est faite de paramètres datés : le seuil de
 * réallocation simple, et un niveau par critère. Une demande prend la table du
 * jour où elle est soumise et garde son niveau si la table change ensuite
 * (RG-BUD-034).
 * </p>
 */
@Component
@RequiredArgsConstructor
public class ClassementReallocation {

    /** Emprunts, crédit-bail, dettes liées à des participations, frais financiers (SYSCOHADA). */
    private static final List<String> COMPTES_DE_DETTE = List.of("16", "17", "18", "67");
    private static final Set<EtatReallocation> SANS_EFFET = Arrays.stream(EtatReallocation.values())
            .filter(EtatReallocation::sansEffet).collect(Collectors.toUnmodifiableSet());

    private final ParametresEnVigueur parametres;
    private final ReallocationRepository repository;

    /** @param taux part du crédit initial de la ligne source, cumul compris ; nulle si ce crédit est nul */
    public record Classement(NiveauReallocation niveau, BigDecimal taux, BigDecimal seuil, long dejaRealloue,
                             Set<CritereClassement> criteres) {
    }

    /** Classe une demande soumise à cette date. Le cumul se lit fiablement sous le verrou de la ligne source. */
    public Classement classer(LigneReallocation source, LigneReallocation cible, long montant, LocalDate date) {
        long dejaRealloue = repository.cede(source.id(), SANS_EFFET);
        BigDecimal seuil = parametres.valeur(CodeParametre.REALLOCATION_SEUIL_SIMPLE, date);
        BigDecimal initial = BigDecimal.valueOf(source.creditInitial());
        BigDecimal cumulEnPourcent = BigDecimal.valueOf(dejaRealloue + montant).movePointRight(2);

        Set<CritereClassement> criteres = EnumSet.noneOf(CritereClassement.class);
        // Comparé sans division : un taux arrondi à 5,00 % cacherait un dépassement de quelques francs.
        if (cumulEnPourcent.compareTo(seuil.multiply(initial)) > 0) {
            criteres.add(CritereClassement.DEPASSEMENT);
        }
        if (!source.structureId().equals(cible.structureId())) {
            criteres.add(CritereClassement.STRUCTURES);
        }
        if (touche(source, cible, l -> l.section() == SectionBudgetaire.INVESTISSEMENT)) {
            criteres.add(CritereClassement.INVESTISSEMENT);
        }
        if (touche(source, cible, l -> COMPTES_DE_DETTE.stream().anyMatch(l.compte()::startsWith))) {
            criteres.add(CritereClassement.DETTE);
        }
        if (touche(source, cible, l -> l.source() == TypeSourceFinancement.SUBVENTION
                || l.source() == TypeSourceFinancement.PARTENAIRE)) {
            criteres.add(CritereClassement.SUBVENTION);
        }
        return new Classement(niveau(criteres, date),
                initial.signum() == 0 ? null : cumulEnPourcent.divide(initial, 2, RoundingMode.CEILING),
                seuil, dejaRealloue, criteres);
    }

    /** Le plus haut niveau des critères remplis ; le premier si aucun ne l'est. */
    public NiveauReallocation niveau(Collection<CritereClassement> criteres, LocalDate date) {
        return criteres.stream()
                .map(c -> NiveauReallocation.de(parametres.valeur(c.parametre(), date).intValueExact()))
                .max(Comparator.naturalOrder()).orElse(NiveauReallocation.NIVEAU_1);
    }

    private static boolean touche(LigneReallocation source, LigneReallocation cible, Predicate<LigneReallocation> critere) {
        return critere.test(source) || critere.test(cible);
    }
}

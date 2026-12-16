package com.sodepa.erp.organigramme.infrastructure.adapter;

import com.sodepa.erp.organigramme.infrastructure.entities.AffectationPosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeAffectation;
import com.sodepa.erp.organigramme.infrastructure.repo.AffectationPosteRepository;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Poste qu'occupe un employé (RG-HAB-004) : celui de son affectation active.
 * Le dossier de l'employé n'en garde pas de copie, qui pourrait contredire
 * l'affectation ; tout lecteur du « poste de l'employé » passe par ici.
 *
 * <p>Plusieurs affectations actives (intérim, adjoint, détachement) : le poste
 * retenu est celui de l'affectation titulaire, sinon celui de l'affectation la
 * plus récente. Une affectation encore à venir ou déjà échue ne compte pas.</p>
 */
@Component
@RequiredArgsConstructor
public class PostesOccupes {

    private static final ZoneId FUSEAU = ZoneId.of("Africa/Douala");

    private static final Comparator<AffectationPosteEntity> PRIORITE = Comparator
            .comparing((AffectationPosteEntity a) -> a.getTypeAffectation() == TypeAffectation.TITULAIRE)
            .thenComparing(AffectationPosteEntity::getDateDebut, Comparator.nullsFirst(Comparator.naturalOrder()));

    private final AffectationPosteRepository affectations;

    /** Poste actuel de l'employé, vide s'il n'est affecté nulle part. */
    @Transactional(readOnly = true)
    public Optional<PosteEntity> posteActuel(UUID employeId) {
        if (employeId == null) {
            return Optional.empty();
        }
        return enCours(affectations.findByEmployeIdAndStatut(employeId, StatutAffectation.ACTIF))
                .max(PRIORITE)
                .map(AffectationPosteEntity::getPoste);
    }

    /**
     * Tous les postes que l'employé occupe aujourd'hui (titulaire, intérim,
     * adjoint…), le poste retenu par {@link #posteActuel} en premier.
     */
    @Transactional(readOnly = true)
    public List<PosteEntity> postesEnCours(UUID employeId) {
        if (employeId == null) {
            return List.of();
        }
        return enCours(affectations.findByEmployeIdAndStatut(employeId, StatutAffectation.ACTIF))
                .sorted(PRIORITE.reversed())
                .map(AffectationPosteEntity::getPoste)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
    }

    /** Postes actuels de plusieurs employés, en une requête (listes, exports). */
    @Transactional(readOnly = true)
    public Map<UUID, PosteEntity> postesActuels(Collection<UUID> employeIds) {
        if (employeIds == null || employeIds.isEmpty()) {
            return Map.of();
        }
        return enCours(affectations.findByEmployeIdInAndStatut(employeIds, StatutAffectation.ACTIF))
                .collect(Collectors.groupingBy(a -> a.getEmploye().getId(),
                        Collectors.collectingAndThen(Collectors.maxBy(PRIORITE),
                                a -> a.map(AffectationPosteEntity::getPoste).orElse(null))))
                .entrySet().stream()
                .filter(e -> e.getValue() != null)
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    /**
     * Employés qui occupent aujourd'hui le poste, titulaire d'abord, puis par
     * prise de fonction la plus récente.
     */
    @Transactional(readOnly = true)
    public List<EmployeEntity> titulaires(UUID posteId) {
        if (posteId == null) {
            return List.of();
        }
        return enCours(affectations.findByPosteIdAndStatut(posteId, StatutAffectation.ACTIF))
                .sorted(PRIORITE.reversed())
                .map(AffectationPosteEntity::getEmploye)
                .distinct()
                .toList();
    }

    /** Comptes de ceux qui occupent aujourd'hui un poste de cette unité, sans ses sous-unités. */
    @Transactional(readOnly = true)
    public java.util.Set<UUID> comptesDeLUnite(UUID uniteId) {
        return enCours(affectations.findByPosteUniteOrganisationnelleIdAndStatut(uniteId, StatutAffectation.ACTIF))
                .map(AffectationPosteEntity::getEmploye)
                .filter(e -> e != null && e.getUtilisateur() != null)
                .map(e -> e.getUtilisateur().getId())
                .collect(Collectors.toUnmodifiableSet());
    }

    private static java.util.stream.Stream<AffectationPosteEntity> enCours(List<AffectationPosteEntity> actives) {
        LocalDate aujourdhui = LocalDate.now(FUSEAU);
        return actives.stream()
                .filter(a -> a.getDateDebut() == null || !a.getDateDebut().isAfter(aujourdhui))
                .filter(a -> a.getDateFin() == null || !a.getDateFin().isBefore(aujourdhui));
    }
}

package com.sodepa.erp.ged.adapters.sodepa;

import com.sodepa.erp.ged.core.spi.GedDirectoryPort;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutPoste;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutUnite;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Adaptateur SODEPA résolvant les unités organisationnelles (dont {@code SERV_COURRIER})
 * et postes budgétés pour le contrôle d'accès et les imputations courrier.
 */
@Component
@RequiredArgsConstructor
public class SodepaGedDirectoryAdapter implements GedDirectoryPort {

    private final UniteOrganisationnelleRepository uniteRepository;
    private final PosteRepository posteRepository;

    @Override
    @Transactional(readOnly = true)
    public Optional<GedOrgUnit> findUnitByCode(String unitCode) {
        if (unitCode == null || unitCode.isBlank()) {
            return Optional.empty();
        }
        return uniteRepository.findByCode(unitCode.trim()).map(this::toOrgUnit);
    }

    @Override
    @Transactional(readOnly = true)
    public List<GedOrgUnit> findDescendantUnits(String rootUnitCode) {
        if (rootUnitCode == null || rootUnitCode.isBlank()) {
            return List.of();
        }
        return uniteRepository.findByCode(rootUnitCode.trim())
                .map(root -> {
                    String prefix = root.getMaterializedPath();
                    if (prefix == null || prefix.isBlank()) {
                        return List.of(toOrgUnit(root));
                    }
                    String normalizedPrefix = prefix.endsWith("/") ? prefix : prefix + "/";
                    return uniteRepository.findDescendantsByPathPrefix(normalizedPrefix)
                            .stream()
                            .map(this::toOrgUnit)
                            .toList();
                })
                .orElse(List.of());
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> findAncestorUnitCodes(String unitCode) {
        if (unitCode == null || unitCode.isBlank()) {
            return List.of();
        }
        Optional<UniteOrganisationnelleEntity> unitOpt = uniteRepository.findByCode(unitCode.trim());
        if (unitOpt.isEmpty()) {
            return List.of();
        }
        UniteOrganisationnelleEntity unit = unitOpt.get();
        String path = unit.getMaterializedPath();
        if (path != null && !path.isBlank()) {
            List<String> ancestors = new ArrayList<>();
            for (String segment : path.split("/")) {
                if (!segment.isBlank() && !segment.equalsIgnoreCase(unit.getCode())) {
                    ancestors.add(segment);
                }
            }
            return List.copyOf(ancestors);
        }

        // Repli sécurisé par parcours parent avec garde anti-cycle si le chemin matérialisé est absent.
        List<String> reverseAncestors = new ArrayList<>();
        Set<UUID> visited = new LinkedHashSet<>();
        visited.add(unit.getId());
        UniteOrganisationnelleEntity current = unit.getParent();
        while (current != null && visited.add(current.getId())) {
            reverseAncestors.add(0, current.getCode());
            current = current.getParent();
        }
        return List.copyOf(reverseAncestors);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<GedOrgPoste> findPosteByCode(String posteCode) {
        if (posteCode == null || posteCode.isBlank()) {
            return Optional.empty();
        }
        return posteRepository.findByCodePoste(posteCode.trim()).map(this::toOrgPoste);
    }

    @Override
    @Transactional(readOnly = true)
    public List<GedOrgPoste> findPostesByUnitCode(String unitCode) {
        if (unitCode == null || unitCode.isBlank()) {
            return List.of();
        }
        return uniteRepository.findByCode(unitCode.trim())
                .map(unit -> posteRepository.findByUniteOrganisationnelleId(unit.getId())
                        .stream()
                        .map(this::toOrgPoste)
                        .toList())
                .orElse(List.of());
    }

    private GedOrgUnit toOrgUnit(UniteOrganisationnelleEntity entity) {
        return new GedOrgUnit(
                entity.getId(),
                entity.getCode(),
                entity.getIntitule(),
                entity.getMaterializedPath(),
                entity.getParent() != null ? entity.getParent().getCode() : null,
                entity.getStatut() == StatutUnite.ACTIF
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<GedOrgPoste> findActivePostes() {
        return posteRepository.findAll().stream()
                .filter(p -> p.getStatut() == StatutPoste.OUVERT && p.getCodePoste() != null)
                .map(this::toOrgPoste)
                .sorted(java.util.Comparator.comparing((GedOrgPoste p) -> p.unitCode() == null ? "" : p.unitCode())
                        .thenComparing(p -> p.label() == null ? "" : p.label()))
                .toList();
    }

    private GedOrgPoste toOrgPoste(PosteEntity entity) {
        return new GedOrgPoste(
                entity.getId(),
                entity.getCodePoste(),
                entity.getIntitule(),
                entity.getUniteOrganisationnelle() != null ? entity.getUniteOrganisationnelle().getCode() : null,
                entity.getPosteSuperieur() != null ? entity.getPosteSuperieur().getCodePoste() : null,
                entity.getStatut() == StatutPoste.OUVERT
        );
    }
}

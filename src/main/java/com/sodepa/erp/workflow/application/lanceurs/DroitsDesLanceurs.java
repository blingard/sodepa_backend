package com.sodepa.erp.workflow.application.lanceurs;

import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.utils.DroitsDesCircuits;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowLanceurRepository;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowLanceurRepository.CircuitEnService;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowLanceurRepository.Designation;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Les droits que les circuits en service donnent et retirent : celui de créer,
 * et pour les désignés, celui de consulter ce qu'ils créent.
 * <p>
 * Le circuit qui compte pour un compte est celui que le moteur lui
 * choisirait : celui de son unité, sinon celui commun à toutes. S'il ne
 * désigne personne, les droits du compte ne changent pas.
 * </p>
 */
@Component
@RequiredArgsConstructor
public class DroitsDesLanceurs implements DroitsDesCircuits {

    private final WorkflowLanceurRepository lanceurs;
    private final EmployeRepository employes;

    @Override
    @Transactional(readOnly = true)
    public Effet effet(UUID compteId, Collection<PosteEntity> postes) {
        Map<UUID, List<Designation>> designations = lanceurs.designationsEnService().stream()
                .collect(Collectors.groupingBy(Designation::circuitId));
        if (designations.isEmpty()) {
            return AUCUN;
        }
        Set<UUID> sesPostes = postes.stream().map(PosteEntity::getId).collect(Collectors.toSet());
        Set<UUID> sesUnites = postes.stream().map(PosteEntity::getUniteOrganisationnelle)
                .filter(Objects::nonNull).map(u -> u.getId()).collect(Collectors.toSet());

        Set<Permissions> regis = EnumSet.noneOf(Permissions.class);
        Map<Permissions, String> accordes = new EnumMap<>(Permissions.class);
        for (CircuitEnService circuit : circuitsApplicables(compteId)) {
            List<Designation> designes = designations.get(circuit.id());
            if (designes == null) {
                continue;
            }
            Permissions droit = DroitsDeCreation.pour(circuit.entite()).orElseThrow();
            regis.add(droit);
            if (designes.stream().anyMatch(d -> compteId.equals(d.compteId())
                    || (d.posteId() != null && sesPostes.contains(d.posteId()))
                    || (d.uniteId() != null && sesUnites.contains(d.uniteId())))) {
                accordes.put(droit, circuit.intitule());
                DroitsDeCreation.consultation(circuit.entite())
                        .forEach(lecture -> accordes.putIfAbsent(lecture, circuit.intitule()));
            }
        }
        return new Effet(regis, accordes);
    }

    /** Pour chaque type d'entité, le circuit que suivrait une création faite par ce compte. */
    private Collection<CircuitEnService> circuitsApplicables(UUID compteId) {
        UUID unite = employes.findByUtilisateurId(compteId)
                .map(e -> e.getUniteOrganisationnelle() == null ? null : e.getUniteOrganisationnelle().getId())
                .orElse(null);
        Map<String, CircuitEnService> parEntite = new HashMap<>();
        for (CircuitEnService circuit : lanceurs.circuitsEnService()) {
            if (DroitsDeCreation.pour(circuit.entite()).isPresent()
                    && (circuit.uniteId() == null || circuit.uniteId().equals(unite))) {
                parEntite.merge(circuit.entite(), circuit, (a, b) -> a.uniteId() != null ? a : b);
            }
        }
        return parEntite.values();
    }
}

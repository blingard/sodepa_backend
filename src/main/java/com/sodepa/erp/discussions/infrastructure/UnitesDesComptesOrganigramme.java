package com.sodepa.erp.discussions.infrastructure;

import com.sodepa.erp.discussions.application.UnitesDesComptes;
import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Lit les membres d'une unité dans les affectations en cours. */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UnitesDesComptesOrganigramme implements UnitesDesComptes {

    private final EmployeRepository employes;
    private final PostesOccupes postesOccupes;
    private final UniteOrganisationnelleRepository unites;

    @Override
    public Map<UUID, String> duCompte(UUID compte) {
        return employes.findByUtilisateurId(compte)
                .map(e -> postesOccupes.postesEnCours(e.getId()).stream()
                        .map(PosteEntity::getUniteOrganisationnelle)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toMap(UniteOrganisationnelleEntity::getId,
                                UniteOrganisationnelleEntity::getIntitule, (a, b) -> a)))
                .orElse(Map.of());
    }

    @Override
    public Set<UUID> membres(UUID unite) {
        return postesOccupes.comptesDeLUnite(unite);
    }

    @Override
    public Map<UUID, String> intitules(Collection<UUID> ids) {
        return unites.findAllById(ids).stream().collect(Collectors.toMap(UniteOrganisationnelleEntity::getId,
                UniteOrganisationnelleEntity::getIntitule));
    }
}

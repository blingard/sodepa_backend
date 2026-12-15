package com.sodepa.erp.messagerie.infrastructure;

import com.sodepa.erp.messagerie.application.PostesDuCompte;
import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Les postes du compte, lus dans les affectations actives de son employé. */
@Component
@RequiredArgsConstructor
public class PostesDuCompteOrganigramme implements PostesDuCompte {

    private final EmployeRepository employes;
    private final PostesOccupes postesOccupes;

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> occupes(UUID utilisateurId) {
        if (utilisateurId == null) {
            return Set.of();
        }
        return employes.findByUtilisateurId(utilisateurId)
                .map(e -> postesOccupes.postesEnCours(e.getId()).stream()
                        .map(PosteEntity::getId)
                        .collect(Collectors.toUnmodifiableSet()))
                .orElse(Set.of());
    }
}

package com.sodepa.erp.budgetaire.depense.infrastructure.adapter;

import com.sodepa.erp.authorisation.infrastructure.repo.ProfilPosteRepository;
import com.sodepa.erp.budgetaire.structure.infrastructure.entities.StructureBudgetaireEntity;
import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Qui prévenir d'une dépense : les occupants actuels des postes de la procédure. */
@Component
@RequiredArgsConstructor
public class DestinatairesBudget {

    public static final String POSTE_DG = "POSTE_DG";
    public static final String POSTE_DAF = "POSTE_DIRECTEUR_DAF";
    public static final String POSTE_SDFBM = "POSTE_SD_FBM";
    public static final String POSTE_CHEF_BUDGET = "POSTE_CHEF_BUDGET";
    public static final String POSTE_CHEF_FINANCIER = "POSTE_CHEF_FIN";
    public static final String POSTE_CHEF_COMPTABLE = "POSTE_CHEF_COMPTA";
    public static final String POSTE_CHEF_MARCHES = "POSTE_CHEF_MARCHES";

    private final PosteRepository posteRepository;
    private final ProfilPosteRepository profilPosteRepository;
    private final PostesOccupes postesOccupes;

    /** Comptes des occupants de ces postes ; un poste vacant ou inconnu ne donne personne. */
    public Set<UUID> postes(String... codes) {
        Set<UUID> comptes = new HashSet<>();
        for (String code : codes) {
            posteRepository.findByCodePoste(code).ifPresent(p -> comptes.addAll(occupants(p.getId())));
        }
        return comptes;
    }

    /** Occupants des postes dont un profil donne cette habilitation : ceux qui peuvent faire ce qui reste à faire. */
    public Set<UUID> detenteurs(Permissions permission) {
        return profilPosteRepository.postesHabilites(permission).stream().flatMap(p -> occupants(p).stream())
                .collect(Collectors.toSet());
    }

    /** Ordonnateur de la structure : le DG ou le directeur de l'unité. */
    public Set<UUID> ordonnateur(StructureBudgetaireEntity structure) {
        return occupants(structure.getOrdonnateurPosteId());
    }

    /** Service qui vise et engage pour la structure : le SB ou le CSAFC de l'unité. */
    public Set<UUID> serviceEngagement(StructureBudgetaireEntity structure) {
        return postesOccupes.comptesDeLUnite(structure.getServiceEngagementUniteId());
    }

    /** Compte d'un utilisateur désigné par son identifiant de session. */
    public static Set<UUID> compte(String identifiant) {
        try {
            return identifiant == null ? Set.of() : Set.of(UUID.fromString(identifiant));
        } catch (IllegalArgumentException e) {
            return Set.of();
        }
    }

    private Set<UUID> occupants(UUID posteId) {
        return postesOccupes.titulaires(posteId).stream().map(EmployeEntity::getUtilisateur).filter(Objects::nonNull)
                .map(UtilisateurEntity::getId).collect(Collectors.toSet());
    }
}

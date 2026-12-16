package com.sodepa.erp.workflow.application;

import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowMetierRepository;
import com.sodepa.erp.workflow.presentation.responses.ReferentielCircuitsResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Collator;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Listes à choix de l'éditeur de circuit : opérations métier, unités, postes
 * (avec leurs titulaires), comptes actifs et permissions. Les volumes sont
 * faibles (quelques dizaines de chaque) : tout part en un appel.
 * <p>
 * Ouvert à qui consulte, crée ou modifie un circuit, sans exiger la lecture de
 * l'organigramme ni des fiches utilisateur : l'éditeur n'en montre que les noms.
 * </p>
 */
@Service
@RequiredArgsConstructor
public class ReferentielCircuitsService {

    private static final Collator ORDRE_FRANCAIS = Collator.getInstance(Locale.FRENCH);

    private final UtilsService utilsService;
    private final WorkflowMetierRepository metiers;
    private final UniteOrganisationnelleRepository unites;
    private final PosteRepository postes;
    private final PostesOccupes postesOccupes;
    private final UserRepository comptes;
    private final com.sodepa.erp.workflow.application.creation.CatalogueEntitesCircuit catalogueEntites;
    private final com.sodepa.erp.workflow.application.operations.CatalogueOperations catalogueOperations;

    @Transactional(readOnly = true)
    public ReferentielCircuitsResponse referentiel() {
        utilsService.hasPermission(Permissions.WORKFLOW_CIRCUIT_LIRE);
        List<ReferentielCircuitsResponse.Metier> listeMetiers = metiers.findAll().stream()
                .map(m -> new ReferentielCircuitsResponse.Metier(m.getId(), m.getCode(), m.getTitle(), m.getDomain(), m.isActive()))
                .sorted(Comparator.comparing(m -> Objects.toString(m.titre(), m.code()), ORDRE_FRANCAIS))
                .toList();
        List<ReferentielCircuitsResponse.Unite> listeUnites = unites.findAll().stream()
                .map(u -> new ReferentielCircuitsResponse.Unite(u.getId(), u.getCode(), u.getIntitule()))
                .sorted(Comparator.comparing(u -> Objects.toString(u.intitule(), ""), ORDRE_FRANCAIS))
                .toList();
        List<ReferentielCircuitsResponse.Poste> listePostes = postes.findAll().stream()
                .map(this::poste)
                .sorted(Comparator.comparing(p -> Objects.toString(p.intitule(), ""), ORDRE_FRANCAIS))
                .toList();
        List<ReferentielCircuitsResponse.Compte> listeComptes = comptes.findAll().stream()
                .filter(UtilisateurEntity::isActif)
                .map(c -> new ReferentielCircuitsResponse.Compte(c.getId(), c.getUsername(), nomComplet(c)))
                .sorted(Comparator.comparing(ReferentielCircuitsResponse.Compte::nomComplet, ORDRE_FRANCAIS))
                .toList();
        List<ReferentielCircuitsResponse.Permission> listePermissions = Arrays.stream(Permissions.values())
                .map(p -> new ReferentielCircuitsResponse.Permission(p.name(), p.description()))
                .toList();
        List<com.sodepa.erp.workflow.presentation.responses.EntiteCircuitResponse> listeEntites = catalogueEntites.lister().stream()
                .map(e -> new com.sodepa.erp.workflow.presentation.responses.EntiteCircuitResponse(e.code(), e.libelle(),
                        e.module(), e.domaine(), e.speciale(), catalogueEntites.estCreable(e.code()),
                        !com.sodepa.erp.workflow.application.creation.CatalogueEntitesCircuit.TOUS_TYPES.equals(e.code()),
                        com.sodepa.erp.workflow.application.lanceurs.DroitsDeCreation.pour(e.code()).isPresent()))
                .toList();
        List<ReferentielCircuitsResponse.Operation> listeOperations = catalogueOperations.toutes().values().stream()
                .map(o -> new ReferentielCircuitsResponse.Operation(o.regle().operation(), o.regle().libelle()))
                .sorted(Comparator.comparing(ReferentielCircuitsResponse.Operation::libelle, ORDRE_FRANCAIS))
                .toList();
        return new ReferentielCircuitsResponse(listeMetiers, listeUnites, listePostes, listeComptes, listePermissions,
                listeEntites, listeOperations);
    }

    private ReferentielCircuitsResponse.Poste poste(PosteEntity poste) {
        List<String> titulaires = postesOccupes.titulaires(poste.getId()).stream()
                .map(e -> (Objects.toString(e.getPrenom(), "") + " " + Objects.toString(e.getNom(), "")).trim())
                .filter(nom -> !nom.isEmpty())
                .toList();
        return new ReferentielCircuitsResponse.Poste(poste.getId(), poste.getCodePoste(), poste.getIntitule(),
                poste.getUniteOrganisationnelle() != null ? poste.getUniteOrganisationnelle().getIntitule() : null,
                titulaires);
    }

    private static String nomComplet(UtilisateurEntity compte) {
        String nom = (Objects.toString(compte.getPrenom(), "") + " " + Objects.toString(compte.getNom(), "")).trim();
        return nom.isEmpty() ? compte.getUsername() : nom;
    }
}

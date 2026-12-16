package com.sodepa.erp.workflow.application.lanceurs;

import com.sodepa.erp.authorisation.infrastructure.entities.RegleSodEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.RegleSodRepository;
import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.UserManagementEnginePort;
import com.sodepa.erp.workflow.application.creation.CatalogueEntitesCircuit;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowLanceurEntity;
import com.sodepa.erp.workflow.presentation.requests.LanceurRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Désigner qui lance un circuit : ce qu'on peut désigner, et ce que la
 * désignation ne doit pas provoquer.
 */
@Component
@RequiredArgsConstructor
public class ReglesLanceurs {

    private final PosteRepository postes;
    private final UserRepository comptes;
    private final UniteOrganisationnelleRepository unites;
    private final EmployeRepository employes;
    private final PostesOccupes postesOccupes;
    private final RegleSodRepository reglesSod;
    private final UserManagementEnginePort droits;
    private final CatalogueEntitesCircuit catalogue;

    /** Remplace les lanceurs du circuit ; une liste vide les retire tous. */
    public void remplacer(WorkflowDefinitionEntity circuit, List<LanceurRequest> demandes) {
        circuit.getLanceurs().clear();
        Set<UUID> deja = new HashSet<>();
        for (LanceurRequest demande : demandes) {
            List<UUID> cibles = demande == null ? List.of()
                    : Stream.of(demande.posteId(), demande.utilisateurId(), demande.uniteOrganisationnelleId())
                    .filter(Objects::nonNull).toList();
            if (cibles.size() != 1) {
                throw new RequeteInvalideException("LANCEUR_INVALIDE",
                        "Chaque lanceur désigne un poste, une personne ou une unité, un seul à la fois.");
            }
            if (!deja.add(cibles.getFirst())) {
                continue;
            }
            circuit.getLanceurs().add(WorkflowLanceurEntity.builder()
                    .id(UUID.randomUUID())
                    .workflowDefinition(circuit)
                    .poste(demande.posteId() == null ? null : postes.findById(demande.posteId())
                            .orElseThrow(() -> inconnu("Poste")))
                    .utilisateur(demande.utilisateurId() == null ? null : comptes.findById(demande.utilisateurId())
                            .orElseThrow(() -> inconnu("Compte")))
                    .uniteOrganisationnelle(demande.uniteOrganisationnelleId() == null ? null
                            : unites.findById(demande.uniteOrganisationnelleId()).orElseThrow(() -> inconnu("Unité")))
                    .build());
        }
    }

    /** Le circuit peut désigner ces lanceurs : son type s'y prête, et il les concerne. */
    public void verifier(WorkflowDefinitionEntity circuit) {
        if (circuit.getLanceurs().isEmpty()) {
            return;
        }
        if (DroitsDeCreation.pour(circuit.getEntite()).isEmpty()) {
            throw new RequeteInvalideException("LANCEURS_IMPOSSIBLES", "Un circuit sur « "
                    + catalogue.libelle(circuit.getEntite()) + " » ne désigne pas qui le lance.");
        }
        UniteOrganisationnelleEntity unite = circuit.getUniteOrganisationnelle();
        if (unite == null) {
            return;
        }
        for (WorkflowLanceurEntity lanceur : circuit.getLanceurs()) {
            if (!unite.getId().equals(uniteDe(lanceur))) {
                throw new RequeteInvalideException("LANCEUR_HORS_UNITE", "« " + libelle(lanceur)
                        + " » n'appartient pas à « " + unite.getIntitule()
                        + " », la seule unité qui suit ce circuit.");
            }
        }
    }

    /**
     * Avant d'entrer en service, quand les droits vont changer : chaque compte
     * désigné peut agir, et n'y gagne pas un cumul interdit.
     *
     * @throws ConflitMetierException {@code LANCEUR_INACTIF} ou {@code CONFLIT_SOD}
     */
    public void verifierMiseEnService(WorkflowDefinitionEntity circuit) {
        if (circuit.getLanceurs().isEmpty()) {
            return;
        }
        Set<Permissions> recus = new LinkedHashSet<>();
        recus.add(DroitsDeCreation.pour(circuit.getEntite()).orElseThrow());
        recus.addAll(DroitsDeCreation.consultation(circuit.getEntite()));
        for (WorkflowLanceurEntity lanceur : circuit.getLanceurs()) {
            if (lanceur.getUtilisateur() != null && !lanceur.getUtilisateur().isActif()) {
                throw new ConflitMetierException("LANCEUR_INACTIF", "Le compte de « " + libelle(lanceur)
                        + " » est désactivé : il ne pourrait pas lancer ce circuit.");
            }
        }
        List<RegleSodEntity> regles = reglesSod.findByActifTrueOrderByCodeRegleAsc().stream()
                .filter(r -> r.isBloquant() && recus.stream().anyMatch(droit -> incompatible(r, droit) != null))
                .toList();
        if (regles.isEmpty()) {
            return;
        }
        Map<UUID, UtilisateurEntity> designes = new LinkedHashMap<>();
        circuit.getLanceurs().stream().flatMap(this::comptesDe).forEach(c -> designes.putIfAbsent(c.getId(), c));
        for (UtilisateurEntity compte : designes.values()) {
            Set<Permissions> actuels = droits.resolveEffectivePermissions(compte.getId());
            recus.stream().filter(droit -> !actuels.contains(droit))
                    .forEach(droit -> refuserCumul(compte, actuels, droit, regles));
        }
    }

    private static void refuserCumul(UtilisateurEntity compte, Set<Permissions> actuels, Permissions droit,
                                     List<RegleSodEntity> regles) {
        for (RegleSodEntity regle : regles) {
            String autre = incompatible(regle, droit);
            if (actuels.stream().anyMatch(p -> p.name().equals(autre))) {
                Map<String, Object> details = new LinkedHashMap<>();
                details.put("regle", regle.getCodeRegle());
                details.put("cible", nom(compte));
                details.put("elementA", droit.name());
                details.put("elementB", autre);
                throw new ConflitMetierException("CONFLIT_SOD", nom(compte) + " ne peut pas lancer ce circuit : "
                        + "la règle « " + regle.getLibelle() + " » interdit ce cumul avec ses droits actuels.", details);
            }
        }
    }

    /** Nom d'un lanceur à l'écran : intitulé du poste ou de l'unité, nom de la personne. */
    public static String libelle(WorkflowLanceurEntity lanceur) {
        if (lanceur.getPoste() != null) {
            return lanceur.getPoste().getIntitule();
        }
        if (lanceur.getUtilisateur() != null) {
            return nom(lanceur.getUtilisateur());
        }
        return lanceur.getUniteOrganisationnelle().getIntitule();
    }

    private static String nom(UtilisateurEntity compte) {
        String nom = (Objects.toString(compte.getPrenom(), "") + " " + Objects.toString(compte.getNom(), "")).trim();
        return nom.isEmpty() ? compte.getUsername() : nom;
    }

    /** L'autre permission de la règle, si elle interdit de la cumuler avec ce droit. */
    private static String incompatible(RegleSodEntity regle, Permissions droit) {
        if ("PROFIL_VS_PROFIL".equalsIgnoreCase(regle.getTypeIncompatibilite())
                || regle.getElementA() == null || regle.getElementB() == null) {
            return null;
        }
        if (droit.name().equalsIgnoreCase(regle.getElementA())) {
            return regle.getElementB().toUpperCase();
        }
        return droit.name().equalsIgnoreCase(regle.getElementB()) ? regle.getElementA().toUpperCase() : null;
    }

    private UUID uniteDe(WorkflowLanceurEntity lanceur) {
        UniteOrganisationnelleEntity unite;
        if (lanceur.getPoste() != null) {
            unite = lanceur.getPoste().getUniteOrganisationnelle();
        } else if (lanceur.getUtilisateur() != null) {
            unite = employes.findByUtilisateurId(lanceur.getUtilisateur().getId())
                    .map(EmployeEntity::getUniteOrganisationnelle).orElse(null);
        } else {
            unite = lanceur.getUniteOrganisationnelle();
        }
        return unite == null ? null : unite.getId();
    }

    /** Les comptes que ce lanceur désigne aujourd'hui. */
    private Stream<UtilisateurEntity> comptesDe(WorkflowLanceurEntity lanceur) {
        if (lanceur.getUtilisateur() != null) {
            return Stream.of(lanceur.getUtilisateur());
        }
        Stream<PosteEntity> concernes = lanceur.getPoste() != null ? Stream.of(lanceur.getPoste())
                : postes.findByUniteOrganisationnelleId(lanceur.getUniteOrganisationnelle().getId()).stream();
        return concernes.flatMap(p -> postesOccupes.titulaires(p.getId()).stream())
                .map(EmployeEntity::getUtilisateur)
                .filter(Objects::nonNull);
    }

    private static RequeteInvalideException inconnu(String quoi) {
        return new RequeteInvalideException("LANCEUR_INCONNU", quoi + " introuvable : choisissez un autre lanceur.");
    }
}

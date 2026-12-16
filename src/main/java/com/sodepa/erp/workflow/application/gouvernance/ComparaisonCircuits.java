package com.sodepa.erp.workflow.application.gouvernance;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.workflow.application.creation.CatalogueEntitesCircuit;
import com.sodepa.erp.workflow.application.lanceurs.ReglesLanceurs;
import com.sodepa.erp.workflow.application.operations.CatalogueOperations;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowEtapeActeurDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowEtapeDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowDefinitionRepository;
import com.sodepa.erp.workflow.presentation.requests.CreerWorkflowDefinitionRequest.CreerActeurDefinitionRequest;
import com.sodepa.erp.workflow.presentation.requests.CreerWorkflowDefinitionRequest.CreerEtapeDefinitionRequest;
import com.sodepa.erp.workflow.presentation.requests.LanceurRequest;
import com.sodepa.erp.workflow.presentation.requests.ModifierWorkflowDefinitionRequest;
import com.sodepa.erp.workflow.presentation.responses.ComparaisonCircuitResponse;
import com.sodepa.erp.workflow.presentation.responses.ComparaisonCircuitResponse.Changement;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Met côte à côte le circuit en service et ce qu'en propose une demande de
 * gouvernance, en clair, pour que son valideur sache ce qu'il approuve.
 */
@Component
@RequiredArgsConstructor
public class ComparaisonCircuits {

    private static final String RIEN = "—";
    private static final String PEUVENT_LANCER = "Peuvent lancer";
    private static final String TOUS_AVEC_LE_DROIT = "Quiconque a le droit de créer";

    private final WorkflowDefinitionRepository definitions;
    private final CatalogueEntitesCircuit catalogueEntites;
    private final CatalogueOperations catalogueOperations;
    private final PosteRepository postes;
    private final UserRepository comptes;
    private final EmployeRepository employes;
    private final UniteOrganisationnelleRepository unites;
    private final ObjectMapper objectMapper;

    /**
     * Comparaison d'une demande portée par ces données de dossier
     * ({@code operation}, {@code arguments}), si c'est une demande sur un circuit.
     */
    public Optional<ComparaisonCircuitResponse> comparer(Map<String, Object> donnees) {
        String operation = CatalogueOperations.codeDe(donnees).orElse(null);
        if (operation == null || !GouvernanceCircuits.OPERATIONS.contains(operation)
                || !(donnees.get("arguments") instanceof List<?> arguments) || arguments.size() < 2) {
            return Optional.empty();
        }
        UUID circuitId;
        try {
            circuitId = UUID.fromString(String.valueOf(arguments.get(0)));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        Integer versionDemandee = arguments.get(1) instanceof Number n ? n.intValue() : null;
        Optional<WorkflowDefinitionEntity> trouve = definitions.findById(circuitId);
        if (trouve.isEmpty()) {
            return Optional.empty();
        }
        WorkflowDefinitionEntity def = trouve.get();
        List<Changement> changements = switch (operation) {
            case GouvernanceCircuits.ACTIVER -> miseEnService(def);
            case GouvernanceCircuits.DESACTIVER -> List.of(new Changement("État", etat(def), "Hors service"));
            default -> arguments.size() > 2
                    ? modification(def, objectMapper.convertValue(arguments.get(2), ModificationCircuit.class))
                    : List.of();
        };
        return Optional.of(new ComparaisonCircuitResponse(operation, def.getId(), def.getCodeCircuit(),
                def.getIntitule(), versionDemandee, def.getVersion(),
                versionDemandee != null && !versionDemandee.equals(def.getVersion()), changements));
    }

    private static String etat(WorkflowDefinitionEntity def) {
        return def.isActif() ? "En service" : "Brouillon";
    }

    /** Le valideur voit qui recevra le droit de lancer : la mise en service le donne. */
    private static List<Changement> miseEnService(WorkflowDefinitionEntity def) {
        List<Changement> lignes = new ArrayList<>();
        lignes.add(new Changement("État", etat(def), "En service"));
        if (!def.getLanceurs().isEmpty()) {
            lignes.add(new Changement(PEUVENT_LANCER, TOUS_AVEC_LE_DROIT, lanceurs(def)));
        }
        return lignes;
    }

    private static String lanceurs(WorkflowDefinitionEntity def) {
        return def.getLanceurs().isEmpty() ? TOUS_AVEC_LE_DROIT : def.getLanceurs().stream()
                .map(l -> decrireLanceur(l.getPoste() != null, l.getUtilisateur() != null, ReglesLanceurs.libelle(l)))
                .sorted().collect(Collectors.joining(", "));
    }

    private String lanceurs(List<LanceurRequest> demandes) {
        return demandes.isEmpty() ? TOUS_AVEC_LE_DROIT : demandes.stream().map(l -> decrireLanceur(
                        l.posteId() != null, l.utilisateurId() != null,
                        l.posteId() != null ? postes.findById(l.posteId()).map(p -> p.getIntitule()).orElse("?")
                                : l.utilisateurId() != null ? comptes.findById(l.utilisateurId())
                                .map(u -> (Objects.toString(u.getPrenom(), "") + " " + Objects.toString(u.getNom(), "")).trim()).orElse("?")
                                : unites.findById(l.uniteOrganisationnelleId()).map(u -> u.getIntitule()).orElse("?")))
                .distinct().sorted().collect(Collectors.joining(", "));
    }

    private static String decrireLanceur(boolean poste, boolean compte, String nom) {
        return (poste ? "poste " : compte ? "" : "unité ") + nom;
    }

    private List<Changement> modification(WorkflowDefinitionEntity def, ModificationCircuit modification) {
        if (modification == null) {
            return List.of();
        }
        if (modification.circuit() == null) {
            return bascule(def, modification);
        }
        ModifierWorkflowDefinitionRequest p = modification.circuit();
        List<Changement> lignes = new ArrayList<>();
        comparer(lignes, "Intitulé", def.getIntitule(), p.getIntitule());
        comparer(lignes, "Description", def.getDescription(), p.getDescription());
        if (p.getDomaine() != null) {
            comparer(lignes, "Domaine", nom(def.getDomaine()), nom(p.getDomaine()));
        }
        if (p.getEntite() != null) {
            comparer(lignes, "Porte sur", catalogueEntites.libelle(def.getEntite()),
                    catalogueEntites.libelle(CatalogueEntitesCircuit.normaliser(p.getEntite())));
        }
        if (p.getOperation() != null) {
            comparer(lignes, "Opération validée", libelleOperation(def.getOperation()),
                    libelleOperation(p.getOperation().isBlank() ? null : p.getOperation().trim()));
        }
        comparer(lignes, "Permission pour lancer", nom(def.getPermissionInitiatrice()), nom(p.getPermissionInitiatrice()));
        if (p.getLanceurs() != null) {
            comparer(lignes, PEUVENT_LANCER, lanceurs(def), lanceurs(p.getLanceurs()));
        }
        if (p.getUniteOrganisationnelleId() != null) {
            comparer(lignes, "Unité", def.getUniteOrganisationnelle() != null ? def.getUniteOrganisationnelle().getIntitule() : null,
                    unites.findById(p.getUniteOrganisationnelleId()).map(u -> u.getIntitule()).orElse(null));
        }
        if (p.getEtapes() != null) {
            Map<Integer, String> avant = new TreeMap<>();
            def.getEtapes().forEach(e -> avant.put(e.getOrdre(), decrire(e)));
            Map<Integer, String> apres = new TreeMap<>();
            p.getEtapes().forEach(e -> apres.put(e.getOrdre(), decrire(e)));
            java.util.SortedSet<Integer> rangs = new java.util.TreeSet<>(Comparator.nullsLast(Comparator.naturalOrder()));
            rangs.addAll(avant.keySet());
            rangs.addAll(apres.keySet());
            for (Integer rang : rangs) {
                comparer(lignes, "Étape " + rang, avant.get(rang), apres.get(rang));
            }
        }
        return lignes;
    }

    private List<Changement> bascule(WorkflowDefinitionEntity def, ModificationCircuit m) {
        WorkflowEtapeDefinitionEntity etape = def.getEtapes().stream()
                .filter(e -> e.getId().equals(m.etapeId())).findFirst().orElse(null);
        if (etape == null) {
            return List.of(new Changement("Étape", "Introuvable sur ce circuit", RIEN));
        }
        String nouvelEtat = Boolean.TRUE.equals(m.actif()) ? "Active" : "Inactive";
        if (m.acteurId() == null) {
            return List.of(new Changement("Étape " + etape.getOrdre() + " « " + etape.getIntitule() + " »",
                    etape.isActif() ? "Active" : "Inactive", nouvelEtat));
        }
        return etape.getActeurs().stream().filter(a -> a.getId().equals(m.acteurId())).findFirst()
                .map(a -> List.of(new Changement("Valideur « " + decrire(a) + " » (étape " + etape.getOrdre() + ")",
                        a.isActif() ? "Actif" : "Inactif", Boolean.TRUE.equals(m.actif()) ? "Actif" : "Inactif")))
                .orElse(List.of(new Changement("Valideur", "Introuvable sur cette étape", RIEN)));
    }

    private static void comparer(List<Changement> lignes, String element, String avant, String apres) {
        String a = vide(avant) ? null : avant.trim();
        String b = vide(apres) ? null : apres.trim();
        if (!Objects.equals(a, b)) {
            lignes.add(new Changement(element, a == null ? RIEN : a, b == null ? RIEN : b));
        }
    }

    private static boolean vide(String s) {
        return s == null || s.isBlank();
    }

    private static String nom(Enum<?> valeur) {
        return valeur == null ? null : valeur.name();
    }

    private String libelleOperation(String code) {
        return code == null ? null : catalogueOperations.operation(code).map(o -> o.regle().libelle()).orElse(code);
    }

    /** Une étape en une ligne : intitulé, valideurs, et ce qu'elle crée. */
    private String decrire(WorkflowEtapeDefinitionEntity e) {
        String valideurs = e.getActeurs().stream()
                .map(a -> decrire(a) + (a.isActif() ? "" : " (inactif)"))
                .sorted().collect(Collectors.joining(", "));
        return ligneEtape(e.getIntitule(), e.isActif(), valideurs, e.getEntiteACreer());
    }

    private String decrire(CreerEtapeDefinitionRequest e) {
        String valideurs = Optional.ofNullable(e.getActeurs()).orElse(List.of()).stream()
                .map(a -> decrire(a) + (Boolean.FALSE.equals(a.getActif()) ? " (inactif)" : ""))
                .sorted().collect(Collectors.joining(", "));
        return ligneEtape(e.getIntitule(), !Boolean.FALSE.equals(e.getActif()), valideurs, e.getEntiteACreer());
    }

    private String ligneEtape(String intitule, boolean actif, String valideurs, String entiteACreer) {
        StringBuilder s = new StringBuilder(Objects.toString(intitule, ""));
        if (!actif) {
            s.append(" (inactive)");
        }
        s.append(" — valideurs : ").append(valideurs.isEmpty() ? "aucun" : valideurs);
        if (entiteACreer != null) {
            s.append(" — crée : ").append(catalogueEntites.libelle(entiteACreer));
        }
        return s.toString();
    }

    private static String decrire(WorkflowEtapeActeurDefinitionEntity a) {
        if (a.getPoste() != null) {
            return "poste " + a.getPoste().getIntitule();
        }
        if (a.getUtilisateur() != null) {
            return (Objects.toString(a.getUtilisateur().getPrenom(), "") + " " + Objects.toString(a.getUtilisateur().getNom(), "")).trim();
        }
        if (a.getEmploye() != null) {
            return (Objects.toString(a.getEmploye().getPrenom(), "") + " " + Objects.toString(a.getEmploye().getNom(), "")).trim();
        }
        if (a.getUniteOrganisationnelle() != null) {
            return "unité " + a.getUniteOrganisationnelle().getIntitule();
        }
        return Objects.toString(a.getIntituleAction(), "?");
    }

    private String decrire(CreerActeurDefinitionRequest a) {
        if (a.getPosteId() != null) {
            return postes.findById(a.getPosteId()).map(p -> "poste " + p.getIntitule()).orElse("poste inconnu");
        }
        if (a.getUtilisateurId() != null) {
            return comptes.findById(a.getUtilisateurId())
                    .map(u -> (Objects.toString(u.getPrenom(), "") + " " + Objects.toString(u.getNom(), "")).trim())
                    .orElse("compte inconnu");
        }
        if (a.getEmployeId() != null) {
            return employes.findById(a.getEmployeId())
                    .map(u -> (Objects.toString(u.getPrenom(), "") + " " + Objects.toString(u.getNom(), "")).trim())
                    .orElse("agent inconnu");
        }
        if (a.getUniteOrganisationnelleId() != null) {
            return unites.findById(a.getUniteOrganisationnelleId()).map(u -> "unité " + u.getIntitule()).orElse("unité inconnue");
        }
        return Objects.toString(a.getIntituleAction(), "?");
    }
}

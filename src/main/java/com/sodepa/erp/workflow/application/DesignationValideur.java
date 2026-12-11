package com.sodepa.erp.workflow.application;

import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.UserManagementEnginePort;
import com.sodepa.erp.workflow.infrastructure.entities.StrategieAssignation;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowEtapeActeurDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowInstanceEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Désigne le valideur d'une étape. <b>Le poste est prioritaire</b> : la tâche
 * revient au poste, et la personne n'est que celle qui l'occupe aujourd'hui.
 * Une personne nommée ne compte que si aucun poste n'est indiqué.
 *
 * <p>Un poste est reconnu par son code exact, jamais par ressemblance. S'il est
 * vacant, ou si son titulaire est l'auteur de la demande ou n'a pas le droit de
 * décider, la tâche remonte au poste supérieur.</p>
 */
@Component
@RequiredArgsConstructor
public class DesignationValideur {

    private static final String PREFIXE = "POSTE_";

    /** Noms de fonction employés par les circuits livrés, et code du poste correspondant. */
    private static final Map<String, String> FONCTIONS = Map.ofEntries(
            Map.entry("DIRECTEUR_GENERAL", "POSTE_DG"),
            Map.entry("SOUS_DIRECTEUR_COMMERCIAL", "POSTE_SD_COMM"),
            Map.entry("SOUS_DIRECTEUR_FINANCES", "POSTE_SD_FBM"),
            Map.entry("SOUS_DIRECTEUR_RH", "POSTE_SD_RH"),
            Map.entry("SOUS_DIRECTEUR_TECHNIQUE", "POSTE_SD_TECH"),
            Map.entry("CHEF_DIVISION_DCAI", "POSTE_CHEF_DCAI"),
            Map.entry("CHEF_DIVISION_DPD", "POSTE_CHEF_DPD"),
            Map.entry("CHEF_CELLULE_INFORMATIQUE", "POSTE_CHEF_CI"),
            Map.entry("CHEF_SERVICE_BUDGET", "POSTE_CHEF_BUDGET"),
            Map.entry("CHEF_SERVICE_COMPTABLE", "POSTE_CHEF_COMPTA"),
            Map.entry("CHEF_SERVICE_FINANCIER", "POSTE_CHEF_FIN"),
            Map.entry("CHEF_SERVICE_MARCHES", "POSTE_CHEF_MARCHES"),
            Map.entry("CHEF_SERVICE_PATRIMOINE", "POSTE_CHEF_MARCHES"),
            Map.entry("CHEF_SERVICE_PATURAGE", "POSTE_CHEF_PATURAGE"),
            Map.entry("CHEF_SERVICE_RANCHS", "POSTE_CHEF_RANCHS"),
            Map.entry("CHEF_SERVICE_TRANSFORMATION", "POSTE_CHEF_TRANSFO"),
            Map.entry("CHEF_STATION_JAKIRI", "POSTE_CHEF_STAT_JAKIRI"),
            Map.entry("CHEF_BRIGADE_MAINTENANCE", "POSTE_BRIG_MAINT"),
            Map.entry("ATTACHE_QHSE", "POSTE_QHSE"));

    /** Fonctions qui existent sur chaque site : le poste dépend de l'unité de l'auteur. */
    private static final Map<String, String> FONCTIONS_DE_SITE = Map.of(
            "DIRECTEUR_RANCH", "RANCH_",
            "DIRECTEUR_ABATTOIR", "ABAT_");

    private final PostesOccupes postesOccupes;
    private final PosteRepository postes;
    private final EmployeRepository employes;
    private final UserRepository comptes;
    private final UserManagementEnginePort droits;

    /**
     * @param poste    poste à qui revient la tâche ; {@code null} pour une personne sans poste
     * @param employe  occupant du poste, s'il a un dossier d'employé
     * @param compte   compte de l'occupant, à prévenir
     * @param remplace poste prévu par le circuit, si la tâche a dû remonter à un supérieur
     */
    public record Valideur(PosteEntity poste, EmployeEntity employe, UtilisateurEntity compte, PosteEntity remplace) {
    }

    /**
     * @param requises permissions sans lesquelles l'occupant du poste ne pourrait pas décider
     * @return vide si personne ne peut valider
     */
    public Optional<Valideur> designer(WorkflowInstanceEntity instance, WorkflowEtapeActeurDefinitionEntity acteur,
                                       Set<Permissions> requises) {
        UtilisateurEntity compteNomme = compteNomme(acteur);
        EmployeEntity nomme = employeNomme(acteur, compteNomme);

        PosteEntity prevu = posteIndique(instance, acteur);
        if (prevu == null && compteNomme == null) {
            prevu = posteHierarchique(instance, acteur.getStrategieAssignation());
        }
        if (prevu != null) {
            return occupantOuSuperieur(instance, prevu, nomme, requises);
        }
        if (compteNomme == null || !compteNomme.isActif() || estAuteur(instance, nomme, compteNomme)) {
            return Optional.empty();
        }
        PosteEntity posteDuNomme = nomme == null ? null : postesOccupes.posteActuel(nomme.getId()).orElse(null);
        return Optional.of(new Valideur(posteDuNomme, nomme, compteNomme, null));
    }

    /**
     * Vrai si l'auteur est lui-même l'autorité finale de l'étape : il occupe le
     * poste prévu ou l'un de ses supérieurs, avec le droit de décider, et
     * personne d'autre ne le peut. Le système valide alors l'étape à sa place.
     * À n'appeler que si {@link #designer} n'a trouvé personne.
     */
    public boolean auteurAutoriteFinale(WorkflowInstanceEntity instance, WorkflowEtapeActeurDefinitionEntity acteur,
                                        Set<Permissions> requises) {
        UtilisateurEntity auteur = instance.getInitiateur();
        if (auteur == null || !auteur.isActif()
                || !droits.resolveEffectivePermissions(auteur.getId()).containsAll(requises)) {
            return false;
        }
        UtilisateurEntity compteNomme = compteNomme(acteur);
        PosteEntity prevu = posteIndique(instance, acteur);
        if (prevu == null && compteNomme == null) {
            prevu = posteHierarchique(instance, acteur.getStrategieAssignation());
        }
        if (prevu == null) {
            return compteNomme != null && compteNomme.getId().equals(auteur.getId());
        }
        Set<UUID> vus = new HashSet<>();
        for (PosteEntity poste = prevu; poste != null && vus.add(poste.getId()); poste = poste.getPosteSuperieur()) {
            boolean occupe = postesOccupes.titulaires(poste.getId()).stream()
                    .anyMatch(e -> e.getUtilisateur() != null && e.getUtilisateur().getId().equals(auteur.getId()));
            if (occupe) {
                return true;
            }
        }
        return false;
    }

    private Optional<Valideur> occupantOuSuperieur(WorkflowInstanceEntity instance, PosteEntity prevu,
                                                   EmployeEntity nomme, Set<Permissions> requises) {
        Set<UUID> vus = new HashSet<>();
        for (PosteEntity poste = prevu; poste != null && vus.add(poste.getId()); poste = poste.getPosteSuperieur()) {
            Optional<EmployeEntity> occupant = postesOccupes.titulaires(poste.getId()).stream()
                    .filter(e -> e.getUtilisateur() != null && e.getUtilisateur().isActif())
                    .filter(e -> !estAuteur(instance, e, e.getUtilisateur()))
                    .filter(e -> droits.resolveEffectivePermissions(e.getUtilisateur().getId()).containsAll(requises))
                    // À égalité, min garde le premier : la personne nommée si elle occupe le poste, sinon le titulaire.
                    .min(Comparator.comparing((EmployeEntity e) -> nomme == null || !nomme.getId().equals(e.getId())));
            if (occupant.isPresent()) {
                PosteEntity remplace = poste.getId().equals(prevu.getId()) ? null : prevu;
                return Optional.of(new Valideur(poste, occupant.get(), occupant.get().getUtilisateur(), remplace));
            }
        }
        return Optional.empty();
    }

    /** Poste choisi sur l'étape, ou désigné par son code dans la valeur d'assignation. */
    private PosteEntity posteIndique(WorkflowInstanceEntity instance, WorkflowEtapeActeurDefinitionEntity acteur) {
        if (acteur.getPoste() != null) {
            return acteur.getPoste();
        }
        String valeur = acteur.getValeurAssignation();
        if (valeur == null || valeur.isBlank()) {
            return null;
        }
        String code = valeur.trim().toUpperCase(Locale.ROOT);
        String site = FONCTIONS_DE_SITE.get(code);
        if (site != null) {
            return posteDuSite(instance, site);
        }
        for (String essai : List.of(code, FONCTIONS.getOrDefault(code, code), PREFIXE + code)) {
            Optional<PosteEntity> poste = postes.findByCodePoste(essai);
            if (poste.isPresent()) {
                return poste.get();
            }
        }
        return null;
    }

    private PosteEntity posteDuSite(WorkflowInstanceEntity instance, String site) {
        EmployeEntity auteur = instance.getInitiateurEmploye();
        UniteOrganisationnelleEntity unite = auteur == null ? null : auteur.getUniteOrganisationnelle();
        Set<UUID> vues = new HashSet<>();
        for (; unite != null && vues.add(unite.getId()); unite = unite.getParent()) {
            if (unite.getCode() != null && unite.getCode().startsWith(site)) {
                return postes.findByCodePoste(PREFIXE + "DIR_" + unite.getCode()).orElse(null);
            }
        }
        return null;
    }

    /** Supérieur de l'auteur, selon la règle de l'étape. */
    private PosteEntity posteHierarchique(WorkflowInstanceEntity instance, StrategieAssignation strategie) {
        if (strategie == null || instance.getInitiateurEmploye() == null) {
            return null;
        }
        PosteEntity poste = postesOccupes.posteActuel(instance.getInitiateurEmploye().getId()).orElse(null);
        if (poste == null) {
            return null;
        }
        PosteEntity n1 = poste.getPosteSuperieur();
        return switch (strategie) {
            case MANAGER_N1 -> n1;
            // Sans N+2, l'auteur est assez haut placé pour que son N+1 valide.
            case MANAGER_N2 -> n1 == null || n1.getPosteSuperieur() == null ? n1 : n1.getPosteSuperieur();
            case RESPONSABLE_STRUCTURE -> responsable(poste);
            default -> null;
        };
    }

    private static PosteEntity responsable(PosteEntity depart) {
        Set<UUID> vus = new HashSet<>();
        PosteEntity poste = depart;
        while (vus.add(poste.getId()) && poste.getPosteSuperieur() != null
                && memeUnite(poste, poste.getPosteSuperieur())) {
            poste = poste.getPosteSuperieur();
        }
        return poste;
    }

    private static boolean memeUnite(PosteEntity a, PosteEntity b) {
        return a.getUniteOrganisationnelle() != null && b.getUniteOrganisationnelle() != null
                && a.getUniteOrganisationnelle().getId().equals(b.getUniteOrganisationnelle().getId());
    }

    /** Compte nommé sur l'étape ; dans un circuit ancien, nom de connexion exact en valeur d'assignation. */
    private UtilisateurEntity compteNomme(WorkflowEtapeActeurDefinitionEntity acteur) {
        if (acteur.getUtilisateur() != null) {
            return acteur.getUtilisateur();
        }
        if (acteur.getEmploye() != null) {
            return acteur.getEmploye().getUtilisateur();
        }
        String valeur = acteur.getValeurAssignation();
        return valeur == null || valeur.isBlank() ? null : comptes.findByUsername(valeur.trim()).orElse(null);
    }

    private EmployeEntity employeNomme(WorkflowEtapeActeurDefinitionEntity acteur, UtilisateurEntity compteNomme) {
        if (acteur.getEmploye() != null) {
            return acteur.getEmploye();
        }
        return compteNomme == null ? null : employes.findByUtilisateurId(compteNomme.getId()).orElse(null);
    }

    private static boolean estAuteur(WorkflowInstanceEntity instance, EmployeEntity employe, UtilisateurEntity compte) {
        return (instance.getInitiateur() != null && compte != null
                && instance.getInitiateur().getId().equals(compte.getId()))
                || (instance.getInitiateurEmploye() != null && employe != null
                && instance.getInitiateurEmploye().getId().equals(employe.getId()));
    }
}

package com.sodepa.erp.workflow.infrastructure.entities;

import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.utils.Permissions;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.*;

/**
 * Entité JPA représentant un modèle (définition) de circuit de validation dans l'ERP SODEPA.
 * <p>
 * Un modèle de workflow définit la séquence ordonnée d'étapes à franchir pour une opération métier donnée
 * et est rattaché à une unité organisationnelle propriétaire ({@link #uniteOrganisationnelle}).
 * </p>
 */
@Entity
@Table(name = "workflows_definitions", indexes = {
    @Index(name = "idx_wf_def_code", columnList = "code", unique = true),
    @Index(name = "idx_wf_def_domaine", columnList = "domaine"),
    @Index(name = "idx_wf_def_metier", columnList = "metier_id"),
    @Index(name = "idx_wf_def_unite", columnList = "unite_organisationnelle_id")
})
/**
 * Entité de persistance représentant `WorkflowDefinitionEntity` au sein du système ERP SODEPA.
 * Assure le stockage relationnel et la traçabilité des données du domaine.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WorkflowDefinitionEntity {
    /**
     * Préfixe du code d'identification métier, non persisté en base de données.
     */
    @Transient
    private static final String codePrefix = "WFD";

    public static String getPrefixeCode() {
        return codePrefix;
    }


    /**
     * Identifiant unique universel (UUID) de la définition de workflow.
     */
    @Id
    private UUID id;

    /**
     * Opération métier référencée (ex: RECRUITMENT, SERVICE_MEMO, BUDGET_COMMITMENT).
     * Permet la résolution dynamique du circuit sans code en dur.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "metier_id")
    private WorkflowMetierEntity metier;

    /**
     * Unité organisationnelle propriétaire de ce circuit de validation.
     * Chaque unité (Cellule Informatique, Cellule Comptabilité, Ranch Faro...) possède son propre circuit.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "unite_organisationnelle_id")
    private UniteOrganisationnelleEntity uniteOrganisationnelle;

    /**
     * Code fonctionnel unique et standardisé du circuit (ex: "WF-INFO-MEMO", "WF-COMPTA-MEMO").
     */
    @Column(nullable = false, unique = true, length = 60)
    private String code;

    /**
     * Intitulé lisible et explicite du circuit de validation pour les utilisateurs de l'ERP.
     */
    @Column(nullable = false, length = 150)
    private String intitule;

    /**
     * Description détaillée des objectifs métier, des seuils applicables et des services concernés.
     */
    @Column(columnDefinition = "TEXT", length = 1000)
    private String description;

    /**
     * Domaine d'application métier (Budget, RH, Achats, Ranches, Abattoirs, etc.).
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private WorkflowDomaine domaine;

    /**
     * Numéro de version du circuit de validation (incrémenté lors des modifications structurelles).
     */
    @Column(nullable = false)
    @Builder.Default
    private Integer version = 1;

    /**
     * Indicateur d'activation du circuit. Un circuit inactif ne peut plus recevoir de nouvelles instances.
     */
    @Column(nullable = false)
    @Builder.Default
    private boolean actif = true;

    /**
     * Permission exigée pour initier ce circuit en tant que Maker (ex. {@code CREATE_EMPLOYE}
     * pour le recrutement). Vide : tout compte actif peut l'initier (demande de congé, note de
     * frais). Elle remplace les listes de rôles et de postes, comparées par sous-chaînes au nom
     * d'utilisateur et à l'intitulé du poste : les droits se décident en base, par permission.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "permission_initiatrice", length = 100)
    private Permissions permissionInitiatrice;

    /**
     * Liste ordonnée des étapes constitutives du circuit de validation.
     */
    @Builder.Default
    @OneToMany(mappedBy = "workflowDefinition", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("ordre ASC")
    private List<WorkflowEtapeDefinitionEntity> etapes = new ArrayList<>();

    /**
     * Horodatage de création de cette définition de circuit dans l'ERP.
     */
    @Column(name = "date_creation", nullable = false)
    private Instant dateCreation;

    /**
     * Ajoute une étape en fin de circuit en maintenant la cohérence bidirectionnelle de la relation JPA,
     * puis recalcule les drapeaux de première/dernière étape.
     *
     * @param etape L'entité d'étape de workflow à rattacher à ce circuit.
     */
    public void addEtape(WorkflowEtapeDefinitionEntity etape) {
        if (this.etapes == null) {
            this.etapes = new ArrayList<>();
        }

        // Max sur TOUTES les étapes (y compris inactives) pour éviter les doublons d'ordre
        int maxOrdre = this.etapes.stream()
                .map(WorkflowEtapeDefinitionEntity::getOrdre)
                .filter(Objects::nonNull)
                .max(Integer::compareTo)
                .orElse(0);

        etape.setOrdre(maxOrdre + 1);
        etape.setActif(true);
        etape.setWorkflowDefinition(this);
        this.etapes.add(etape);

        recalculerBornes();
    }

    /**
     * Recalcule les drapeaux firstTaskOfStep / lastTaskOfStep : seules la première et la dernière
     * étape ACTIVES (selon l'ordre) portent respectivement chaque drapeau. À rappeler après tout
     * ajout, désactivation, suppression ou réordonnancement d'étape.
     */
    public void recalculerBornes() {
        if (this.etapes == null) {
            return;
        }
        List<WorkflowEtapeDefinitionEntity> actives = this.etapes.stream()
                .filter(WorkflowEtapeDefinitionEntity::isActif)
                .sorted(Comparator.comparingInt(WorkflowEtapeDefinitionEntity::getOrdre))
                .toList();

        this.etapes.forEach(e -> {
            e.setFirstTaskOfStep(false);
            e.setLastTaskOfStep(false);
        });

        if (!actives.isEmpty()) {
            actives.get(0).setFirstTaskOfStep(true);
            actives.get(actives.size() - 1).setLastTaskOfStep(true);
        }
    }

    /** Sépare le code d'un circuit archivé de sa version : {@code WF-X#v2-1a2b3c4d}. */
    private static final String MARQUE_ARCHIVE = "#";

    /** Code du circuit, le même pour toutes ses versions. */
    public String getCodeCircuit() {
        return estArchive() ? code.substring(0, code.indexOf(MARQUE_ARCHIVE)) : code;
    }

    /** Ancienne version, gardée pour les dossiers qui l'ont suivie. */
    public boolean estArchive() {
        return code != null && code.contains(MARQUE_ARCHIVE);
    }

    /** Retire cette version des circuits proposés ; ses dossiers en cours vont à leur terme. */
    public void archiver() {
        String suffixe = MARQUE_ARCHIVE + "v" + version + "-" + id.toString().substring(0, 8);
        code = code.substring(0, Math.min(code.length(), 60 - suffixe.length())) + suffixe;
        actif = false;
        metier = null;
    }
}

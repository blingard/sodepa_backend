package com.sodepa.erp.workflow.infrastructure.entities;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Ce qu'un circuit doit écrire à sa fin : une entité qu'un valideur a saisie
 * (CREATION), ou des champs qu'un valideur a modifiés sur l'entité du circuit
 * (MODIFICATION). Rien n'est écrit avant l'approbation finale ; un rejet
 * abandonne tout.
 */
@Entity
@Table(name = "workflows_operations_en_attente", indexes = {
    @Index(name = "idx_wf_op_attente_instance", columnList = "workflow_instance_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WorkflowOperationEnAttenteEntity {

    public enum Nature { CREATION, MODIFICATION }

    public enum Statut {
        /** Saisie, en attente de la fin du circuit. */
        EN_ATTENTE,
        /** Écrite à l'approbation finale. */
        EXECUTEE,
        /** Circuit d'essai : vérifiée, mais rien n'a été écrit. */
        SIMULEE,
        /** Circuit rejeté : rien n'a été écrit. */
        ABANDONNEE
    }

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "workflow_instance_id", nullable = false)
    private WorkflowInstanceEntity workflowInstance;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "etape_definition_id")
    private WorkflowEtapeDefinitionEntity etapeDefinition;

    /** Ordre de l'étape de saisie : les opérations s'exécutent dans cet ordre. */
    @Column(name = "ordre_etape", nullable = false)
    private Integer ordreEtape;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Nature nature;

    @Column(name = "type_entite", nullable = false, length = 60)
    private String typeEntite;

    /** Valeurs saisies, champ par champ (hors fichiers). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "donnees_json", columnDefinition = "jsonb")
    private Map<String, Object> donnees;

    /** Fichiers déposés en zone d'attente : champ → {objet, nom, type, taille}. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "fichiers_json", columnDefinition = "jsonb")
    private Map<String, Map<String, Object>> fichiers;

    @Column(name = "saisi_par_id")
    private UUID saisiParId;

    @Column(name = "saisi_par_nom", length = 200)
    private String saisiParNom;

    @Column(name = "date_saisie", nullable = false)
    private Instant dateSaisie;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Statut statut;

    /** Identifiant de l'entité créée (ou modifiée). */
    @Column(name = "entite_id", length = 100)
    private String entiteId;

    @Column(length = 1000)
    private String message;

    @Column(name = "date_execution")
    private Instant dateExecution;

    /** Clé métier normalisée de l'entité à créer : reconnaît les doublons en attente. */
    @Column(name = "cle_doublon", length = 500)
    private String cleDoublon;

    /** Pourquoi le valideur a maintenu sa création malgré une ressemblance. */
    @Column(name = "motif_doublon", length = 1000)
    private String motifDoublon;

    /** Fiches et demandes ressemblantes au moment du contrôle. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "ressemblances_json", columnDefinition = "jsonb")
    private java.util.List<Map<String, Object>> ressemblances;
}

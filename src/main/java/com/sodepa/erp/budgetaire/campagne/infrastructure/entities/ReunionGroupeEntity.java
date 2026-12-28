package com.sodepa.erp.budgetaire.campagne.infrastructure.entities;

import com.sodepa.erp.budgetaire.campagne.application.TypeReunion;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Réunion du groupe de travail : convocation, présences et compte rendu. */
@Entity
@Table(name = "budget_groupe_reunion")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class ReunionGroupeEntity {

    @Id
    private UUID id;

    @Column(name = "groupe_id", nullable = false, updatable = false)
    private UUID groupeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20, updatable = false)
    private TypeReunion type;

    @Column(name = "objet", nullable = false, length = 255)
    private String objet;

    @Column(name = "prevue_le", nullable = false)
    private Instant prevueLe;

    @Column(name = "lieu", nullable = false, length = 255)
    private String lieu;

    @Column(name = "ordre_du_jour", length = 4000)
    private String ordreDuJour;

    @Column(name = "convoquee_par", nullable = false, length = 100, updatable = false)
    private String convoqueePar;

    @Column(name = "convoquee_le", nullable = false, updatable = false)
    private Instant convoqueeLe;

    @Column(name = "compte_rendu", length = 8000)
    private String compteRendu;

    /** Auteur du compte rendu. */
    @Column(name = "tenue_par", length = 100)
    private String tenuePar;

    @Column(name = "tenue_le")
    private Instant tenueLe;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @ElementCollection
    @CollectionTable(name = "budget_groupe_presence", joinColumns = @JoinColumn(name = "reunion_id"))
    @Builder.Default
    private List<PresenceReunion> presences = new ArrayList<>();
}

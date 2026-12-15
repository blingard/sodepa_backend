package com.sodepa.erp.messagerie.infrastructure;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Le départ d'un titulaire de boîte personnelle : son compte a été désactivé.
 * Son courrier entrant va aux occupants actuels de ses postes, et le contenu
 * de sa boîte est copié chez eux ; puis la boîte est fermée et gardée.
 */
@Entity
@Table(name = "messagerie_departs", indexes = {
    @Index(name = "idx_messagerie_departs_boite", columnList = "boite_id"),
    @Index(name = "idx_messagerie_departs_statut", columnList = "statut")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DepartMessagerieEntity {

    public enum Statut {
        /** Copies en cours ou en attente d'un destinataire ; la boîte reste ouverte sur le serveur. */
        EN_COURS,
        /** Tout est copié, la boîte est fermée ; le courrier suit encore les occupants des postes. */
        TERMINE,
        /** Le compte a été réactivé : boîte rouverte, redirection retirée, copies gardées. */
        REVENU
    }

    @Id
    private UUID id;

    @Column(name = "boite_id", nullable = false)
    private UUID boiteId;

    @Column(name = "utilisateur_id", nullable = false)
    private UUID utilisateurId;

    @Column(nullable = false, length = 254)
    private String adresse;

    /** Nom du titulaire parti, pour le dossier « Archives — Nom ». */
    @Column(nullable = false, length = 200)
    private String nom;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Statut statut;

    /** Destinataires de la redirection en place, séparés par des virgules ; vide sans redirection. */
    @Column(length = 2000)
    private String redirection;

    @Column(name = "derniere_erreur", length = 500)
    private String derniereErreur;

    @Column(nullable = false)
    @Builder.Default
    private Integer tentatives = 0;

    @Column(name = "date_depart", nullable = false)
    private Instant dateDepart;

    @Column(name = "date_fin")
    private Instant dateFin;

    @Column(name = "date_modification", nullable = false)
    private Instant dateModification;

    @OneToMany(mappedBy = "depart", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("dateCreation ASC, id ASC")
    @Builder.Default
    private List<TransfertMessagerieEntity> transferts = new ArrayList<>();

    @Version
    private Long version;

    public void ajouter(TransfertMessagerieEntity transfert) {
        transfert.setDepart(this);
        transferts.add(transfert);
    }
}

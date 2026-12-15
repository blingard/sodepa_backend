package com.sodepa.erp.messagerie.infrastructure;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Une boîte de la messagerie professionnelle, telle que l'ERP la connaît : son
 * adresse, son titulaire, son état sur le serveur de mail et le mot de passe
 * d'application chiffré avec lequel l'ERP l'ouvre.
 */
@Entity
@Table(name = "messagerie_boites", indexes = {
    @Index(name = "idx_messagerie_boite_statut", columnList = "statut")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BoiteMessagerieEntity {

    public enum Type {
        /** Boîte d'un employé, lue par lui seul. */
        PERSONNELLE,
        /** Boîte de service, rattachée à des postes. */
        PARTAGEE
    }

    public enum Statut {
        /** Préparée par l'ERP, pas encore créée sur le serveur de mail. */
        A_CREER,
        /** Créée et ouverte. */
        ACTIVE,
        /** Fermée : plus de réception ni de connexion, contenu conservé. */
        FERMEE,
        /** La dernière tentative a échoué ; elle sera retentée. */
        EN_ERREUR
    }

    @Id
    private UUID id;

    /** Adresse complète, en minuscules. */
    @Column(nullable = false, unique = true, length = 254)
    private String adresse;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Type type;

    /** Titulaire d'une boîte personnelle ; vide pour une boîte partagée. */
    @Column(name = "utilisateur_id", unique = true)
    private UUID utilisateurId;

    @Column(name = "nom_affiche", nullable = false, length = 200)
    private String nomAffiche;

    /**
     * Postes rattachés à une boîte partagée : qui occupe l'un d'eux aujourd'hui
     * (titulaire, intérim, adjoint…) l'ouvre. Vide pour une boîte personnelle.
     */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "messagerie_boite_postes", joinColumns = @JoinColumn(name = "boite_id"))
    @Column(name = "poste_id", nullable = false)
    @Builder.Default
    private Set<UUID> postes = new HashSet<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Statut statut;

    @Column(name = "quota_mo", nullable = false)
    private Integer quotaMo;

    /** Mot de passe d'application de l'ERP, chiffré ({@code v1:…}) ; vide tant que la boîte n'est pas créée. */
    @Column(name = "secret_chiffre", columnDefinition = "text")
    private String secretChiffre;

    /** Dernière erreur du serveur de mail, lisible par un administrateur. */
    @Column(name = "derniere_erreur", length = 500)
    private String derniereErreur;

    @Column(name = "tentatives", nullable = false)
    @Builder.Default
    private Integer tentatives = 0;

    @Column(name = "date_creation", nullable = false)
    private Instant dateCreation;

    @Column(name = "date_modification", nullable = false)
    private Instant dateModification;

    @Version
    private Long version;
}

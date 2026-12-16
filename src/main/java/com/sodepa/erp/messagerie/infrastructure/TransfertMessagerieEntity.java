package com.sodepa.erp.messagerie.infrastructure;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * Une copie faite pour un départ : toute la boîte partie, chez l'occupant
 * d'un de ses postes ; ou, plus tard, l'archive déjà copiée chez un
 * intérimaire, déplacée chez le titulaire nommé ensuite.
 */
@Entity
@Table(name = "messagerie_transferts", indexes = {
    @Index(name = "idx_messagerie_transferts_depart", columnList = "depart_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TransfertMessagerieEntity {

    public enum Nature {
        /** Toute la boîte partie, copiée sous un dossier d'archives. */
        COPIE,
        /** Une archive déjà copiée, déplacée d'une boîte à une autre. */
        DEPLACEMENT
    }

    /** À quel titre le destinataire reçoit l'archive. */
    public enum Occupation {
        TITULAIRE,
        /** Intérim, adjoint, détachement : l'archive ira au titulaire quand il sera nommé. */
        INTERIM,
        /** Choisi par un administrateur. */
        ADMIN
    }

    public enum Statut {
        /** Pas encore de destinataire : poste vacant, ou départ sans poste. */
        EN_ATTENTE,
        /** Copie en cours. */
        EN_COPIE,
        /** Même destinataire qu'un autre transfert du départ : l'archive y est déjà copiée. */
        DOUBLON,
        /** Copie terminée. */
        COPIE,
        /** L'archive a été déplacée chez le titulaire par un transfert suivant. */
        REMPLACE,
        /** Arrêté : le compte est revenu avant la fin. */
        INTERROMPU;

        /** Transferts dont l'archive est (ou sera) chez leur destinataire. */
        public static final Set<Statut> EN_VIGUEUR = EnumSet.of(EN_COPIE, DOUBLON, COPIE);
    }

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "depart_id", nullable = false)
    @ToString.Exclude
    private DepartMessagerieEntity depart;

    /** Poste du titulaire parti dont l'occupant reçoit l'archive ; vide pour un départ sans poste. */
    @Column(name = "poste_id")
    private UUID posteId;

    @Column(name = "poste_libelle", length = 300)
    private String posteLibelle;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Nature nature;

    @Column(name = "boite_source_id", nullable = false)
    private UUID boiteSourceId;

    /** Dossier copié avec ses sous-dossiers ; vide pour toute la boîte. */
    @Column(name = "racine_source", length = 500)
    private String racineSource;

    @Column(name = "boite_cible_id")
    private UUID boiteCibleId;

    /** Dossier d'arrivée, choisi au début de la copie. */
    @Column(name = "racine_cible", length = 500)
    private String racineCible;

    /** Déplacement : l'archive est encore à retirer de la boîte de départ. */
    @Column(name = "source_a_supprimer", nullable = false)
    @Builder.Default
    private Boolean sourceASupprimer = false;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Occupation occupation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Statut statut;

    @Column(name = "avancement_dossier", length = 500)
    private String avancementDossier;

    @Column(name = "avancement_uid", nullable = false)
    @Builder.Default
    private Long avancementUid = 0L;

    @Column(nullable = false)
    @Builder.Default
    private Integer copies = 0;

    /** Taille de ce qui est copié, mesurée avant la copie. */
    @Column(name = "taille_octets")
    private Long tailleOctets;

    /** Ce qui a été ajouté au quota du destinataire pour que l'archive y tienne. */
    @Column(name = "quota_ajoute_mo")
    private Integer quotaAjouteMo;

    @Column(name = "derniere_erreur", length = 500)
    private String derniereErreur;

    @Column(nullable = false)
    @Builder.Default
    private Integer tentatives = 0;

    @Column(name = "date_creation", nullable = false)
    private Instant dateCreation;

    @Column(name = "date_modification", nullable = false)
    private Instant dateModification;

    @Column(name = "date_fin")
    private Instant dateFin;
}

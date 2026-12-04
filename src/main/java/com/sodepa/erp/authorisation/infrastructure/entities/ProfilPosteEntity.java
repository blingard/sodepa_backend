package com.sodepa.erp.authorisation.infrastructure.entities;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/**
 * Rattachement d'un profil fonctionnel à un poste budgété.
 * <p>
 * Les profils étaient attribués à des comptes nommés : le successeur d'un DG
 * n'héritait de rien, et l'ancien titulaire gardait ses droits après son
 * départ. Rattaché au poste, le profil suit la fonction : tout titulaire actif
 * du poste (et tout délégataire de ce titulaire) en reçoit les permissions, et
 * les perd à la fin de son affectation, sans intervention technique.
 * </p>
 * <p>
 * Le poste est référencé par son identifiant, sans association JPA, pour que
 * l'IAM ne charge pas l'organigramme à chaque résolution de droits.
 * </p>
 */
@Entity
@Table(name = "iam_profils_postes",
        uniqueConstraints = @UniqueConstraint(name = "uk_iam_profil_poste", columnNames = {"poste_id", "profil_id"}),
        indexes = @Index(name = "idx_iam_profil_poste_poste", columnList = "poste_id"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProfilPosteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "poste_id", nullable = false)
    private UUID posteId;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "profil_id", nullable = false)
    private ProfilFonctionnelEntity profil;

    @Column(name = "date_rattachement", nullable = false)
    private Instant dateRattachement;

    /** Utilisateur qui a rattaché le profil ; absent pour un rattachement fait au démarrage. */
    @Column(name = "rattache_par")
    private UUID rattachePar;
}

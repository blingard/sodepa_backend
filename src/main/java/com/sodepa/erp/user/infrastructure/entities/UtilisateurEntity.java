package com.sodepa.erp.user.infrastructure.entities;

import org.hibernate.annotations.ColumnDefault;
import com.sodepa.erp.workflow.application.creation.ReferenceCircuit;
import com.sodepa.erp.workflow.application.creation.NonModifiableParCircuit;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Entité représentant un utilisateur du système ERP SODEPA.
 * <p>
 * Centralise les identifiants IAM, le rattachement organisationnel,
 * l'état d'activation du compte, le statut MFA et les habilitations de sécurité.
 * </p>
 */
@Entity
@Table(name = "utilisateurs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UtilisateurEntity {
    /**
     * Préfixe du code d'identification métier, non persisté en base de données.
     */
    @Transient
    @Builder.Default
    private String codePrefix = "USR";

    public String getPrefixeCode() {
        return this.codePrefix;
    }

    public void setPrefixeCode(String prefixeCode) {
        this.codePrefix = prefixeCode;
    }


    /**
     * Identifiant technique unique de l'utilisateur.
     */
    @Id
    private UUID id;

    /**
     * Identifiant de connexion unique (nom d'utilisateur ou matricule).
     */
    @Column(unique = true, nullable = false, updatable = false)
    private String username;

    /**
     * Nom de famille de l'utilisateur.
     */
    @Column(nullable = false)
    private String nom;

    /**
     * Prénom de l'utilisateur.
     */
    @Column(nullable = false)
    private String prenom;

    /**
     * Adresse électronique professionnelle de notification et d'authentification.
     */
    @Column(unique = true, nullable = false)
    private String email;

    /**
     * Identifiant du compte dans le fournisseur d'identité externe (Keycloak / IAM).
     */
    @Column(unique = true, nullable = false)
    private UUID iam;

    /**
     * Chemin d'accès ou URL vers la photo de profil de l'utilisateur.
     */
    @NonModifiableParCircuit
    @Column(name = "photo_profile")
    private String photoProfile;

    /**
     * Indicateur d'activation du compte (true si actif, false si désactivé ou révoqué).
     */
    @Builder.Default
    @Column(nullable = false)
    @ColumnDefault("true")
    private boolean actif = true;

    /**
     * Identifiant de l'unité organisationnelle de rattachement principal (Direction, Service, Unité).
     */
    @Column(name = "unite_organisationnelle_id")
    @ReferenceCircuit("UNITE_ORGANISATIONNELLE")
    private UUID uniteOrganisationnelleId;

    /**
     * Indicateur d'activation de l'authentification multifacteur (MFA / OTP).
     */
    @Builder.Default
    @Column(name = "mfa_active", nullable = false)
    @ColumnDefault("false")
    private boolean mfaActive = false;

    /**
     * Nature du compte : celui d'un employé, ou un compte hors employé (US-HAB-001).
     * <p>
     * Fixée à la création, jamais réécrite : Hibernate ne la met pas à jour, et
     * un déclencheur de la base refuse tout changement (changelog 50.0). Les
     * droits du compte en dépendent (voir {@link NatureCompte}).
     * </p>
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "nature_compte", nullable = false, updatable = false, length = 20)
    private NatureCompte natureCompte;

    /**
     * Dernier jour d'accès d'un compte hors employé, inclus ; la revue nocturne
     * le désactive le lendemain. Obligatoire pour un compte hors employé, sauf
     * pour les comptes racines ; toujours vide pour le compte d'un employé, dont
     * l'accès suit le contrat.
     */
    @Column(name = "fin_acces")
    private LocalDate finAcces;

    /**
     * Statut de cycle de vie du compte utilisateur (ACTIF, SUSPENDU, EXPIRE, DESACTIVE_SORTIE_RH).
     */
    @Builder.Default
    @Column(name = "statut_compte", length = 30)
    @ColumnDefault("'ACTIF'")
    private String statutCompte = "ACTIF";

    /**
     * Numéros de téléphone de contact et d'envoi des codes SMS OTP.
     */
    @Builder.Default
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "utilisateur_telephones", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "telephone")
    private Set<String> telephones = new HashSet<>();

    /** Comptes d'amorçage, créés par les seeders et désactivés à la fin de l'initialisation. */
    public static final Set<String> COMPTES_RACINES = Set.of("admin_maker", "admin_checker");

    public boolean estCompteEmploye() {
        return natureCompte == NatureCompte.EMPLOYE;
    }

    public boolean estCompteRacine() {
        return username != null && COMPTES_RACINES.contains(username.toLowerCase(java.util.Locale.ROOT));
    }
}

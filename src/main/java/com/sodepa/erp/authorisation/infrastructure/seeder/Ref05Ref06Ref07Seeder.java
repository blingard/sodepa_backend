package com.sodepa.erp.authorisation.infrastructure.seeder;

import com.sodepa.erp.authorisation.application.IamGouvernanceService;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.RegleSodEntity;
import com.sodepa.erp.authorisation.infrastructure.repo.ProfilFonctionnelRepository;
import com.sodepa.erp.authorisation.infrastructure.repo.RegleSodRepository;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Seeder initialisant les Profils Fonctionnels SODEPA (F-REF-025 / RG-REF-018),
 * la Matrice de Séparation des Tâches (SoD — F-REF-027 / RG-REF-020 à 027) et le
 * rattachement des profils de gouvernance aux postes de direction (DG, DAF, SDRH).
 * <p>
 * Une fois créés, les profils appartiennent à l'administrateur de la SODEPA :
 * le seeder ne crée que les profils absents et ne touche jamais aux permissions
 * d'un profil existant. Il en allait autrement avant : chaque démarrage
 * rajoutait les permissions du code, et une permission retirée par
 * l'administrateur revenait au redémarrage suivant. Une permission nouvelle
 * destinée à un profil existant passe désormais par un changeSet Liquibase,
 * joué une seule fois, ou par l'écran IAM.
 * </p>
 */
@Component
@Order(6)
@RequiredArgsConstructor
@Slf4j
public class Ref05Ref06Ref07Seeder implements CommandLineRunner {

    /**
     * Profils de gouvernance rattachés d'office aux postes de direction semés
     * par l'organigramme (codes de poste de {@code SodepaScrapedDataSeeder}).
     */
    private static final Map<String, List<String>> PROFILS_DES_POSTES_DE_DIRECTION = Map.of(
            "POSTE_DG", List.of("PROFIL_DG"),
            "POSTE_DIRECTEUR_DAF", List.of("PROFIL_DAF_VALIDATION"),
            "POSTE_SD_RH", List.of("PROFIL_DRH"),
            "POSTE_SD_FBM", List.of("PROFIL_SDFBM"),
            "POSTE_CHEF_BUDGET", List.of("PROFIL_CHEF_BUDGET"));

    private final ProfilFonctionnelRepository profilRepository;
    private final RegleSodRepository regleSodRepository;
    private final PosteRepository posteRepository;
    private final IamGouvernanceService iamGouvernanceService;

    /**
     * Sans transaction englobante, à dessein : chaque écriture a la sienne. Un
     * rattachement refusé par l'IAM annule sa seule transaction ; dans une
     * transaction commune, il la marquerait à annuler et ferait perdre au
     * démarrage tous les profils créés.
     */
    @Override
    public void run(String... args) {
        seedMatriceSod();
        Set<String> crees = new HashSet<>();
        crees.addAll(creerProfilsAbsents(profilsFonctionnelsSodepa(), "fonctionnel(s)"));
        crees.addAll(creerProfilsAbsents(ProfilsBudgetaires.profils(), "budgétaire(s)"));
        rattacherProfilsAuxPostesDeDirection(crees);
    }

    private void seedMatriceSod() {
        if (regleSodRepository.count() == 0) {
            regleSodRepository.saveAll(List.of(
                    RegleSodEntity.builder().codeRegle("SOD-REF-001")
                            .libelle("Incompatibilité Création vs Validation d'un Tiers (Comptabilité)")
                            .typeIncompatibilite("PERMISSION_VS_PERMISSION")
                            .elementA(Permissions.INIT_CREATE_TIERS.name())
                            .elementB(Permissions.VALIDATE_OR_REJECT_TIERS.name())
                            .regleGestionRef("RG-REF-020")
                            .risqueMetier("Création et validation d'un tiers fictif par le même agent")
                            .bloquant(true).socle(true).actif(true).build(),
                    RegleSodEntity.builder().codeRegle("SOD-REF-002")
                            .libelle("Incompatibilité Création vs Validation d'un Fournisseur (Achats)")
                            .typeIncompatibilite("PERMISSION_VS_PERMISSION")
                            .elementA(Permissions.CREATE_PROVIDER.name())
                            .elementB(Permissions.VALIDATE_PROVIDER.name())
                            .regleGestionRef("RG-REF-020")
                            .risqueMetier("Agrément frauduleux d'un fournisseur sans contrôle contradictoire")
                            .bloquant(true).socle(true).actif(true).build(),
                    RegleSodEntity.builder().codeRegle("SOD-REF-003")
                            .libelle("Incompatibilité Préparation Liquidation vs Validation Liquidation / Paiement")
                            .typeIncompatibilite("PERMISSION_VS_PERMISSION")
                            .elementA(Permissions.LIQUIDATE_INVOICE.name())
                            .elementB(Permissions.VALIDATE_LIQUIDATION.name())
                            .regleGestionRef("RG-REF-021")
                            .risqueMetier("Un agent préparant une liquidation ou un paiement ne peut le valider seul")
                            .bloquant(true).socle(true).actif(true).build(),
                    RegleSodEntity.builder().codeRegle("SOD-REF-004")
                            .libelle("Incompatibilité Saisie vs Validation d'Écriture Comptable")
                            .typeIncompatibilite("PERMISSION_VS_PERMISSION")
                            .elementA(Permissions.INIT_CREATE_ECRITURE.name())
                            .elementB(Permissions.VALIDATE_OR_REJECT_ECRITURE.name())
                            .regleGestionRef("RG-REF-019")
                            .risqueMetier("Imputation comptable sans revue du Chef de Service Comptable ou DAF")
                            .bloquant(true).socle(true).actif(true).build(),
                    RegleSodEntity.builder().codeRegle("SOD-REF-005")
                            .libelle("Séparation Administration Technique (Cellule Informatique) vs Validation Métier")
                            .typeIncompatibilite("PROFIL_VS_PROFIL")
                            .elementA("PROFIL_ADMIN_TECHNIQUE_CI")
                            .elementB("PROFIL_DAF_VALIDATION")
                            .regleGestionRef("RG-REF-027")
                            .risqueMetier("La Cellule Informatique administre la plateforme mais ne validée jamais le contenu métier")
                            .bloquant(true).socle(true).actif(true).build(),
                    RegleSodEntity.builder().codeRegle("SOD-REF-006")
                            .libelle("Incompatibilité Gestionnaire de Stock vs Validateur d'Écarts d'Inventaire")
                            .typeIncompatibilite("PROFIL_VS_PROFIL")
                            .elementA("PROFIL_GESTIONNAIRE_STOCK")
                            .elementB("PROFIL_CONTROLEUR_INVENTAIRE")
                            .regleGestionRef("RG-REF-022")
                            .risqueMetier("Un gestionnaire de stock ne peut valider seul ses écarts d'inventaire")
                            .bloquant(true).socle(true).actif(true).build()
            ));
            log.info("Matrice de Séparation des Tâches (SoD) initialisée (CA-REF-027-01 & 02).");
        }
        ajouterRegleSiAbsente(RegleSodEntity.builder().codeRegle("SOD-TRE-001")
                .libelle("Incompatibilité Visa DAF vs Signature DG d'un approvisionnement de régie")
                .typeIncompatibilite("PERMISSION_VS_PERMISSION")
                .elementA(Permissions.SIGNER_DAF_APPROVISIONNEMENT.name())
                .elementB(Permissions.SIGNER_DG_APPROVISIONNEMENT.name())
                .regleGestionRef("RG-REF-021")
                .risqueMetier("Déblocage des fonds d'une régie par une seule personne, sans double signature effective")
                // Socle depuis #223 : la double signature des régies protège la trésorerie au même rang
                // que SOD-REF-001 à 006 (changelog 56.0 sur une base existante).
                .bloquant(true).socle(true).actif(true).build());
    }

    /**
     * Ajoute une règle publiée après le premier semis de la matrice.
     * <p>
     * La matrice n'est semée que sur une base vide : sans ce complément, une
     * règle nouvelle n'atteint jamais une base existante. Seule une règle
     * absente est créée ; une règle désactivée par l'administrateur reste
     * désactivée.
     * </p>
     */
    private void ajouterRegleSiAbsente(RegleSodEntity regle) {
        if (regleSodRepository.findByCodeRegleIgnoreCase(regle.getCodeRegle()).isEmpty()) {
            regleSodRepository.save(regle);
            log.info("Règle de séparation des tâches {} ajoutée.", regle.getCodeRegle());
        }
    }

    static List<ProfilFonctionnelEntity> profilsFonctionnelsSodepa() {
        List<ProfilFonctionnelEntity> profils = profilsDeBase();
        completer(profils, "PROFIL_DG", ProfilsBudgetaires.DIRECTION_GENERALE);
        completer(profils, "PROFIL_DAF_VALIDATION", ProfilsBudgetaires.DAF);
        return profils;
    }

    private static void completer(List<ProfilFonctionnelEntity> profils, String code, Set<Permissions> permissions) {
        profils.stream().filter(p -> p.getCode().equals(code)).forEach(p -> p.getPermissions().addAll(permissions));
    }

    private static List<ProfilFonctionnelEntity> profilsDeBase() {
        return List.of(
                ProfilFonctionnelEntity.builder().code("PROFIL_DG").libelle("Directeur Général (Ordonnateur Principal)")
                        .description("Validation stratégique, approbation finale des marchés, budgets, RH et supervision globale")
                        .plafondEngagementFcfa(null).mfaRequis(true)
                        .permissions(new HashSet<>(Set.of(
                                Permissions.VALIDATE_FOLDER, Permissions.VALIDATE_EXPRESSION,
                                Permissions.VALIDATE_PROVIDER, Permissions.VALIDATE_RECEPTION,
                                Permissions.VALIDATE_LIQUIDATION, Permissions.ACHATS_TOUTES_STRUCTURES,
                                Permissions.GET_ORGANIGRAMME_INFO, Permissions.VALIDATE_OR_REJECT_ORGANIGRAMME,
                                Permissions.VALIDATE_UNITE, Permissions.VALIDATE_POSTE,
                                Permissions.VALIDATE_AFFECTATION, Permissions.VALIDATE_DELEGATION,
                                Permissions.LIST_EMPLOYE, Permissions.VIEW_EMPLOYE,
                                Permissions.VALIDATE_EMPLOYE, Permissions.VALIDATE_DEROGATION, Permissions.VIEW_DEROGATION,
                                Permissions.VALIDATE_APPROVISIONNEMENT, Permissions.VALIDATE_DEPENSE_REGIE,
                                Permissions.SIGNER_DG_APPROVISIONNEMENT,
                                Permissions.VIEW_CHEPTEL, Permissions.VALIDATE_BOVIN,
                                Permissions.VALIDATE_HERD_COMPOSITION,
                                Permissions.VIEW_PAIE, Permissions.VALIDATE_PERIODE_PAIE, Permissions.VALIDATE_VARIABLE_PAIE,
                                Permissions.CLOSE_PERIODE_PAIE,
                                Permissions.VALIDATE_OR_REJECT_BANK_INFO, Permissions.VALIDATE_OR_REJECT_COMPTE,
                                Permissions.VALIDATE_OR_REJECT_JOURNAL, Permissions.VALIDATE_OR_REJECT_IMMOBILISATION,
                                Permissions.VALIDATE_OR_REJECT_ECRITURE, Permissions.VALIDATE_OR_REJECT_TIERS,
                                Permissions.GET_BUDGET_EXERCICE_INFO, Permissions.VALIDATE_OR_REJECT_BUDGET_EXERCICE,
                                Permissions.GET_BUDGET_NOMENCLATURE_INFO, Permissions.VALIDATE_OR_REJECT_BUDGET_NOMENCLATURE,
                                Permissions.GET_BUDGET_STRUCTURE_INFO, Permissions.VALIDATE_OR_REJECT_BUDGET_STRUCTURE,
                                Permissions.GET_BUDGET_NATURE_INFO, Permissions.VALIDATE_OR_REJECT_BUDGET_NATURE,
                                Permissions.GET_BUDGET_SOURCE_FINANCEMENT_INFO, Permissions.VALIDATE_OR_REJECT_BUDGET_SOURCE_FINANCEMENT,
                                Permissions.GET_BUDGET_PARAMETRE_INFO, Permissions.VALIDATE_OR_REJECT_BUDGET_PARAMETRE,
                                Permissions.GET_BUDGET_LIGNE_INFO, Permissions.VALIDATE_OR_REJECT_BUDGET_LIGNE,
                                Permissions.VALIDATE_OR_REJECT_BUDGET_PLAN_CODIFICATION,
                                Permissions.WORKFLOW_SUPERVISION,
                                Permissions.WORKFLOW_DECISION, Permissions.AUDIT_GLOBAL_READ,
                                Permissions.VIEW_REGIE, Permissions.MANAGE_OBJECTIF_UNITE, Permissions.VALIDATE_SITE_EXPLOITATION,
                                Permissions.VIEW_REFERENTIEL_TECHNIQUE, Permissions.CREATE_REFERENTIEL_TECHNIQUE, Permissions.VIEW_DOCUMENT_GED, Permissions.ARCHIVE_DOCUMENT_GED,
                                Permissions.SIGN_DOCUMENT_GED, Permissions.PUBLISH_PUBLIC_GED, Permissions.FORCE_UNLOCK_GED,
                                Permissions.MANAGE_GEC_COURRIER, Permissions.IMPUTER_COURRIER_GEC,
                                Permissions.BUDGET_CLOTURE_EXERCICE, Permissions.APPROUVER_PLAN_FORMATION_DG,
                                Permissions.VIEW_FORMATION, Permissions.ACCORDER_RALLONGE_STAGE_DG,
                                Permissions.VALIDER_RECLASSEMENT_DG,
                                Permissions.VIEW_ETATS_FINANCIERS, Permissions.VIEW_FISCALITE,
                                Permissions.VIEW_REFERENTIEL_MDM, Permissions.VALIDATE_FICHE_MDM)))
                        .actif(true).build(),
                ProfilFonctionnelEntity.builder().code("PROFIL_DAF_VALIDATION").libelle("Directeur Administratif et Financier (DAF)")
                        .description("Supervision comptable, financière, budgétaire, fiscale et validation des référentiels financiers")
                        .plafondEngagementFcfa(new BigDecimal("50000000")).mfaRequis(true)
                        .permissions(new HashSet<>(Set.of(
                                Permissions.GET_FULL_BANK_INFO, Permissions.LIST_ALL_BANKS, Permissions.VALIDATE_OR_REJECT_BANK_INFO,
                                Permissions.GET_FULL_COMPTE_INFO, Permissions.LIST_ALL_COMPTE, Permissions.VALIDATE_OR_REJECT_COMPTE,
                                Permissions.GET_FULL_JOURNAL_INFO, Permissions.VALIDATE_OR_REJECT_JOURNAL,
                                Permissions.GET_FULL_IMMOBILISATION_INFO, Permissions.VALIDATE_OR_REJECT_IMMOBILISATION,
                                Permissions.GET_FULL_TIERS_INFO, Permissions.VALIDATE_OR_REJECT_TIERS,
                                Permissions.VIEW_ECRITURE, Permissions.VALIDATE_OR_REJECT_ECRITURE, Permissions.VIEW_ETATS_FINANCIERS,
                                Permissions.VIEW_FISCALITE, Permissions.MANAGE_FISCALITE, Permissions.MANAGE_SEUIL_GESTION,
                                Permissions.LIST_RELEVE_BANCAIRE,
                                Permissions.VALIDATE_LIQUIDATION, Permissions.ACHATS_TOUTES_STRUCTURES,
                                Permissions.VALIDATE_APPROVISIONNEMENT, Permissions.VALIDATE_DEPENSE_REGIE,
                                Permissions.SIGNER_DAF_APPROVISIONNEMENT,
                                Permissions.VIEW_PAIE, Permissions.VALIDATE_PERIODE_PAIE, Permissions.CLOSE_PERIODE_PAIE, Permissions.VALIDATE_VARIABLE_PAIE,
                                Permissions.GET_BUDGET_EXERCICE_INFO, Permissions.VALIDATE_OR_REJECT_BUDGET_EXERCICE,
                                Permissions.GET_BUDGET_NOMENCLATURE_INFO, Permissions.VALIDATE_OR_REJECT_BUDGET_NOMENCLATURE,
                                Permissions.GET_BUDGET_STRUCTURE_INFO, Permissions.VALIDATE_OR_REJECT_BUDGET_STRUCTURE,
                                Permissions.GET_BUDGET_NATURE_INFO, Permissions.VALIDATE_OR_REJECT_BUDGET_NATURE,
                                Permissions.GET_BUDGET_SOURCE_FINANCEMENT_INFO, Permissions.VALIDATE_OR_REJECT_BUDGET_SOURCE_FINANCEMENT,
                                Permissions.GET_BUDGET_PARAMETRE_INFO, Permissions.VALIDATE_OR_REJECT_BUDGET_PARAMETRE,
                                Permissions.GET_BUDGET_LIGNE_INFO, Permissions.VALIDATE_OR_REJECT_BUDGET_LIGNE,
                                Permissions.VALIDATE_OR_REJECT_BUDGET_PLAN_CODIFICATION,
                                Permissions.SYSTEM_CONFIG, Permissions.WORKFLOW_DECISION,
                                Permissions.VIEW_REGIE, Permissions.VIEW_DOCUMENT_GED, Permissions.ARCHIVE_DOCUMENT_GED,
                                Permissions.SIGN_DOCUMENT_GED, Permissions.IMPUTER_COURRIER_GEC,
                                Permissions.BUDGET_CLOTURE_EXERCICE, Permissions.VISER_PLAN_FORMATION_DAF, Permissions.VIEW_FORMATION,
                                Permissions.VIEW_ANALYTIQUE,
                                Permissions.VIEW_REFERENTIEL_MDM, Permissions.INIT_FICHE_MDM, Permissions.VALIDATE_FICHE_MDM,
                                Permissions.NUMEROTER_DOCUMENT_MDM)))
                        .actif(true).build(),
                ProfilFonctionnelEntity.builder().code("PROFIL_DRH").libelle("Sous-Directeur des Ressources Humaines (SDRH / DRH)")
                        .description("Pilotage des dossiers du personnel, paie, formation, organigramme et paramétrage RH")
                        .plafondEngagementFcfa(new BigDecimal("10000000")).mfaRequis(true)
                        .permissions(new HashSet<>(Set.of(
                                Permissions.LIST_EMPLOYE, Permissions.VIEW_EMPLOYE,
                                Permissions.CREATE_EMPLOYE, Permissions.UPDATE_EMPLOYE, Permissions.VALIDATE_EMPLOYE,
                                Permissions.CREATE_DEROGATION, Permissions.UPDATE_DEROGATION, Permissions.VALIDATE_DEROGATION,
                                Permissions.VIEW_DEROGATION,
                                Permissions.VIEW_PAIE, Permissions.CREATE_PERIODE_PAIE, Permissions.CALCULATE_PAIE,
                                Permissions.VALIDATE_PERIODE_PAIE, Permissions.CLOSE_PERIODE_PAIE,
                                Permissions.CREATE_VARIABLE_PAIE, Permissions.VALIDATE_VARIABLE_PAIE,
                                Permissions.GET_ORGANIGRAMME_INFO, Permissions.INIT_CREATE_ORGANIGRAMME, Permissions.INIT_UPDATE_ORGANIGRAMME,
                                Permissions.CREATE_POSTE,
                                Permissions.CREATE_AFFECTATION, Permissions.UPDATE_AFFECTATION,
                                Permissions.SYSTEM_CONFIG, Permissions.WORKFLOW_DECISION,
                                Permissions.MANAGE_OBJECTIF_UNITE, Permissions.VIEW_DOCUMENT_GED, Permissions.ARCHIVE_DOCUMENT_GED,
                                Permissions.SIGN_DOCUMENT_GED, Permissions.IMPUTER_COURRIER_GEC,
                                Permissions.VISER_PLAN_FORMATION_SDRH,
                                Permissions.VIEW_FORMATION, Permissions.MANAGE_FORMATION,
                                Permissions.VIEW_REFERENTIEL_MDM, Permissions.INIT_FICHE_MDM, Permissions.VALIDATE_FICHE_MDM,
                                Permissions.NUMEROTER_DOCUMENT_MDM)))
                        .actif(true).build(),
                ProfilFonctionnelEntity.builder().code("PROFIL_COMPTABLE_SAISIE").libelle("Comptable (Saisie & Préparation)")
                        .description("Préparation des comptes, tiers et écritures comptables (soumis à validation)")
                        .plafondEngagementFcfa(new BigDecimal("5000000")).mfaRequis(false)
                        .permissions(new HashSet<>(Set.of(Permissions.INIT_CREATE_COMPTE, Permissions.INIT_CREATE_TIERS,
                                Permissions.INIT_CREATE_ECRITURE, Permissions.VIEW_ECRITURE, Permissions.VIEW_ETATS_FINANCIERS, Permissions.VIEW_FISCALITE,
                                Permissions.LIST_ALL_COMPTE, Permissions.LIST_ALL_JOURNAUX, Permissions.LIST_ALL_TIERS,
                                Permissions.VIEW_DOCUMENT_GED, Permissions.ARCHIVE_DOCUMENT_GED,
                                Permissions.VIEW_ANALYTIQUE, Permissions.MANAGE_ANALYTIQUE)))
                        .actif(true).build(),
                ProfilFonctionnelEntity.builder().code("PROFIL_CSFR").libelle("Chef Service Financier / Régisseur de Caisse")
                        .description("Gestion des caisses d'unité, menues dépenses et demandées d'approvisionnement")
                        .plafondEngagementFcfa(new BigDecimal("10000000")).mfaRequis(true)
                        .permissions(new HashSet<>(Set.of(Permissions.GET_FULL_BANK_INFO, Permissions.LIST_ALL_BANKS,
                                Permissions.VIEW_REGIE, Permissions.CREATE_APPROVISIONNEMENT, Permissions.CREATE_DEPENSE_REGIE,
                                Permissions.LISTER_LIGNES_IMPUTABLES)))
                        .actif(true).build(),
                ProfilFonctionnelEntity.builder().code("PROFIL_GESTIONNAIRE_ACHATS").libelle("Gestionnaire des Achats & Marchés (Saisie)")
                        .description("Saisie des fournisseurs, expressions de besoins et dossiers de commande")
                        .plafondEngagementFcfa(new BigDecimal("15000000")).mfaRequis(false)
                        .permissions(new HashSet<>(Set.of(Permissions.CREATE_PROVIDER, Permissions.LIST_PROVIDERS,
                                Permissions.CREATE_EXPRESSION, Permissions.CREATE_FOLDER,
                                Permissions.LISTER_LIGNES_IMPUTABLES,
                                Permissions.ARCHIVE_DOCUMENT_GED)))
                        .actif(true).build(),
                ProfilFonctionnelEntity.builder().code("PROFIL_VALIDATEUR_ACHATS").libelle("Validateur des Achats & Fournisseurs")
                        .description("Validation contradictoire des fournisseurs, réceptions et dossiers d'achat")
                        .plafondEngagementFcfa(new BigDecimal("50000000")).mfaRequis(true)
                        .permissions(new HashSet<>(Set.of(Permissions.VALIDATE_PROVIDER, Permissions.VALIDATE_EXPRESSION,
                                Permissions.VALIDATE_FOLDER, Permissions.VALIDATE_RECEPTION,
                                Permissions.SIGN_DOCUMENT_GED)))
                        .actif(true).build(),
                ProfilFonctionnelEntity.builder().code("PROFIL_GESTIONNAIRE_STOCK").libelle("Gestionnaire de Stock / Magasinier d'Unité")
                        .description("Entrées, sorties et suivi des stocks d'intrants et produits dans son magasin")
                        .plafondEngagementFcfa(new BigDecimal("1000000")).mfaRequis(false)
                        .permissions(new HashSet<>(Set.of(Permissions.LIST_RECEPTIONS, Permissions.CREATE_RECEPTION, Permissions.ARCHIVE_DOCUMENT_GED)))
                        .actif(true).build(),
                ProfilFonctionnelEntity.builder().code("PROFIL_CONTROLEUR_INVENTAIRE").libelle("Contrôleur de Gestion / Validateur d'Inventaire")
                        .description("Contrôle budgétaire, analytique et validation indépendante des écarts d'inventaire")
                        .plafondEngagementFcfa(new BigDecimal("25000000")).mfaRequis(true)
                        .permissions(new HashSet<>(Set.of(Permissions.VALIDATE_RECEPTION)))
                        .actif(true).build(),
                ProfilFonctionnelEntity.builder().code("PROFIL_ADMIN_TECHNIQUE_CI").libelle("Administrateur Technique — Cellule Informatique")
                        .description("Administration technique des comptes, paramètres, workflows et supervision sans droit de validation métier (RG-REF-027)")
                        .plafondEngagementFcfa(BigDecimal.ZERO).mfaRequis(true)
                        .permissions(new HashSet<>(Set.of(
                                Permissions.INIT_CREATE_USER, Permissions.INIT_UPDATE_USER,
                                Permissions.GET_FULL_USER_INFO, Permissions.VALIDATE_OR_REJECT_USER,
                                Permissions.WORKFLOW_CONFIG, Permissions.WORKFLOW_SUPERVISION,
                                Permissions.WORKFLOW_CIRCUIT_LIRE, Permissions.WORKFLOW_CIRCUIT_CREER,
                                Permissions.WORKFLOW_CIRCUIT_MODIFIER, Permissions.WORKFLOW_CIRCUIT_ACTIVER,
                                Permissions.WORKFLOW_CIRCUIT_DUPLIQUER, Permissions.WORKFLOW_CIRCUIT_TESTER,
                                Permissions.CONFIGURE_NOTIFICATIONS, Permissions.SUPERVISE_NOTIFICATIONS, Permissions.SEND_NOTIFICATIONS,
                                Permissions.SYSTEM_CONFIG, Permissions.SYSTEM_MONITORING, Permissions.AUDIT_GLOBAL_READ,
                                Permissions.VIEW_REFERENTIEL_MDM, Permissions.INIT_FICHE_MDM, Permissions.MANAGE_REFERENTIEL_MDM,
                                Permissions.VIEW_DOCUMENT_GED, Permissions.ARCHIVE_DOCUMENT_GED,
                                Permissions.ADMIN_GED_TYPES, Permissions.MANAGE_GED_DOSSIERS, Permissions.MANAGE_GED_ACL,
                                Permissions.FORCE_UNLOCK_GED)))
                        .actif(true).build(),
                ProfilFonctionnelEntity.builder().code("PROFIL_AGENT_COURRIER").libelle("Agent du Service Courrier (GEC)")
                        .description("Enregistrement du courrier arrivée/départ/interne, correspondants, numérisation et bordereaux PDF de transmission")
                        .plafondEngagementFcfa(BigDecimal.ZERO).mfaRequis(false)
                        .permissions(new HashSet<>(Set.of(
                                Permissions.VIEW_DOCUMENT_GED, Permissions.ARCHIVE_DOCUMENT_GED,
                                Permissions.MANAGE_GEC_COURRIER)))
                        .actif(true).build()
        );
    }

    /**
     * Crée les profils absents, sans toucher aux profils existants.
     *
     * @return les codes des profils créés par cet appel
     */
    private Set<String> creerProfilsAbsents(List<ProfilFonctionnelEntity> profils, String famille) {
        Set<String> crees = new HashSet<>();
        for (ProfilFonctionnelEntity profil : profils) {
            if (profilRepository.findByCodeIgnoreCase(profil.getCode()).isEmpty()) {
                profilRepository.save(profil);
                crees.add(profil.getCode());
            }
        }
        if (!crees.isEmpty()) {
            log.info("{} profil(s) {} SODEPA créé(s).", crees.size(), famille);
        }
        return crees;
    }

    /**
     * Rattache les profils de gouvernance aux postes de direction, par l'IAM
     * (donc sous contrôle de la matrice de séparation des tâches).
     * <p>
     * Seuls les profils créés par ce démarrage sont rattachés : sur une base
     * existante, un rattachement retiré par l'administrateur ne revient pas.
     * Les bases antérieures ont reçu leurs rattachements par le changelog 41.0.
     * Un poste absent (organigramme non semé) est ignoré ; un refus de l'IAM est
     * journalisé sans bloquer le démarrage.
     * </p>
     */
    private void rattacherProfilsAuxPostesDeDirection(Set<String> profilsCrees) {
        PROFILS_DES_POSTES_DE_DIRECTION.forEach((codePoste, codesProfils) -> {
            Optional<PosteEntity> poste = posteRepository.findByCodePoste(codePoste);
            if (poste.isEmpty()) {
                return;
            }
            for (String codeProfil : codesProfils) {
                if (!profilsCrees.contains(codeProfil)) {
                    continue;
                }
                try {
                    iamGouvernanceService.rattacherProfilAuPoste(poste.get().getId(), codeProfil);
                } catch (ApiException refus) {
                    log.warn("Profil {} non rattaché au poste {} : {}", codeProfil, codePoste, refus.getMessage());
                }
            }
        });
    }
}

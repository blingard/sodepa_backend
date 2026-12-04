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
            "POSTE_DG", List.of("PROFIL_DG", "PROFIL_DG_BUDGET"),
            "POSTE_DIRECTEUR_DAF", List.of("PROFIL_DAF_VALIDATION", "PROFIL_DAF_BUDGET"),
            "POSTE_SD_RH", List.of("PROFIL_DRH"));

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
        crees.addAll(creerProfilsAbsents(profilsBudgetaires(), "budgétaire(s)"));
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
                            .bloquant(true).actif(true).build(),
                    RegleSodEntity.builder().codeRegle("SOD-REF-002")
                            .libelle("Incompatibilité Création vs Validation d'un Fournisseur (Achats)")
                            .typeIncompatibilite("PERMISSION_VS_PERMISSION")
                            .elementA(Permissions.CREATE_PROVIDER.name())
                            .elementB(Permissions.VALIDATE_PROVIDER.name())
                            .regleGestionRef("RG-REF-020")
                            .risqueMetier("Agrément frauduleux d'un fournisseur sans contrôle contradictoire")
                            .bloquant(true).actif(true).build(),
                    RegleSodEntity.builder().codeRegle("SOD-REF-003")
                            .libelle("Incompatibilité Préparation Liquidation vs Validation Liquidation / Paiement")
                            .typeIncompatibilite("PERMISSION_VS_PERMISSION")
                            .elementA(Permissions.LIQUIDATE_INVOICE.name())
                            .elementB(Permissions.VALIDATE_LIQUIDATION.name())
                            .regleGestionRef("RG-REF-021")
                            .risqueMetier("Un agent préparant une liquidation ou un paiement ne peut le valider seul")
                            .bloquant(true).actif(true).build(),
                    RegleSodEntity.builder().codeRegle("SOD-REF-004")
                            .libelle("Incompatibilité Saisie vs Validation d'Écriture Comptable")
                            .typeIncompatibilite("PERMISSION_VS_PERMISSION")
                            .elementA(Permissions.INIT_CREATE_ECRITURE.name())
                            .elementB(Permissions.VALIDATE_OR_REJECT_ECRITURE.name())
                            .regleGestionRef("RG-REF-019")
                            .risqueMetier("Imputation comptable sans revue du Chef de Service Comptable ou DAF")
                            .bloquant(true).actif(true).build(),
                    RegleSodEntity.builder().codeRegle("SOD-REF-005")
                            .libelle("Séparation Administration Technique (Cellule Informatique) vs Validation Métier")
                            .typeIncompatibilite("PROFIL_VS_PROFIL")
                            .elementA("PROFIL_ADMIN_TECHNIQUE_CI")
                            .elementB("PROFIL_DAF_VALIDATION")
                            .regleGestionRef("RG-REF-027")
                            .risqueMetier("La Cellule Informatique administre la plateforme mais ne validée jamais le contenu métier")
                            .bloquant(true).actif(true).build(),
                    RegleSodEntity.builder().codeRegle("SOD-REF-006")
                            .libelle("Incompatibilité Gestionnaire de Stock vs Validateur d'Écarts d'Inventaire")
                            .typeIncompatibilite("PROFIL_VS_PROFIL")
                            .elementA("PROFIL_GESTIONNAIRE_STOCK")
                            .elementB("PROFIL_CONTROLEUR_INVENTAIRE")
                            .regleGestionRef("RG-REF-022")
                            .risqueMetier("Un gestionnaire de stock ne peut valider seul ses écarts d'inventaire")
                            .bloquant(true).actif(true).build()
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
                .bloquant(true).actif(true).build());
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

    private List<ProfilFonctionnelEntity> profilsFonctionnelsSodepa() {
        return List.of(
                ProfilFonctionnelEntity.builder().code("PROFIL_DG").libelle("Directeur Général (Ordonnateur Principal)")
                        .description("Validation stratégique, approbation finale des marchés, budgets, RH et supervision globale")
                        .plafondEngagementFcfa(null).mfaRequis(true)
                        .permissions(new HashSet<>(Set.of(
                                Permissions.VIEW_BUDGET, Permissions.VALIDATE_BUDGET,
                                Permissions.VALIDATE_FOLDER, Permissions.VALIDATE_EXPRESSION,
                                Permissions.VALIDATE_PROVIDER, Permissions.VALIDATE_RECEPTION,
                                Permissions.VALIDATE_LIQUIDATION,
                                Permissions.GET_ORGANIGRAMME_INFO, Permissions.VALIDATE_OR_REJECT_ORGANIGRAMME,
                                Permissions.VALIDATE_UNITE, Permissions.VALIDATE_POSTE,
                                Permissions.VALIDATE_AFFECTATION, Permissions.VALIDATE_DELEGATION,
                                Permissions.LIST_EMPLOYE, Permissions.VIEW_EMPLOYE,
                                Permissions.VALIDATE_EMPLOYE, Permissions.VALIDATE_DEROGATION,
                                Permissions.VALIDATE_APPROVISIONNEMENT, Permissions.VALIDATE_DEPENSE_REGIE,
                                Permissions.SIGNER_DG_APPROVISIONNEMENT,
                                Permissions.VALIDATE_BOVIN, Permissions.VALIDATE_MOUVEMENT_CHEPTEL,
                                Permissions.VALIDATE_SORTIE_CHEPTEL, Permissions.VALIDATE_HERD_COMPOSITION,
                                Permissions.VALIDATE_PERIODE_PAIE, Permissions.VALIDATE_VARIABLE_PAIE,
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
                                Permissions.WORKFLOW_READ, Permissions.WORKFLOW_SUPERVISION,
                                Permissions.WORKFLOW_DECISION, Permissions.AUDIT_GLOBAL_READ,
                                Permissions.VIEW_REGIE, Permissions.MANAGE_OBJECTIF_UNITE, Permissions.VALIDATE_SITE_EXPLOITATION,
                                Permissions.CREATE_REFERENTIEL_TECHNIQUE, Permissions.VIEW_DOCUMENT_GED, Permissions.ARCHIVE_DOCUMENT_GED,
                                Permissions.SIGN_DOCUMENT_GED)))
                        .actif(true).build(),
                ProfilFonctionnelEntity.builder().code("PROFIL_DAF_VALIDATION").libelle("Directeur Administratif et Financier (DAF)")
                        .description("Supervision comptable, financière, budgétaire, fiscale et validation des référentiels financiers")
                        .plafondEngagementFcfa(new BigDecimal("50000000")).mfaRequis(true)
                        .permissions(new HashSet<>(Set.of(
                                Permissions.GET_FULL_BANK_INFO, Permissions.LIST_ALL_BANKS, Permissions.VALIDATE_OR_REJECT_BANK_INFO,
                                Permissions.GET_FULL_COMPTE_INFO, Permissions.LIST_ALL_COMPTE, Permissions.VALIDATE_OR_REJECT_COMPTE,
                                Permissions.GET_FULL_JOURNAL_INFO, Permissions.LIST_ALL_JOURNAL, Permissions.VALIDATE_OR_REJECT_JOURNAL,
                                Permissions.GET_FULL_IMMOBILISATION_INFO, Permissions.VIEW_IMMOBILISATION, Permissions.VALIDATE_OR_REJECT_IMMOBILISATION,
                                Permissions.GET_FULL_TIERS_INFO, Permissions.VALIDATE_OR_REJECT_TIERS,
                                Permissions.GET_FULL_ECRITURE_INFO, Permissions.VIEW_ECRITURE, Permissions.VALIDATE_OR_REJECT_ECRITURE,
                                Permissions.LIST_RELEVE_BANCAIRE, Permissions.VALIDATE_OR_REJECT_RELEVE_BANCAIRE,
                                Permissions.VALIDATE_LIQUIDATION, Permissions.VIEW_BUDGET, Permissions.VALIDATE_BUDGET,
                                Permissions.VALIDATE_APPROVISIONNEMENT, Permissions.VALIDATE_DEPENSE_REGIE,
                                Permissions.SIGNER_DAF_APPROVISIONNEMENT,
                                Permissions.VALIDATE_PERIODE_PAIE, Permissions.CLOSE_PERIODE_PAIE, Permissions.VALIDATE_VARIABLE_PAIE,
                                Permissions.GET_BUDGET_EXERCICE_INFO, Permissions.VALIDATE_OR_REJECT_BUDGET_EXERCICE,
                                Permissions.GET_BUDGET_NOMENCLATURE_INFO, Permissions.VALIDATE_OR_REJECT_BUDGET_NOMENCLATURE,
                                Permissions.GET_BUDGET_STRUCTURE_INFO, Permissions.VALIDATE_OR_REJECT_BUDGET_STRUCTURE,
                                Permissions.GET_BUDGET_NATURE_INFO, Permissions.VALIDATE_OR_REJECT_BUDGET_NATURE,
                                Permissions.GET_BUDGET_SOURCE_FINANCEMENT_INFO, Permissions.VALIDATE_OR_REJECT_BUDGET_SOURCE_FINANCEMENT,
                                Permissions.GET_BUDGET_PARAMETRE_INFO, Permissions.VALIDATE_OR_REJECT_BUDGET_PARAMETRE,
                                Permissions.GET_BUDGET_LIGNE_INFO, Permissions.VALIDATE_OR_REJECT_BUDGET_LIGNE,
                                Permissions.SYSTEM_CONFIG, Permissions.WORKFLOW_READ, Permissions.WORKFLOW_DECISION,
                                Permissions.VIEW_REGIE, Permissions.VIEW_DOCUMENT_GED, Permissions.ARCHIVE_DOCUMENT_GED,
                                Permissions.SIGN_DOCUMENT_GED)))
                        .actif(true).build(),
                ProfilFonctionnelEntity.builder().code("PROFIL_DRH").libelle("Sous-Directeur des Ressources Humaines (SDRH / DRH)")
                        .description("Pilotage des dossiers du personnel, paie, formation, organigramme et paramétrage RH")
                        .plafondEngagementFcfa(new BigDecimal("10000000")).mfaRequis(true)
                        .permissions(new HashSet<>(Set.of(
                                Permissions.LIST_EMPLOYE, Permissions.VIEW_EMPLOYE,
                                Permissions.CREATE_EMPLOYE, Permissions.UPDATE_EMPLOYE, Permissions.VALIDATE_EMPLOYE,
                                Permissions.CREATE_DEROGATION, Permissions.UPDATE_DEROGATION, Permissions.VALIDATE_DEROGATION,
                                Permissions.CREATE_PERIODE_PAIE, Permissions.CALCULATE_PAIE,
                                Permissions.VALIDATE_PERIODE_PAIE, Permissions.CLOSE_PERIODE_PAIE,
                                Permissions.CREATE_VARIABLE_PAIE, Permissions.VALIDATE_VARIABLE_PAIE,
                                Permissions.GET_ORGANIGRAMME_INFO, Permissions.INIT_CREATE_ORGANIGRAMME, Permissions.INIT_UPDATE_ORGANIGRAMME,
                                Permissions.CREATE_POSTE, Permissions.UPDATE_POSTE,
                                Permissions.CREATE_AFFECTATION, Permissions.UPDATE_AFFECTATION,
                                Permissions.SYSTEM_CONFIG, Permissions.WORKFLOW_READ, Permissions.WORKFLOW_DECISION,
                                Permissions.MANAGE_OBJECTIF_UNITE, Permissions.VIEW_DOCUMENT_GED, Permissions.ARCHIVE_DOCUMENT_GED,
                                Permissions.SIGN_DOCUMENT_GED)))
                        .actif(true).build(),
                ProfilFonctionnelEntity.builder().code("PROFIL_COMPTABLE_SAISIE").libelle("Comptable (Saisie & Préparation)")
                        .description("Préparation des comptes, tiers et écritures comptables (soumis à validation)")
                        .plafondEngagementFcfa(new BigDecimal("5000000")).mfaRequis(false)
                        .permissions(new HashSet<>(Set.of(Permissions.INIT_CREATE_COMPTE, Permissions.INIT_CREATE_TIERS,
                                Permissions.INIT_CREATE_ECRITURE, Permissions.VIEW_ECRITURE,
                                Permissions.VIEW_DOCUMENT_GED, Permissions.ARCHIVE_DOCUMENT_GED)))
                        .actif(true).build(),
                ProfilFonctionnelEntity.builder().code("PROFIL_CSFR").libelle("Chef Service Financier / Régisseur de Caisse")
                        .description("Gestion des caisses d'unité, menues dépenses et demandées d'approvisionnement")
                        .plafondEngagementFcfa(new BigDecimal("10000000")).mfaRequis(true)
                        .permissions(new HashSet<>(Set.of(Permissions.GET_FULL_BANK_INFO, Permissions.LIST_ALL_BANKS)))
                        .actif(true).build(),
                ProfilFonctionnelEntity.builder().code("PROFIL_GESTIONNAIRE_ACHATS").libelle("Gestionnaire des Achats & Marchés (Saisie)")
                        .description("Saisie des fournisseurs, expressions de besoins et dossiers de commande")
                        .plafondEngagementFcfa(new BigDecimal("15000000")).mfaRequis(false)
                        .permissions(new HashSet<>(Set.of(Permissions.CREATE_PROVIDER, Permissions.LIST_PROVIDERS,
                                Permissions.CREATE_EXPRESSION, Permissions.CREATE_FOLDER,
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
                        .permissions(new HashSet<>(Set.of(Permissions.VIEW_BUDGET, Permissions.VALIDATE_RECEPTION)))
                        .actif(true).build(),
                ProfilFonctionnelEntity.builder().code("PROFIL_ADMIN_TECHNIQUE_CI").libelle("Administrateur Technique — Cellule Informatique")
                        .description("Administration technique des comptes, paramètres, workflows et supervision sans droit de validation métier (RG-REF-027)")
                        .plafondEngagementFcfa(BigDecimal.ZERO).mfaRequis(true)
                        .permissions(new HashSet<>(Set.of(
                                Permissions.INIT_CREATE_USER, Permissions.INIT_UPDATE_USER,
                                Permissions.GET_FULL_USER_INFO, Permissions.VALIDATE_OR_REJECT_USER,
                                Permissions.CHANGE_PASSWORD,
                                Permissions.WORKFLOW_READ, Permissions.WORKFLOW_CONFIG, Permissions.WORKFLOW_SUPERVISION,
                                Permissions.VALIDATE_NOTIFICATION,
                                Permissions.SYSTEM_CONFIG, Permissions.SYSTEM_MONITORING, Permissions.AUDIT_GLOBAL_READ,
                                Permissions.VIEW_DOCUMENT_GED, Permissions.ARCHIVE_DOCUMENT_GED)))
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
                } catch (ApiException | IllegalStateException refus) {
                    log.warn("Profil {} non rattaché au poste {} : {}", codeProfil, codePoste, refus.getMessage());
                }
            }
        });
    }

    /**
     * Profils fonctionnels du Module 02 — Gestion budgétaire (CdC BUD §4).
     * Seeding idempotent par code : les profils absents sont ajoutés même sur une base déjà initialisée.
     * La séparation des tâches est respectée : celui qui établit le bon d'engagement (CSB / CSAFC)
     * n'est pas celui qui le signe (DUO / DG).
     */
    private List<ProfilFonctionnelEntity> profilsBudgetaires() {
        return List.of(
                ProfilFonctionnelEntity.builder().code("PROFIL_DG_BUDGET").libelle("DG — Ordonnateur budgétaire")
                        .description("Signature des bons d'engagement, arbitrage des réallocations, mesures conservatoires d'urgence et clôture")
                        .plafondEngagementFcfa(null).mfaRequis(true)
                        .permissions(Set.of(Permissions.VIEW_BUDGET, Permissions.VALIDATE_BUDGET_PLAN,
                                Permissions.VALIDATE_BUDGET_ENGAGEMENT, Permissions.VALIDATE_BUDGET_REALLOCATION,
                                Permissions.BUDGET_REALLOCATE_URGENCE, Permissions.BUDGET_CLOTURE_EXERCICE))
                        .actif(true).build(),
                ProfilFonctionnelEntity.builder().code("PROFIL_DAF_BUDGET").libelle("DAF — Coordination budgétaire")
                        .description("Programmation et coordination du budget, proposition et validation des réallocations simples")
                        .plafondEngagementFcfa(new BigDecimal("50000000")).mfaRequis(true)
                        .permissions(Set.of(Permissions.VIEW_BUDGET, Permissions.VALIDATE_BUDGET_PLAN,
                                Permissions.CREATE_BUDGET_REALLOCATION, Permissions.VALIDATE_BUDGET_REALLOCATION,
                                Permissions.BUDGET_CLOTURE_EXERCICE))
                        .actif(true).build(),
                ProfilFonctionnelEntity.builder().code("PROFIL_CHEF_SERVICE_BUDGET").libelle("Chef Service du Budget (CSB)")
                        .description("Consolidation budgétaire, établissement des bons d'engagement, visa budgétaire, fiche de suivi et rapports")
                        .plafondEngagementFcfa(BigDecimal.ZERO).mfaRequis(true)
                        .permissions(Set.of(Permissions.VIEW_BUDGET, Permissions.CREATE_BUDGET_PLAN, Permissions.UPDATE_BUDGET_PLAN,
                                Permissions.CREATE_BUDGET_ENGAGEMENT, Permissions.CREATE_BUDGET_REALLOCATION,
                                Permissions.BUDGET_VISA_SB))
                        .actif(true).build(),
                ProfilFonctionnelEntity.builder().code("PROFIL_DUO").libelle("Directeur d'Unité Opérationnelle (DUO)")
                        .description("Validation des besoins et signature des bons d'engagement de son unité (cloisonnement ABAC)")
                        .plafondEngagementFcfa(new BigDecimal("500000")).mfaRequis(true)
                        .permissions(Set.of(Permissions.VIEW_BUDGET, Permissions.VALIDATE_BUDGET_ENGAGEMENT,
                                Permissions.CREATE_BUDGET_REALLOCATION))
                        .actif(true).build(),
                ProfilFonctionnelEntity.builder().code("PROFIL_CSAFC").libelle("Chef Service Administratif, Financier et Comptable (unité)")
                        .description("Établissement des bons d'engagement en unité, imputation et mise à jour de la fiche de suivi")
                        .plafondEngagementFcfa(BigDecimal.ZERO).mfaRequis(false)
                        .permissions(Set.of(Permissions.VIEW_BUDGET, Permissions.CREATE_BUDGET_ENGAGEMENT,
                                Permissions.BUDGET_VISA_SB))
                        .actif(true).build(),
                ProfilFonctionnelEntity.builder().code("PROFIL_DCAI_BUDGET").libelle("Contrôle et Audit Interne — Budget (lecture)")
                        .description("Contrôle a posteriori de l'exécution budgétaire, membre du comité de réallocation (lecture seule)")
                        .plafondEngagementFcfa(BigDecimal.ZERO).mfaRequis(true)
                        .permissions(Set.of(Permissions.VIEW_BUDGET))
                        .actif(true).build()
        );
    }
}

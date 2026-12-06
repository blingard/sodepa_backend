package com.sodepa.erp.authorisation.application;

import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.utils.Permissions;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Catalogue officiel des permissions de l'ERP SODEPA (RFC contrôle d'accès § 5.3).
 * <p>
 * Source de vérité unique exposée via {@code GET /api/permissions} afin que le frontend
 * et les écrans d'administration des profils affichent des libellés, domaines et descriptions
 * lisibles sans recopier manuellement l'énumération.
 */
@Service
public class PermissionCatalogService {

    public record PermissionDescriptor(
            String code,
            String domaine,
            String domaineLibelle,
            String libelle,
            String description
    ) {}

    public record PermissionDomainGroup(
            String domaine,
            String libelle,
            List<PermissionDescriptor> permissions
    ) {}

    private static final Map<String, String> DOMAIN_LABELS = Map.ofEntries(
            Map.entry("UTILISATEURS", "Utilisateurs & IAM"),
            Map.entry("BANQUES", "Banques & Relevés bancaires"),
            Map.entry("TIERS", "Tiers (Fournisseurs & Clients)"),
            Map.entry("COMPTES", "Plan comptable SYSCOHADA"),
            Map.entry("JOURNAUX", "Journaux comptables"),
            Map.entry("IMMOBILISATIONS", "Immobilisations"),
            Map.entry("ECRITURES", "Écritures comptables"),
            Map.entry("ANALYTIQUE", "Comptabilité analytique"),
            Map.entry("ETATS_FINANCIERS", "États financiers & déclarations"),
            Map.entry("FISCALITE", "Fiscalité & seuils de gestion"),
            Map.entry("MDM", "Gouvernance des référentiels (MDM)"),
            Map.entry("NOTIFICATIONS", "Notifications"),
            Map.entry("CLOTURE", "Exercices comptables & clôture"),
            Map.entry("ACHATS", "Achats & Marchés"),
            Map.entry("BUDGET", "Gestion budgétaire"),
            Map.entry("RH", "Ressources humaines"),
            Map.entry("FORMATION", "Formation"),
            Map.entry("PAIE", "Paie"),
            Map.entry("ORGANIGRAMME", "Organigramme & Délégations"),
            Map.entry("TRESORERIE", "Trésorerie & Régies"),
            Map.entry("PASTORAL", "Pastoral & Cheptel"),
            Map.entry("REFERENTIELS", "Référentiel technique"),
            Map.entry("GED", "Gestion électronique des documents"),
            Map.entry("WORKFLOW", "Workflow universel"),
            Map.entry("SYSTEME", "Système, Monitoring & Audit")
    );

    private static final Map<Permissions, String> CUSTOM_DESCRIPTIONS = Map.ofEntries(
            Map.entry(Permissions.SYSTEM_CONFIG, "Consulter et modifier les paramètres système, purger leur cache."),
            Map.entry(Permissions.SYSTEM_MONITORING, "Consulter les sondes de santé et métriques techniques (/actuator/**)."),
            Map.entry(Permissions.AUDIT_GLOBAL_READ, "Consulter les journaux globaux d'audit et d'activités ClickHouse."),
            Map.entry(Permissions.WORKFLOW_CONFIG, "Consulter le catalogue des métiers et des circuits ; créer, modifier, activer ou désactiver un circuit."),
            Map.entry(Permissions.WORKFLOW_SUPERVISION, "Consulter toutes les instances et leurs états, suivre les SLA (lecture seule)."),
            Map.entry(Permissions.WORKFLOW_DECISION, "Approuver, rejeter, demander un complément ou reprendre une révision sur une tâche dont on est l'acteur."),
            Map.entry(Permissions.WORKFLOW_SUBSTITUTION, "Décider une tâche assignée à un autre, ou initier un circuit pour son compte (action tracée)."),
            Map.entry(Permissions.BUDGET_CLOTURE_EXERCICE, "Clôturer un exercice budgétaire."),
            Map.entry(Permissions.SIGNER_DAF_APPROVISIONNEMENT, "Viser, au titre du DAF, le déblocage d'un approvisionnement de régie (première signature)."),
            Map.entry(Permissions.SIGNER_DG_APPROVISIONNEMENT, "Signer, au titre du DG, le déblocage d'un approvisionnement de régie (seconde signature, par une autre personne que le DAF)."),
            Map.entry(Permissions.VIEW_REGIE, "Consulter les régies, leurs approvisionnements et leurs dépenses."),
            Map.entry(Permissions.GET_ORGANIGRAMME_INFO, "Consulter l'organigramme : arborescence, unités, postes, chaîne hiérarchique, délégations actives, versions, types de structures, objectifs des unités."),
            Map.entry(Permissions.INIT_CREATE_ORGANIGRAMME, "Créer un projet de version d'organigramme ou un type de structure."),
            Map.entry(Permissions.INIT_UPDATE_ORGANIGRAMME, "Modifier ou désactiver un type de structure."),
            Map.entry(Permissions.VALIDATE_OR_REJECT_ORGANIGRAMME, "Mettre en vigueur une version d'organigramme (l'approbateur enregistré est la personne connectée)."),
            Map.entry(Permissions.CREATE_UNITE, "Soumettre la création d'une unité organisationnelle."),
            Map.entry(Permissions.UPDATE_UNITE, "Soumettre le déplacement d'une unité dans l'arborescence."),
            Map.entry(Permissions.VALIDATE_UNITE, "Valider ou rejeter la création ou le déplacement d'une unité."),
            Map.entry(Permissions.CREATE_POSTE, "Soumettre la création d'un poste."),
            Map.entry(Permissions.VALIDATE_POSTE, "Valider ou rejeter la création d'un poste."),
            Map.entry(Permissions.CREATE_AFFECTATION, "Soumettre l'affectation d'un collaborateur à un poste."),
            Map.entry(Permissions.UPDATE_AFFECTATION, "Soumettre la clôture d'une affectation."),
            Map.entry(Permissions.VALIDATE_AFFECTATION, "Valider ou rejeter une affectation ou sa clôture."),
            Map.entry(Permissions.CREATE_DELEGATION, "Soumettre une délégation de pouvoir."),
            Map.entry(Permissions.VALIDATE_DELEGATION, "Valider ou rejeter une délégation de pouvoir."),
            Map.entry(Permissions.MANAGE_OBJECTIF_UNITE, "Ajouter, mettre à jour ou supprimer les objectifs opérationnels d'une unité."),
            Map.entry(Permissions.VIEW_CHEPTEL, "Consulter le cheptel : ranches, catégories, bovins, inventaires annuels et tableau de bord."),
            Map.entry(Permissions.VIEW_REFERENTIEL_TECHNIQUE, "Consulter le référentiel technique : localités, sites d'exploitation, espèces, races, produits, sanitaire, abattage, unités de mesure, conversions."),
            Map.entry(Permissions.CREATE_SITE_EXPLOITATION, "Proposer un site d'exploitation (inactif jusqu'à sa validation centrale)."),
            Map.entry(Permissions.VALIDATE_SITE_EXPLOITATION, "Valider centralement un site d'exploitation proposé, ce qui l'active."),
            Map.entry(Permissions.CREATE_REFERENTIEL_TECHNIQUE, "Enrichir le référentiel technique : localités, espèces, races, produits, sanitaire, abattage, unités de mesure, conversions."),
            Map.entry(Permissions.VIEW_DOCUMENT_GED, "Consulter et rechercher les documents de la GED, vérifier leur intégrité."),
            Map.entry(Permissions.ARCHIVE_DOCUMENT_GED, "Téléverser ou enregistrer un document dans la GED."),
            Map.entry(Permissions.SIGN_DOCUMENT_GED, "Sceller un document de la GED par une signature électronique."),
            Map.entry(Permissions.DELETE_DOCUMENT_GED, "Supprimer un document de la GED dont la durée de conservation est échue."),
            Map.entry(Permissions.VIEW_ANALYTIQUE, "Consulter les axes, sections et clés de répartition analytiques, et produire le reporting analytique."),
            Map.entry(Permissions.MANAGE_ANALYTIQUE, "Créer ou désactiver un axe, une section ou une clé de répartition, et ventiler une ligne d'écriture entre sections."),
            Map.entry(Permissions.LIST_ALL_TIERS, "Lister les tiers actifs pour les choisir, à la saisie d'une écriture."),
            Map.entry(Permissions.LIST_ALL_JOURNAUX, "Lister les journaux actifs pour les choisir, à la saisie d'une écriture."),
            Map.entry(Permissions.LIST_ALL_COMPTE, "Lister le plan comptable pour choisir un compte (écriture, tiers, banque, TVA, nature budgétaire)."),
            Map.entry(Permissions.LIST_ALL_BANKS, "Lister les banques actives pour les choisir."),
            Map.entry(Permissions.INIT_CREATE_ECRITURE, "Saisir une écriture, simuler sa TVA et la soumettre à validation."),
            Map.entry(Permissions.VIEW_ECRITURE, "Consulter les écritures, les exercices comptables, leurs périodes et les schémas d'écriture."),
            Map.entry(Permissions.MANAGE_SCHEMA_ECRITURE, "Créer un schéma d'écriture (modèle de saisie)."),
            Map.entry(Permissions.VIEW_ETATS_FINANCIERS, "Produire le livre-journal, le grand livre, la balance, le bilan, le compte de résultat, le TFT, la déclaration de TVA et le FEC."),
            Map.entry(Permissions.MANAGE_EXERCICE_COMPTABLE, "Ouvrir un exercice comptable et ses douze périodes, ouvrir ou fermer une période."),
            Map.entry(Permissions.INIT_CREATE_FISCAL_YEAR_CLOSING, "Clôturer un exercice comptable et réévaluer les soldes en devises."),
            Map.entry(Permissions.INIT_CREATE_RELEVE_BANCAIRE, "Faire entrer un relevé bancaire : saisie manuelle ou synchronisation avec la banque."),
            Map.entry(Permissions.INIT_UPDATE_RELEVE_BANCAIRE, "Rapprocher un relevé bancaire des écritures (lettrage), ce qui le marque validé."),
            Map.entry(Permissions.VIEW_FISCALITE, "Consulter les taxes, les régimes fiscaux et les seuils de gestion, et simuler un calcul fiscal."),
            Map.entry(Permissions.MANAGE_FISCALITE, "Enregistrer ou réviser une taxe, créer un régime fiscal."),
            Map.entry(Permissions.MANAGE_SEUIL_GESTION, "Enregistrer ou réviser un seuil de gestion (plafonds par domaine)."),
            Map.entry(Permissions.VIEW_REFERENTIEL_MDM, "Consulter les familles et fiches de référentiels (à date), les doublons, les modèles de documents et le tableau de bord MDM ; exporter en CSV."),
            Map.entry(Permissions.INIT_FICHE_MDM, "Soumettre une fiche de référentiel ou une nouvelle version, générer son code, importer en masse, supprimer un brouillon."),
            Map.entry(Permissions.VALIDATE_FICHE_MDM, "Valider ou rejeter une fiche de référentiel (jamais la sienne), la suspendre ou l'archiver, fusionner des doublons, enregistrer une évolution d'organigramme."),
            Map.entry(Permissions.MANAGE_REFERENTIEL_MDM, "Créer une famille de référentiel ou un modèle de document, exporter l'intégralité du référentiel (réversibilité)."),
            Map.entry(Permissions.CONFIGURE_NOTIFICATIONS, "Lire et modifier les règles de routage des notifications (événement × canal) et les modèles de messages."),
            Map.entry(Permissions.SUPERVISE_NOTIFICATIONS, "Suivre l'Outbox des notifications, réinjecter un envoi échoué, lire les notifications d'un autre utilisateur."),
            Map.entry(Permissions.SEND_NOTIFICATIONS, "Émettre à la main un message par Email, SMS, WhatsApp ou sur plusieurs canaux."),
            Map.entry(Permissions.NUMEROTER_DOCUMENT_MDM, "Attribuer un numéro à un document officiel selon le masque de son modèle."),
            Map.entry(Permissions.LIST_EMPLOYE, "Lister les dossiers du personnel, y compris les recrutements en cours, et les contrats de travail."),
            Map.entry(Permissions.VIEW_EMPLOYE, "Ouvrir le dossier d'un employé (par identifiant ou matricule) ou un contrat de travail ; consulter la grille salariale."),
            Map.entry(Permissions.CREATE_EMPLOYE, "Soumettre le recrutement d'un employé."),
            Map.entry(Permissions.UPDATE_EMPLOYE, "Soumettre la modification du dossier d'un employé."),
            Map.entry(Permissions.DELETE_EMPLOYE, "Soumettre la suppression du dossier d'un employé."),
            Map.entry(Permissions.VALIDATE_EMPLOYE, "Valider ou rejeter une demande sur un dossier du personnel ; approuver un contrat de travail au titre du DG."),
            Map.entry(Permissions.CREATE_DEROGATION, "Soumettre une dérogation temporaire d'habilitation pour un collaborateur."),
            Map.entry(Permissions.UPDATE_DEROGATION, "Soumettre la révocation d'une dérogation d'habilitation."),
            Map.entry(Permissions.VALIDATE_DEROGATION, "Valider ou rejeter l'octroi ou la révocation d'une dérogation d'habilitation."),
            Map.entry(Permissions.VIEW_DEROGATION, "Consulter les dérogations d'habilitation, en cours ou closes."),
            Map.entry(Permissions.VIEW_PAIE, "Consulter les périodes de paie, les bulletins de tous les employés et la DIPE."),
            Map.entry(Permissions.VIEW_FORMATION, "Consulter les plans de formation, les stages et les dossiers de reclassement."),
            Map.entry(Permissions.MANAGE_FORMATION, "Créer un plan de formation et ses actions, inscrire un employé, enregistrer un stagiaire, demander une rallonge, clôturer un stage, proposer un reclassement."),
            Map.entry(Permissions.ACCORDER_RALLONGE_STAGE_DG, "Accorder ou refuser la rallonge d'un stage, au titre du DG."),
            Map.entry(Permissions.VALIDER_RECLASSEMENT_DG, "Valider un reclassement indiciaire après formation, au titre du DG."),
            Map.entry(Permissions.VISER_PLAN_FORMATION_SDRH, "Apposer le premier visa du plan annuel de formation, au titre du SDRH."),
            Map.entry(Permissions.VISER_PLAN_FORMATION_DAF, "Apposer le deuxième visa du plan annuel de formation, au titre du DAF, après celui du SDRH et par une autre personne."),
            Map.entry(Permissions.APPROUVER_PLAN_FORMATION_DG, "Approuver le plan annuel de formation, au titre du DG, après les deux visas et par une troisième personne."),
            Map.entry(Permissions.LIST_PROVIDERS, "Consulter le fichier des fournisseurs et la fiche d'un fournisseur."),
            Map.entry(Permissions.CREATE_PROVIDER, "Proposer un fournisseur ou la modification de sa fiche."),
            Map.entry(Permissions.VALIDATE_PROVIDER, "Valider ou rejeter la création ou la modification d'un fournisseur."),
            Map.entry(Permissions.LIST_EXPRESSIONS, "Lister les expressions de besoin de son périmètre."),
            Map.entry(Permissions.VIEW_EXPRESSION, "Consulter une expression de besoin de son périmètre."),
            Map.entry(Permissions.CREATE_EXPRESSION, "Émettre une expression de besoin pour une structure de son périmètre."),
            Map.entry(Permissions.UPDATE_EXPRESSION, "Modifier une expression de besoin de son périmètre."),
            Map.entry(Permissions.VALIDATE_EXPRESSION, "Valider ou rejeter une expression de besoin."),
            Map.entry(Permissions.LIST_FOLDERS, "Lister les dossiers d'achat et marchés de son périmètre."),
            Map.entry(Permissions.VIEW_FOLDER, "Consulter un dossier d'achat ou un marché de son périmètre."),
            Map.entry(Permissions.CREATE_FOLDER, "Ouvrir un dossier d'achat à partir d'une expression de besoin."),
            Map.entry(Permissions.UPDATE_FOLDER, "Enregistrer les proformas de mise en concurrence d'un dossier."),
            Map.entry(Permissions.VALIDATE_FOLDER, "Valider ou rejeter un dossier d'achat."),
            Map.entry(Permissions.ENGAGE_BUDGET, "Engager un dossier d'achat sur une ligne budgétaire."),
            Map.entry(Permissions.NOTIFY_PROVIDER, "Notifier le marché ou le bon de commande au fournisseur retenu."),
            Map.entry(Permissions.LIST_RECEPTIONS, "Lister les procès-verbaux de réception de son périmètre."),
            Map.entry(Permissions.CREATE_RECEPTION, "Enregistrer le procès-verbal de réception d'une livraison."),
            Map.entry(Permissions.VALIDATE_RECEPTION, "Valider ou rejeter un procès-verbal de réception."),
            Map.entry(Permissions.LIQUIDATE_INVOICE, "Proposer la liquidation de la facture d'une réception."),
            Map.entry(Permissions.VALIDATE_LIQUIDATION, "Valider ou rejeter la liquidation d'une facture."),
            Map.entry(Permissions.ACHATS_TOUTES_STRUCTURES, "Agir sur les achats de toutes les structures (sans elle : le sous-arbre de son unité d'affectation).")
    );

    private final List<PermissionDescriptor> catalog;
    private final UtilsService utilsService;

    public PermissionCatalogService(UtilsService utilsService) {
        this.utilsService = utilsService;
        this.catalog = Arrays.stream(Permissions.values())
                .map(this::toDescriptor)
                .toList();
    }

    /**
     * Le catalogue sert à l'attribution des habilitations : le lire relève de la
     * consultation des droits des utilisateurs, pas de n'importe quelle session.
     */
    public List<PermissionDescriptor> listAll(String domaineFilter) {
        utilsService.hasPermission(Permissions.GET_FULL_USER_INFO);
        if (domaineFilter == null || domaineFilter.isBlank()) {
            return catalog;
        }
        String normalized = domaineFilter.trim().toUpperCase(Locale.ROOT);
        return catalog.stream()
                .filter(item -> item.domaine().equalsIgnoreCase(normalized))
                .toList();
    }

    public List<PermissionDomainGroup> listGroupedByDomain() {
        utilsService.hasPermission(Permissions.GET_FULL_USER_INFO);
        Map<String, List<PermissionDescriptor>> grouped = catalog.stream()
                .collect(Collectors.groupingBy(
                        PermissionDescriptor::domaine,
                        LinkedHashMap::new,
                        Collectors.toList()
                ));

        return grouped.entrySet().stream()
                .map(e -> new PermissionDomainGroup(
                        e.getKey(),
                        DOMAIN_LABELS.getOrDefault(e.getKey(), e.getKey()),
                        e.getValue()
                ))
                .toList();
    }

    private PermissionDescriptor toDescriptor(Permissions p) {
        String code = p.name();
        String domaine = resolveDomain(code);
        String domaineLibelle = DOMAIN_LABELS.getOrDefault(domaine, domaine);
        String libelle = buildHumanLabel(code);
        String description = CUSTOM_DESCRIPTIONS.getOrDefault(p, libelle + " (" + domaineLibelle + ").");
        return new PermissionDescriptor(code, domaine, domaineLibelle, libelle, description);
    }

    private String resolveDomain(String code) {
        if (code.startsWith("SYSTEM_") || code.startsWith("AUDIT_")) return "SYSTEME";
        if (code.startsWith("WORKFLOW_")) return "WORKFLOW";
        if (code.endsWith("_DOCUMENT_GED")) return "GED";
        if (code.endsWith("_SITE_EXPLOITATION") || code.endsWith("_REFERENTIEL_TECHNIQUE")) return "REFERENTIELS";
        if (code.endsWith("_REGIE")) return "TRESORERIE";
        if (code.endsWith("_ANALYTIQUE")) return "ANALYTIQUE";
        if (code.endsWith("_FISCALITE") || code.endsWith("_SEUIL_GESTION")) return "FISCALITE";
        if (code.endsWith("_MDM")) return "MDM";
        if (code.endsWith("_NOTIFICATIONS")) return "NOTIFICATIONS";
        if (code.endsWith("_FORMATION") || code.contains("PLAN_FORMATION")
                || code.contains("RALLONGE_STAGE") || code.contains("RECLASSEMENT")) return "FORMATION";
        if (code.equals("ENGAGE_BUDGET")) return "ACHATS";
        if (code.contains("BUDGET")) return "BUDGET";
        if (code.contains("PAIE")) return "PAIE";
        if (code.contains("EMPLOYE") || code.contains("DEROGATION")) return "RH";
        if (code.contains("ORGANIGRAMME") || code.contains("UNITE") || code.contains("POSTE")
                || code.contains("AFFECTATION") || code.contains("DELEGATION")) return "ORGANIGRAMME";
        if (code.contains("APPROVISIONNEMENT") || code.contains("DEPENSE_REGIE")) return "TRESORERIE";
        if (code.contains("BOVIN") || code.contains("CHEPTEL") || code.contains("HERD")) return "PASTORAL";
        if (code.contains("BANK") || code.contains("RELEVE_BANCAIRE")) return "BANQUES";
        if (code.contains("TIERS")) return "TIERS";
        if (code.contains("COMPTE")) return "COMPTES";
        if (code.contains("JOURNAL") || code.contains("JOURNAUX")) return "JOURNAUX";
        if (code.contains("IMMOBILISATION")) return "IMMOBILISATIONS";
        if (code.contains("ECRITURE")) return "ECRITURES";
        if (code.contains("ETATS_FINANCIERS")) return "ETATS_FINANCIERS";
        if (code.contains("FISCAL_YEAR_CLOSING") || code.contains("EXERCICE_COMPTABLE")) return "CLOTURE";
        if (code.contains("USER")) return "UTILISATEURS";
        return "ACHATS";
    }

    private String buildHumanLabel(String code) {
        String prefix = "";
        String target = code;
        if (code.startsWith("INIT_CREATE_")) {
            prefix = "Initier la création : ";
            target = code.substring("INIT_CREATE_".length());
        } else if (code.startsWith("INIT_UPDATE_")) {
            prefix = "Initier la modification : ";
            target = code.substring("INIT_UPDATE_".length());
        } else if (code.startsWith("VALIDATE_OR_REJECT_")) {
            prefix = "Valider ou rejeter : ";
            target = code.substring("VALIDATE_OR_REJECT_".length());
        } else if (code.startsWith("GET_FULL_") && code.endsWith("_INFO")) {
            prefix = "Consulter en détail : ";
            target = code.substring("GET_FULL_".length(), code.length() - "_INFO".length());
        } else if (code.startsWith("GET_") && code.endsWith("_INFO")) {
            prefix = "Consulter : ";
            target = code.substring("GET_".length(), code.length() - "_INFO".length());
        } else if (code.startsWith("LIST_ALL_")) {
            prefix = "Lister : ";
            target = code.substring("LIST_ALL_".length());
        } else if (code.startsWith("LIST_")) {
            prefix = "Lister : ";
            target = code.substring("LIST_".length());
        } else if (code.startsWith("VIEW_")) {
            prefix = "Consulter : ";
            target = code.substring("VIEW_".length());
        } else if (code.startsWith("CREATE_")) {
            prefix = "Créer : ";
            target = code.substring("CREATE_".length());
        } else if (code.startsWith("UPDATE_")) {
            prefix = "Modifier : ";
            target = code.substring("UPDATE_".length());
        } else if (code.startsWith("DELETE_")) {
            prefix = "Supprimer : ";
            target = code.substring("DELETE_".length());
        } else if (code.startsWith("VALIDATE_")) {
            prefix = "Valider : ";
            target = code.substring("VALIDATE_".length());
        }

        String humanTarget = Arrays.stream(target.toLowerCase(Locale.ROOT).split("_"))
                .filter(s -> !s.isBlank())
                .collect(Collectors.joining(" "));
        if (prefix.isEmpty() && !humanTarget.isEmpty()) {
            return Character.toUpperCase(humanTarget.charAt(0)) + humanTarget.substring(1);
        }
        return prefix + humanTarget;
    }
}

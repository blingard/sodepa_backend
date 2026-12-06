package com.sodepa.erp.utils;

/**
 * Composant applicatif `Permissions` du système ERP SODEPA.
 */
public enum Permissions {
    // Banques
    INIT_CREATE_BANK,
    INIT_UPDATE_BANK_INFO,
    GET_FULL_BANK_INFO,
    VALIDATE_OR_REJECT_BANK_INFO,
    LIST_ALL_BANKS,

    // Tiers
    INIT_CREATE_TIERS,
    INIT_UPDATE_TIERS,
    GET_FULL_TIERS_INFO,
    VALIDATE_OR_REJECT_TIERS,
    /**
     * Lister les tiers actifs, sous leur forme résumée, pour les choisir
     * (saisie d'une écriture). La fiche complète reste sous GET_FULL_TIERS_INFO.
     */
    LIST_ALL_TIERS,

    // Comptes
    INIT_CREATE_COMPTE,
    INIT_UPDATE_COMPTE,
    GET_FULL_COMPTE_INFO,
    VALIDATE_OR_REJECT_COMPTE,
    LIST_ALL_COMPTE,

    // Journaux
    INIT_CREATE_JOURNAL,
    INIT_UPDATE_JOURNAL,
    GET_FULL_JOURNAL_INFO,
    VALIDATE_OR_REJECT_JOURNAL,
    /**
     * Lister les journaux actifs, sous leur forme résumée, pour les choisir
     * (saisie d'une écriture). Ne pas confondre avec LIST_ALL_JOURNAL,
     * supprimée par le changelog 43.0 faute de route.
     */
    LIST_ALL_JOURNAUX,

    // Immobilisations
    INIT_CREATE_IMMOBILISATION,
    INIT_UPDATE_IMMOBILISATION,
    GET_FULL_IMMOBILISATION_INFO,
    VALIDATE_OR_REJECT_IMMOBILISATION,

    // Écritures
    /** Saisir une écriture, simuler sa TVA et la soumettre à validation. */
    INIT_CREATE_ECRITURE,
    VALIDATE_OR_REJECT_ECRITURE,
    /**
     * Consulter les écritures, les exercices comptables, leurs périodes et
     * les schémas d'écriture.
     */
    VIEW_ECRITURE,
    /** Créer un schéma d'écriture (modèle de saisie). */
    MANAGE_SCHEMA_ECRITURE,

    // États financiers
    /**
     * Produire les états et déclarations tirés des écritures : livre-journal,
     * grand livre, balance, bilan, compte de résultat, TFT, déclaration de
     * TVA et fichier des écritures comptables (FEC).
     */
    VIEW_ETATS_FINANCIERS,

    // Comptabilité analytique (axes, sections, clés de répartition, reporting)
    /**
     * Consulter les axes, sections et clés de répartition analytiques et
     * produire le reporting analytique. Ces routes s'ouvraient avec les
     * permissions d'écriture comptable ou celles de l'ancien budget.
     */
    VIEW_ANALYTIQUE,
    /**
     * Créer ou désactiver un axe, une section ou une clé de répartition, et
     * ventiler une ligne d'écriture entre sections.
     */
    MANAGE_ANALYTIQUE,

    // Utilisateurs
    INIT_CREATE_USER,
    INIT_UPDATE_USER,
    GET_FULL_USER_INFO,
    VALIDATE_OR_REJECT_USER,

    // Relevés Bancaires
    LIST_RELEVE_BANCAIRE,
    /** Faire entrer un relevé : saisie manuelle ou synchronisation avec la banque. */
    INIT_CREATE_RELEVE_BANCAIRE,
    /** Rapprocher un relevé des écritures (lettrage), ce qui le marque validé. */
    INIT_UPDATE_RELEVE_BANCAIRE,

    // Organigramme
    GET_ORGANIGRAMME_INFO,
    INIT_CREATE_ORGANIGRAMME,
    INIT_UPDATE_ORGANIGRAMME,
    VALIDATE_OR_REJECT_ORGANIGRAMME,

    // Fiscalité et seuils de gestion (REF-04)
    /**
     * Consulter les taxes, les régimes fiscaux et les seuils de gestion, et
     * simuler un calcul fiscal.
     */
    VIEW_FISCALITE,
    /** Enregistrer ou réviser une taxe, créer un régime fiscal. */
    MANAGE_FISCALITE,
    /**
     * Enregistrer ou réviser un seuil de gestion (plafonds par domaine). Ces
     * routes s'ouvraient avec BUDGET_CLOTURE_EXERCICE, sans rapport.
     */
    MANAGE_SEUIL_GESTION,

    // Gouvernance des référentiels (MDM : REF-01, REF-02, REF-07, EP-REF-08)
    /**
     * Consulter les familles, les fiches (à date), les doublons potentiels,
     * les modèles de documents et le tableau de bord ; exporter une famille en
     * CSV ou le pack hors ligne d'une unité. L'historique des évolutions
     * d'organigramme se lit avec GET_ORGANIGRAMME_INFO.
     */
    VIEW_REFERENTIEL_MDM,
    /**
     * Soumettre une fiche ou une nouvelle version, générer son code, importer
     * en masse (en brouillon), supprimer un brouillon.
     */
    INIT_FICHE_MDM,
    /**
     * Décider d'une fiche (propriétaire métier, jamais son auteur ni la
     * Cellule Informatique), la suspendre ou l'archiver, fusionner des
     * doublons, enregistrer une évolution d'organigramme (effet immédiat).
     */
    VALIDATE_FICHE_MDM,
    /**
     * Administrer le référentiel : créer une famille ou un modèle de document,
     * exporter l'intégralité du référentiel (réversibilité).
     */
    MANAGE_REFERENTIEL_MDM,
    /** Attribuer un numéro à un document officiel selon le masque de son modèle. */
    NUMEROTER_DOCUMENT_MDM,

    // Notifications : paramétrage, supervision, émission à la main
    /**
     * Lire et modifier les règles de routage événement × canal et les modèles
     * de messages, prévisualiser un modèle.
     */
    CONFIGURE_NOTIFICATIONS,
    /**
     * Suivre l'Outbox (compteurs, réinjection d'une entrée échouée) et lire
     * les notifications reçues par un autre utilisateur. Les siennes, chacun
     * les lit sans permission.
     */
    SUPERVISE_NOTIFICATIONS,
    /** Émettre à la main un message (Email, SMS, WhatsApp ou multi-canal). */
    SEND_NOTIFICATIONS,

    // Exercices comptables et clôture
    /** Ouvrir un exercice comptable (et ses douze périodes), ouvrir ou fermer une période. */
    MANAGE_EXERCICE_COMPTABLE,
    /** Clôturer un exercice comptable et réévaluer les soldes en devises. */
    INIT_CREATE_FISCAL_YEAR_CLOSING,

    // Achats - Fournisseurs
    LIST_PROVIDERS,
    CREATE_PROVIDER,
    VALIDATE_PROVIDER,

    // Achats - Expressions de Besoins
    LIST_EXPRESSIONS,
    CREATE_EXPRESSION,
    VALIDATE_EXPRESSION,
    VIEW_EXPRESSION,
    UPDATE_EXPRESSION,

    // Achats - Dossiers / Marchés
    LIST_FOLDERS,
    CREATE_FOLDER,
    VIEW_FOLDER,
    VALIDATE_FOLDER,
    UPDATE_FOLDER,

    // Achats - Engagement budgétaire d'un dossier de marché
    ENGAGE_BUDGET,

    // Achats - Notification
    NOTIFY_PROVIDER,

    // Achats - Réceptions Techniques
    LIST_RECEPTIONS,
    CREATE_RECEPTION,
    VALIDATE_RECEPTION,

    // Achats - Liquidation Facture
    LIQUIDATE_INVOICE,
    VALIDATE_LIQUIDATION,

    /**
     * Agir sur les achats de toutes les structures (fonctions centrales : DG, DAF, marchés,
     * budget, audit interne). Sans elle, on n'agit que dans le sous-arbre de son unité
     * d'affectation. Remplace le passe-droit du code de poste {@code POSTE_DG} et de
     * {@code WORKFLOW_SUPERVISION}.
     */
    ACHATS_TOUTES_STRUCTURES,

    // RH - Gestion du Personnel & Dérogations
    /** Lister les dossiers du personnel et les contrats de travail (son propre dossier se lit par /rh/mon-dossier). */
    LIST_EMPLOYE,
    /** Ouvrir un dossier du personnel ou un contrat de travail, consulter la grille salariale. */
    VIEW_EMPLOYE,
    CREATE_EMPLOYE,
    VALIDATE_EMPLOYE,
    UPDATE_EMPLOYE,
    DELETE_EMPLOYE,
    CREATE_DEROGATION,
    VALIDATE_DEROGATION,
    UPDATE_DEROGATION,
    /**
     * Consulter les dérogations d'habilitation, en cours ou closes. La liste
     * s'ouvrait à toute session, alors qu'elle dit qui détient quel droit hors
     * de son poste.
     */
    VIEW_DEROGATION,

    // Formation du personnel, stages et reclassements (Service de la formation)
    /** Consulter les plans de formation, les stages et les dossiers de reclassement. */
    VIEW_FORMATION,
    /**
     * Travail du Chef Service Formation : créer un plan et ses actions, inscrire
     * un employé, enregistrer un stagiaire, demander une rallonge, clôturer un
     * stage, proposer un reclassement. Ces routes s'ouvraient avec la création
     * ou la modification d'une fiche d'employé.
     */
    MANAGE_FORMATION,

    // Formation : trois visas du plan annuel, dans l'ordre et par trois personnes distinctes
    /** Apposer le premier visa du plan de formation, au titre du SDRH. */
    VISER_PLAN_FORMATION_SDRH,
    /** Apposer le deuxième visa du plan de formation, au titre du DAF. */
    VISER_PLAN_FORMATION_DAF,
    /** Approuver le plan de formation, au titre du DG, après les deux visas. */
    APPROUVER_PLAN_FORMATION_DG,
    /**
     * Accorder ou refuser la rallonge d'un stage, au titre du DG (demande reçue
     * au moins deux semaines avant la fin du stage). S'ouvrait avec la
     * validation d'une fiche d'employé.
     */
    ACCORDER_RALLONGE_STAGE_DG,
    /**
     * Valider un reclassement indiciaire après formation, au titre du DG.
     * S'ouvrait avec la validation d'une fiche d'employé.
     */
    VALIDER_RECLASSEMENT_DG,

    // Organigramme - Structures, Postes, Affectations, Délégations
    CREATE_UNITE,
    VALIDATE_UNITE,
    UPDATE_UNITE,
    CREATE_POSTE,
    VALIDATE_POSTE,
    CREATE_AFFECTATION,
    VALIDATE_AFFECTATION,
    UPDATE_AFFECTATION,
    CREATE_DELEGATION,
    VALIDATE_DELEGATION,
    /**
     * Ajouter, mettre à jour ou supprimer les objectifs opérationnels d'une
     * unité. Ces routes s'ouvraient aussi avec les permissions de l'ancien
     * budget ({@code CREATE_BUDGET_PLAN}, {@code UPDATE_BUDGET_PLAN}).
     */
    MANAGE_OBJECTIF_UNITE,

    // Trésorerie & Régies
    CREATE_APPROVISIONNEMENT,
    VALIDATE_APPROVISIONNEMENT,
    /**
     * Viser, au titre du DAF, le déblocage d'un approvisionnement de régie
     * (première des deux signatures).
     */
    SIGNER_DAF_APPROVISIONNEMENT,
    /**
     * Approuver, au titre du DG, le déblocage d'un approvisionnement de régie
     * (seconde signature, qui crédite la caisse). Incompatible avec
     * {@link #SIGNER_DAF_APPROVISIONNEMENT} (règle SOD-TRE-001) : la double
     * signature n'a de sens que si deux personnes distinctes l'apposent.
     */
    SIGNER_DG_APPROVISIONNEMENT,
    CREATE_DEPENSE_REGIE,
    VALIDATE_DEPENSE_REGIE,
    /**
     * Consulter les régies, leurs approvisionnements et leurs dépenses. La
     * lecture s'ouvrait aussi avec {@code VIEW_BUDGET}, une permission de
     * l'ancien budget.
     */
    VIEW_REGIE,

    // Pastoral & Cheptel
    /**
     * Consulter le cheptel : ranches, catégories, bovins, inventaires annuels
     * (herd compositions) et tableau de bord. Ces lectures étaient ouvertes à
     * toute session.
     */
    VIEW_CHEPTEL,
    CREATE_BOVIN,
    VALIDATE_BOVIN,
    UPDATE_BOVIN,
    CREATE_MOUVEMENT_CHEPTEL,
    CREATE_SORTIE_CHEPTEL,
    GENERATE_HERD_COMPOSITION,
    VALIDATE_HERD_COMPOSITION,

    // Référentiel technique (sites, zootechnie, sanitaire, abattage, unités de mesure)
    /**
     * Consulter le référentiel technique : localités, sites d'exploitation,
     * espèces, races, produits animaux, éléments sanitaires, normes d'abattage,
     * unités de mesure et conversions. Ces lectures étaient ouvertes à toute
     * session.
     */
    VIEW_REFERENTIEL_TECHNIQUE,
    /**
     * Proposer un site d'exploitation. Le site reste inactif tant qu'il n'est
     * pas validé centralement, sauf si son auteur détient aussi
     * {@link #VALIDATE_SITE_EXPLOITATION}.
     */
    CREATE_SITE_EXPLOITATION,
    /** Valider centralement un site d'exploitation proposé, ce qui l'active. */
    VALIDATE_SITE_EXPLOITATION,
    /**
     * Enrichir le référentiel technique : localités, espèces, races, produits
     * animaux, éléments sanitaires, normes d'abattage, unités de mesure et
     * règles de conversion. Ces routes s'ouvraient avec les permissions du
     * cheptel ({@code CREATE_BOVIN}) ou des unités organisationnelles
     * ({@code CREATE_UNITE}), sans rapport avec ce référentiel.
     */
    CREATE_REFERENTIEL_TECHNIQUE,

    // Paie
    /**
     * Consulter les périodes de paie, les bulletins de tous les employés et la
     * DIPE. Les bulletins s'ouvraient aussi avec la lecture des fiches d'employé
     * ou n'importe quelle permission de paie ; chacun lit les siens sans elle
     * ({@code /paie/mes-bulletins}).
     */
    VIEW_PAIE,
    CREATE_PERIODE_PAIE,
    VALIDATE_PERIODE_PAIE,
    CALCULATE_PAIE,
    CLOSE_PERIODE_PAIE,
    CREATE_VARIABLE_PAIE,
    VALIDATE_VARIABLE_PAIE,

    // Budget — clôture de l'exercice (les permissions de l'ancien module
    // budget, supprimé, l'ont été avec lui : changelog 43.0)
    /** Clôture de l’exercice budgétaire — DAF/DG uniquement */
    BUDGET_CLOTURE_EXERCICE,

    // Gestion budgétaire reconstruite (paquet budgetaire, US-BUD-1xx)
    /** Lire les exercices budgétaires et leur état. */
    GET_BUDGET_EXERCICE_INFO,
    /** Demander la création d'un exercice budgétaire (chef du Service du Budget). */
    INIT_CREATE_BUDGET_EXERCICE,
    /** Valider ou rejeter une demande portant sur un exercice budgétaire. */
    VALIDATE_OR_REJECT_BUDGET_EXERCICE,
    /** Lire la nomenclature budgétaire (programmes, actions) et ses fiches. */
    GET_BUDGET_NOMENCLATURE_INFO,
    /** Demander la création d'un programme ou d'une action (chef du Service du Budget). */
    INIT_CREATE_BUDGET_NOMENCLATURE,
    /** Demander la modification, la désactivation ou la réactivation d'un élément de la nomenclature. */
    INIT_UPDATE_BUDGET_NOMENCLATURE,
    /** Valider ou rejeter une demande portant sur la nomenclature budgétaire. */
    VALIDATE_OR_REJECT_BUDGET_NOMENCLATURE,
    /** Lire les structures budgétaires, leur ordonnateur et leur service d'engagement. */
    GET_BUDGET_STRUCTURE_INFO,
    /** Demander la déclaration d'une unité comme structure budgétaire (chef du Service du Budget). */
    INIT_CREATE_BUDGET_STRUCTURE,
    /** Demander la modification, la désactivation ou la réactivation d'une structure budgétaire. */
    INIT_UPDATE_BUDGET_STRUCTURE,
    /** Valider ou rejeter une demande portant sur une structure budgétaire. */
    VALIDATE_OR_REJECT_BUDGET_STRUCTURE,
    /** Lire les natures budgétaires et leur compte SYSCOHADA. */
    GET_BUDGET_NATURE_INFO,
    /** Demander la création d'une nature budgétaire (chef du Service du Budget). */
    INIT_CREATE_BUDGET_NATURE,
    /** Demander la modification, la désactivation ou la réactivation d'une nature budgétaire. */
    INIT_UPDATE_BUDGET_NATURE,
    /** Valider ou rejeter une demande portant sur une nature budgétaire. */
    VALIDATE_OR_REJECT_BUDGET_NATURE,
    /** Lire les sources de financement. */
    GET_BUDGET_SOURCE_FINANCEMENT_INFO,
    /** Demander la création d'une source de financement (chef du Service du Budget). */
    INIT_CREATE_BUDGET_SOURCE_FINANCEMENT,
    /** Demander la modification, la désactivation ou la réactivation d'une source de financement. */
    INIT_UPDATE_BUDGET_SOURCE_FINANCEMENT,
    /** Valider ou rejeter une demande portant sur une source de financement. */
    VALIDATE_OR_REJECT_BUDGET_SOURCE_FINANCEMENT,
    /** Lire les seuils et paramètres datés et leur historique. */
    GET_BUDGET_PARAMETRE_INFO,
    /** Demander une nouvelle valeur datée d'un seuil ou paramètre, ou l'annulation d'une valeur programmée. */
    INIT_UPDATE_BUDGET_PARAMETRE,
    /** Valider ou rejeter une demande portant sur un seuil ou paramètre. */
    VALIDATE_OR_REJECT_BUDGET_PARAMETRE,
    /** Lire les lignes budgétaires d'un exercice et leurs montants. */
    GET_BUDGET_LIGNE_INFO,
    /** Demander la création d'une ligne budgétaire (chef du Service du Budget). */
    INIT_CREATE_BUDGET_LIGNE,
    /** Demander la modification ou la suppression d'une ligne d'un exercice en préparation. */
    INIT_UPDATE_BUDGET_LIGNE,
    /** Valider ou rejeter une demande portant sur une ligne budgétaire. */
    VALIDATE_OR_REJECT_BUDGET_LIGNE,

    // GED : jusqu'ici ouverte par huit permissions d'autres domaines (achats,
    // comptabilité, RH, ancien budget, workflow).
    /** Consulter, rechercher les documents de la GED et vérifier leur intégrité. */
    VIEW_DOCUMENT_GED,
    /** Téléverser ou enregistrer un document dans la GED (nouvelle version si le fichier existe). */
    ARCHIVE_DOCUMENT_GED,
    /** Sceller un document de la GED par une signature électronique, au nom de l'utilisateur connecté. */
    SIGN_DOCUMENT_GED,
    /** Supprimer un document de la GED dont la durée légale de conservation est échue. */
    DELETE_DOCUMENT_GED,

    // Workflow Universel
    /**
     * Consulter le catalogue des métiers et des circuits, créer, modifier,
     * activer ou désactiver un circuit, ses étapes et ses acteurs.
     */
    WORKFLOW_CONFIG,
    /**
     * Consulter toutes les instances de workflow et leurs états, suivre les SLA.
     * Permission de lecture : elle ne permet ni de décider ni d'initier à la
     * place d'un autre (voir {@link #WORKFLOW_SUBSTITUTION}).
     */
    WORKFLOW_SUPERVISION,
    /**
     * Décider une tâche de circuit dont on est l'acteur : approuver, rejeter,
     * demander un complément, ou reprendre une opération renvoyée en révision.
     */
    WORKFLOW_DECISION,
    /**
     * Agir à la place d'un autre acteur d'un circuit : décider une tâche
     * assignée à quelqu'un d'autre, ou initier un circuit pour le compte d'un
     * autre utilisateur. Chaque usage est tracé dans l'historique du circuit.
     */
    WORKFLOW_SUBSTITUTION,

    // Administration système, supervision & audit global
    /** Consulter et modifier les paramètres système, purger leur cache. */
    SYSTEM_CONFIG,
    /** Accéder aux sondes et métriques techniques (/actuator/**). */
    SYSTEM_MONITORING,
    /**
     * Consulter les journaux globaux d'audit archivés dans ClickHouse (transactions
     * et activités de tous les utilisateurs). S'ouvrait aussi avec la supervision
     * ou le paramétrage du workflow, ou la lecture des fiches utilisateur.
     */
    AUDIT_GLOBAL_READ
}

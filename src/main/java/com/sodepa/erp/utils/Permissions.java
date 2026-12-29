package com.sodepa.erp.utils;

/**
 * Habilitations fines de l'ERP SODEPA : une valeur par action protégée.
 * <p>
 * Chaque valeur déclare son domaine et sa description. Le catalogue
 * ({@code GET /api/permissions}) les rend telles quelles : il les devinait
 * auparavant d'après des morceaux du nom, si bien qu'une permission nouvelle
 * tombait dans un domaine étranger sans que rien ne le signale. Le compilateur
 * exige désormais les deux.
 */
public enum Permissions {
    // Banques
    INIT_CREATE_BANK(DomainePermission.BANQUES, "Soumettre la création d'une banque."),
    INIT_UPDATE_BANK_INFO(DomainePermission.BANQUES, "Soumettre la modification d'une banque."),
    GET_FULL_BANK_INFO(DomainePermission.BANQUES, "Consulter le détail d'une banque."),
    VALIDATE_OR_REJECT_BANK_INFO(DomainePermission.BANQUES, "Valider ou rejeter une demande sur une banque."),
    LIST_ALL_BANKS(DomainePermission.BANQUES, "Lister les banques actives pour les choisir."),

    // Tiers
    INIT_CREATE_TIERS(DomainePermission.TIERS, "Soumettre la création d'un tiers."),
    INIT_UPDATE_TIERS(DomainePermission.TIERS, "Soumettre la modification d'un tiers."),
    GET_FULL_TIERS_INFO(DomainePermission.TIERS, "Consulter le détail d'un tiers."),
    VALIDATE_OR_REJECT_TIERS(DomainePermission.TIERS, "Valider ou rejeter une demande sur un tiers."),
    /**
     * Lister les tiers actifs, sous leur forme résumée, pour les choisir
     * (saisie d'une écriture). La fiche complète reste sous GET_FULL_TIERS_INFO.
     */
    LIST_ALL_TIERS(DomainePermission.TIERS, "Lister les tiers actifs pour les choisir, à la saisie d'une écriture."),

    // Comptes
    INIT_CREATE_COMPTE(DomainePermission.COMPTES, "Soumettre la création d'un compte du plan comptable."),
    INIT_UPDATE_COMPTE(DomainePermission.COMPTES, "Soumettre la modification d'un compte du plan comptable."),
    GET_FULL_COMPTE_INFO(DomainePermission.COMPTES, "Consulter le détail d'un compte du plan comptable."),
    VALIDATE_OR_REJECT_COMPTE(DomainePermission.COMPTES, "Valider ou rejeter une demande sur un compte du plan comptable."),
    LIST_ALL_COMPTE(DomainePermission.COMPTES, "Lister le plan comptable pour choisir un compte (écriture, tiers, banque, TVA, nature budgétaire)."),

    // Journaux
    INIT_CREATE_JOURNAL(DomainePermission.JOURNAUX, "Soumettre la création d'un journal comptable."),
    INIT_UPDATE_JOURNAL(DomainePermission.JOURNAUX, "Soumettre la modification d'un journal comptable."),
    GET_FULL_JOURNAL_INFO(DomainePermission.JOURNAUX, "Consulter le détail d'un journal comptable."),
    VALIDATE_OR_REJECT_JOURNAL(DomainePermission.JOURNAUX, "Valider ou rejeter une demande sur un journal comptable."),
    /**
     * Lister les journaux actifs, sous leur forme résumée, pour les choisir
     * (saisie d'une écriture). Ne pas confondre avec LIST_ALL_JOURNAL,
     * supprimée par le changelog 43.0 faute de route.
     */
    LIST_ALL_JOURNAUX(DomainePermission.JOURNAUX, "Lister les journaux actifs pour les choisir, à la saisie d'une écriture."),

    // Immobilisations
    INIT_CREATE_IMMOBILISATION(DomainePermission.IMMOBILISATIONS, "Soumettre la création d'une immobilisation."),
    INIT_UPDATE_IMMOBILISATION(DomainePermission.IMMOBILISATIONS, "Soumettre la modification d'une immobilisation."),
    GET_FULL_IMMOBILISATION_INFO(DomainePermission.IMMOBILISATIONS, "Consulter le détail d'une immobilisation."),
    VALIDATE_OR_REJECT_IMMOBILISATION(DomainePermission.IMMOBILISATIONS, "Valider ou rejeter une demande sur une immobilisation."),

    // Écritures
    /** Saisir une écriture, simuler sa TVA et la soumettre à validation. */
    INIT_CREATE_ECRITURE(DomainePermission.ECRITURES, "Saisir une écriture, simuler sa TVA et la soumettre à validation."),
    VALIDATE_OR_REJECT_ECRITURE(DomainePermission.ECRITURES, "Valider ou rejeter une demande sur une écriture."),
    /**
     * Consulter les écritures, les exercices comptables, leurs périodes et
     * les schémas d'écriture.
     */
    VIEW_ECRITURE(DomainePermission.ECRITURES, "Consulter les écritures, les exercices comptables, leurs périodes et les schémas d'écriture."),
    /** Créer un schéma d'écriture (modèle de saisie). */
    MANAGE_SCHEMA_ECRITURE(DomainePermission.ECRITURES, "Créer un schéma d'écriture (modèle de saisie)."),

    // États financiers
    /**
     * Produire les états et déclarations tirés des écritures : livre-journal,
     * grand livre, balance, bilan, compte de résultat, TFT, déclaration de
     * TVA et fichier des écritures comptables (FEC).
     */
    VIEW_ETATS_FINANCIERS(DomainePermission.ETATS_FINANCIERS, "Produire le livre-journal, le grand livre, la balance, le bilan, le compte de résultat, le TFT, la déclaration de TVA et le FEC."),

    // Comptabilité analytique (axes, sections, clés de répartition, reporting)
    /**
     * Consulter les axes, sections et clés de répartition analytiques et
     * produire le reporting analytique. Ces routes s'ouvraient avec les
     * permissions d'écriture comptable ou celles de l'ancien budget.
     */
    VIEW_ANALYTIQUE(DomainePermission.ANALYTIQUE, "Consulter les axes, sections et clés de répartition analytiques, et produire le reporting analytique."),
    /**
     * Créer ou désactiver un axe, une section ou une clé de répartition, et
     * ventiler une ligne d'écriture entre sections.
     */
    MANAGE_ANALYTIQUE(DomainePermission.ANALYTIQUE, "Créer ou désactiver un axe, une section ou une clé de répartition, et ventiler une ligne d'écriture entre sections."),

    // Utilisateurs
    INIT_CREATE_USER(DomainePermission.UTILISATEURS, "Soumettre la création d'un compte utilisateur."),
    INIT_UPDATE_USER(DomainePermission.UTILISATEURS, "Soumettre la modification d'un compte utilisateur."),
    GET_FULL_USER_INFO(DomainePermission.UTILISATEURS, "Consulter le détail d'un compte utilisateur."),
    VALIDATE_OR_REJECT_USER(DomainePermission.UTILISATEURS, "Valider ou rejeter une demande sur un compte utilisateur."),

    // Relevés Bancaires
    LIST_RELEVE_BANCAIRE(DomainePermission.BANQUES, "Consulter les relevés bancaires."),
    /** Faire entrer un relevé : saisie manuelle ou synchronisation avec la banque. */
    INIT_CREATE_RELEVE_BANCAIRE(DomainePermission.BANQUES, "Faire entrer un relevé bancaire : saisie manuelle ou synchronisation avec la banque."),
    /** Rapprocher un relevé des écritures (lettrage), ce qui le marque validé. */
    INIT_UPDATE_RELEVE_BANCAIRE(DomainePermission.BANQUES, "Rapprocher un relevé bancaire des écritures (lettrage), ce qui le marque validé."),

    // Organigramme
    GET_ORGANIGRAMME_INFO(DomainePermission.ORGANIGRAMME, "Consulter l'organigramme : arborescence, unités, postes, chaîne hiérarchique, délégations actives, versions, types de structures, objectifs des unités."),
    INIT_CREATE_ORGANIGRAMME(DomainePermission.ORGANIGRAMME, "Créer un projet de version d'organigramme ou un type de structure."),
    INIT_UPDATE_ORGANIGRAMME(DomainePermission.ORGANIGRAMME, "Modifier ou désactiver un type de structure."),
    VALIDATE_OR_REJECT_ORGANIGRAMME(DomainePermission.ORGANIGRAMME, "Mettre en vigueur une version d'organigramme (l'approbateur enregistré est la personne connectée)."),

    // Fiscalité et seuils de gestion (REF-04)
    /**
     * Consulter les taxes, les régimes fiscaux et les seuils de gestion, et
     * simuler un calcul fiscal.
     */
    VIEW_FISCALITE(DomainePermission.FISCALITE, "Consulter les taxes, les régimes fiscaux et les seuils de gestion, et simuler un calcul fiscal."),
    /** Enregistrer ou réviser une taxe, créer un régime fiscal. */
    MANAGE_FISCALITE(DomainePermission.FISCALITE, "Enregistrer ou réviser une taxe, créer un régime fiscal."),
    /**
     * Enregistrer ou réviser un seuil de gestion (plafonds par domaine). Ces
     * routes s'ouvraient avec BUDGET_CLOTURE_EXERCICE, sans rapport.
     */
    MANAGE_SEUIL_GESTION(DomainePermission.FISCALITE, "Enregistrer ou réviser un seuil de gestion (plafonds par domaine)."),

    // Gouvernance des référentiels (MDM : REF-01, REF-02, REF-07, EP-REF-08)
    /**
     * Consulter les familles, les fiches (à date), les doublons potentiels,
     * les modèles de documents et le tableau de bord ; exporter une famille en
     * CSV ou le pack hors ligne d'une unité. L'historique des évolutions
     * d'organigramme se lit avec GET_ORGANIGRAMME_INFO.
     */
    VIEW_REFERENTIEL_MDM(DomainePermission.MDM, "Consulter les familles et fiches de référentiels (à date), les doublons, les modèles de documents et le tableau de bord MDM ; exporter en CSV."),
    /**
     * Soumettre une fiche ou une nouvelle version, générer son code, importer
     * en masse (en brouillon), supprimer un brouillon.
     */
    INIT_FICHE_MDM(DomainePermission.MDM, "Soumettre une fiche de référentiel ou une nouvelle version, générer son code, importer en masse, supprimer un brouillon."),
    /**
     * Décider d'une fiche (propriétaire métier, jamais son auteur ni la
     * Cellule Informatique), la suspendre ou l'archiver, fusionner des
     * doublons, enregistrer une évolution d'organigramme (effet immédiat).
     */
    VALIDATE_FICHE_MDM(DomainePermission.MDM, "Valider ou rejeter une fiche de référentiel (jamais la sienne), la suspendre ou l'archiver, fusionner des doublons, enregistrer une évolution d'organigramme."),
    /**
     * Administrer le référentiel : créer une famille ou un modèle de document,
     * exporter l'intégralité du référentiel (réversibilité).
     */
    MANAGE_REFERENTIEL_MDM(DomainePermission.MDM, "Créer une famille de référentiel ou un modèle de document, exporter l'intégralité du référentiel (réversibilité)."),
    /** Attribuer un numéro à un document officiel selon le masque de son modèle. */
    NUMEROTER_DOCUMENT_MDM(DomainePermission.MDM, "Attribuer un numéro à un document officiel selon le masque de son modèle."),

    // Notifications : paramétrage, supervision, émission à la main
    /**
     * Lire et modifier les règles de routage événement × canal et les modèles
     * de messages, prévisualiser un modèle.
     */
    CONFIGURE_NOTIFICATIONS(DomainePermission.NOTIFICATIONS, "Lire et modifier les règles de routage des notifications (événement × canal) et les modèles de messages."),
    /**
     * Suivre l'Outbox (compteurs, réinjection d'une entrée échouée) et lire
     * les notifications reçues par un autre utilisateur. Les siennes, chacun
     * les lit sans permission.
     */
    SUPERVISE_NOTIFICATIONS(DomainePermission.NOTIFICATIONS, "Suivre l'Outbox des notifications, réinjecter un envoi échoué, lire les notifications d'un autre utilisateur."),
    /** Émettre à la main un message (Email, SMS, WhatsApp ou multi-canal). */
    SEND_NOTIFICATIONS(DomainePermission.NOTIFICATIONS, "Émettre à la main un message par Email, SMS, WhatsApp ou sur plusieurs canaux."),

    // Exercices comptables et clôture
    /** Ouvrir un exercice comptable (et ses douze périodes), ouvrir ou fermer une période. */
    MANAGE_EXERCICE_COMPTABLE(DomainePermission.EXERCICE, "Ouvrir un exercice comptable et ses douze périodes, ouvrir ou fermer une période."),
    /** Clôturer un exercice comptable et réévaluer les soldes en devises. */
    INIT_CREATE_FISCAL_YEAR_CLOSING(DomainePermission.EXERCICE, "Clôturer un exercice comptable et réévaluer les soldes en devises."),

    // Achats - Fournisseurs
    LIST_PROVIDERS(DomainePermission.ACHATS, "Consulter le fichier des fournisseurs et la fiche d'un fournisseur."),
    CREATE_PROVIDER(DomainePermission.ACHATS, "Proposer un fournisseur ou la modification de sa fiche."),
    VALIDATE_PROVIDER(DomainePermission.ACHATS, "Valider ou rejeter la création ou la modification d'un fournisseur."),

    // Achats - Expressions de Besoins
    LIST_EXPRESSIONS(DomainePermission.ACHATS, "Lister les expressions de besoin de son périmètre."),
    CREATE_EXPRESSION(DomainePermission.ACHATS, "Émettre une expression de besoin pour une structure de son périmètre."),
    VALIDATE_EXPRESSION(DomainePermission.ACHATS, "Valider ou rejeter une expression de besoin."),
    VIEW_EXPRESSION(DomainePermission.ACHATS, "Consulter une expression de besoin de son périmètre."),
    UPDATE_EXPRESSION(DomainePermission.ACHATS, "Modifier une expression de besoin de son périmètre."),

    // Achats - Dossiers / Marchés
    LIST_FOLDERS(DomainePermission.ACHATS, "Lister les dossiers d'achat et marchés de son périmètre."),
    CREATE_FOLDER(DomainePermission.ACHATS, "Ouvrir un dossier d'achat à partir d'une expression de besoin."),
    VIEW_FOLDER(DomainePermission.ACHATS, "Consulter un dossier d'achat ou un marché de son périmètre."),
    VALIDATE_FOLDER(DomainePermission.ACHATS, "Valider ou rejeter un dossier d'achat."),
    UPDATE_FOLDER(DomainePermission.ACHATS, "Enregistrer les proformas de mise en concurrence d'un dossier."),

    // Achats - Engagement budgétaire d'un dossier de marché
    ENGAGE_BUDGET(DomainePermission.ACHATS, "Engager un dossier d'achat sur une ligne budgétaire."),

    // Achats - Notification
    NOTIFY_PROVIDER(DomainePermission.ACHATS, "Notifier le marché ou le bon de commande au fournisseur retenu."),

    // Achats - Réceptions Techniques
    LIST_RECEPTIONS(DomainePermission.ACHATS, "Lister les procès-verbaux de réception de son périmètre."),
    CREATE_RECEPTION(DomainePermission.ACHATS, "Enregistrer le procès-verbal de réception d'une livraison."),
    VALIDATE_RECEPTION(DomainePermission.ACHATS, "Valider ou rejeter un procès-verbal de réception."),

    // Achats - Liquidation Facture
    LIQUIDATE_INVOICE(DomainePermission.ACHATS, "Proposer la liquidation de la facture d'une réception."),
    VALIDATE_LIQUIDATION(DomainePermission.ACHATS, "Valider ou rejeter la liquidation d'une facture."),

    /**
     * Agir sur les achats de toutes les structures (fonctions centrales : DG, DAF, marchés,
     * budget, audit interne). Sans elle, on n'agit que dans le sous-arbre de son unité
     * d'affectation. Remplace le passe-droit du code de poste {@code POSTE_DG} et de
     * {@code WORKFLOW_SUPERVISION}.
     */
    ACHATS_TOUTES_STRUCTURES(DomainePermission.ACHATS, "Agir sur les achats de toutes les structures (sans elle : le sous-arbre de son unité d'affectation)."),

    // RH - Gestion du Personnel & Dérogations
    /** Lister les dossiers du personnel et les contrats de travail (son propre dossier se lit par /rh/mon-dossier). */
    LIST_EMPLOYE(DomainePermission.PERSONNEL, "Lister les dossiers du personnel, y compris les recrutements en cours, et les contrats de travail, sans salaire ni coordonnées bancaires."),
    /** Ouvrir un dossier du personnel ou un contrat de travail, consulter la grille salariale. */
    VIEW_EMPLOYE(DomainePermission.PERSONNEL, "Ouvrir le dossier d'un employé (par identifiant ou matricule) ou un contrat de travail, salaire et RIB compris ; consulter la grille salariale."),
    CREATE_EMPLOYE(DomainePermission.PERSONNEL, "Soumettre le recrutement d'un employé."),
    VALIDATE_EMPLOYE(DomainePermission.PERSONNEL, "Valider ou rejeter une demande sur un dossier du personnel ; approuver un contrat de travail au titre du DG."),
    UPDATE_EMPLOYE(DomainePermission.PERSONNEL, "Soumettre la modification du dossier d'un employé."),
    DELETE_EMPLOYE(DomainePermission.PERSONNEL, "Soumettre la suppression du dossier d'un employé."),
    CREATE_DEROGATION(DomainePermission.PERSONNEL, "Soumettre une dérogation temporaire d'habilitation pour un collaborateur."),
    VALIDATE_DEROGATION(DomainePermission.PERSONNEL, "Valider ou rejeter l'octroi ou la révocation d'une dérogation d'habilitation."),
    UPDATE_DEROGATION(DomainePermission.PERSONNEL, "Soumettre la révocation d'une dérogation d'habilitation."),
    /**
     * Consulter les dérogations d'habilitation, en cours ou closes. La liste
     * s'ouvrait à toute session, alors qu'elle dit qui détient quel droit hors
     * de son poste.
     */
    VIEW_DEROGATION(DomainePermission.PERSONNEL, "Consulter les dérogations d'habilitation, en cours ou closes."),

    // Formation du personnel, stages et reclassements (Service de la formation)
    /** Consulter les plans de formation, les stages et les dossiers de reclassement. */
    VIEW_FORMATION(DomainePermission.FORMATION, "Consulter les plans de formation, les stages et les dossiers de reclassement."),
    /**
     * Travail du Chef Service Formation : créer un plan et ses actions, inscrire
     * un employé, enregistrer un stagiaire, demander une rallonge, clôturer un
     * stage, proposer un reclassement. Ces routes s'ouvraient avec la création
     * ou la modification d'une fiche d'employé.
     */
    MANAGE_FORMATION(DomainePermission.FORMATION, "Créer un plan de formation et ses actions, inscrire un employé, enregistrer un stagiaire, demander une rallonge, clôturer un stage, proposer un reclassement."),

    // Formation : trois visas du plan annuel, dans l'ordre et par trois personnes distinctes
    /** Apposer le premier visa du plan de formation, au titre du SDRH. */
    VISER_PLAN_FORMATION_SDRH(DomainePermission.FORMATION, "Apposer le premier visa du plan annuel de formation, au titre du SDRH."),
    /** Apposer le deuxième visa du plan de formation, au titre du DAF. */
    VISER_PLAN_FORMATION_DAF(DomainePermission.FORMATION, "Apposer le deuxième visa du plan annuel de formation, au titre du DAF, après celui du SDRH et par une autre personne."),
    /** Approuver le plan de formation, au titre du DG, après les deux visas. */
    APPROUVER_PLAN_FORMATION_DG(DomainePermission.FORMATION, "Approuver le plan annuel de formation, au titre du DG, après les deux visas et par une troisième personne."),
    /**
     * Accorder ou refuser la rallonge d'un stage, au titre du DG (demande reçue
     * au moins deux semaines avant la fin du stage). S'ouvrait avec la
     * validation d'une fiche d'employé.
     */
    ACCORDER_RALLONGE_STAGE_DG(DomainePermission.FORMATION, "Accorder ou refuser la rallonge d'un stage, au titre du DG."),
    /**
     * Valider un reclassement indiciaire après formation, au titre du DG.
     * S'ouvrait avec la validation d'une fiche d'employé.
     */
    VALIDER_RECLASSEMENT_DG(DomainePermission.FORMATION, "Valider un reclassement indiciaire après formation, au titre du DG."),

    // Organigramme - Structures, Postes, Affectations, Délégations
    CREATE_UNITE(DomainePermission.ORGANIGRAMME, "Soumettre la création d'une unité organisationnelle."),
    VALIDATE_UNITE(DomainePermission.ORGANIGRAMME, "Valider ou rejeter la création ou le déplacement d'une unité."),
    UPDATE_UNITE(DomainePermission.ORGANIGRAMME, "Soumettre le déplacement d'une unité dans l'arborescence."),
    CREATE_POSTE(DomainePermission.ORGANIGRAMME, "Soumettre la création d'un poste."),
    VALIDATE_POSTE(DomainePermission.ORGANIGRAMME, "Valider ou rejeter la création d'un poste."),
    CREATE_AFFECTATION(DomainePermission.ORGANIGRAMME, "Soumettre l'affectation d'un collaborateur à un poste."),
    VALIDATE_AFFECTATION(DomainePermission.ORGANIGRAMME, "Valider ou rejeter une affectation ou sa clôture."),
    UPDATE_AFFECTATION(DomainePermission.ORGANIGRAMME, "Soumettre la clôture d'une affectation."),
    CREATE_DELEGATION(DomainePermission.ORGANIGRAMME, "Soumettre une délégation de pouvoir."),
    VALIDATE_DELEGATION(DomainePermission.ORGANIGRAMME, "Valider ou rejeter une délégation de pouvoir."),
    /**
     * Ajouter, mettre à jour ou supprimer les objectifs opérationnels d'une
     * unité. Ces routes s'ouvraient aussi avec les permissions de l'ancien
     * budget ({@code CREATE_BUDGET_PLAN}, {@code UPDATE_BUDGET_PLAN}).
     */
    MANAGE_OBJECTIF_UNITE(DomainePermission.ORGANIGRAMME, "Ajouter, mettre à jour ou supprimer les objectifs opérationnels d'une unité."),

    // Trésorerie & Régies
    CREATE_APPROVISIONNEMENT(DomainePermission.REGIES, "Demander l'approvisionnement d'une régie, avec l'état des dépenses."),
    VALIDATE_APPROVISIONNEMENT(DomainePermission.REGIES, "Valider ou rejeter une demande d'approvisionnement de régie (autre personne que le demandeur)."),
    /**
     * Viser, au titre du DAF, le déblocage d'un approvisionnement de régie
     * (première des deux signatures).
     */
    SIGNER_DAF_APPROVISIONNEMENT(DomainePermission.REGIES, "Viser, au titre du DAF, le déblocage d'un approvisionnement de régie (première signature)."),
    /**
     * Approuver, au titre du DG, le déblocage d'un approvisionnement de régie
     * (seconde signature, qui crédite la caisse). Incompatible avec
     * {@link #SIGNER_DAF_APPROVISIONNEMENT} (règle SOD-TRE-001) : la double
     * signature n'a de sens que si deux personnes distinctes l'apposent.
     */
    SIGNER_DG_APPROVISIONNEMENT(DomainePermission.REGIES, "Signer, au titre du DG, le déblocage d'un approvisionnement de régie (seconde signature, par une autre personne que le DAF)."),
    CREATE_DEPENSE_REGIE(DomainePermission.REGIES, "Enregistrer une menue dépense sur la caisse d'une régie (bon de caisse)."),
    VALIDATE_DEPENSE_REGIE(DomainePermission.REGIES, "Valider ou rejeter une dépense de régie (autre personne que celle qui l'a saisie)."),
    /**
     * Consulter les régies, leurs approvisionnements et leurs dépenses. La
     * lecture s'ouvrait aussi avec {@code VIEW_BUDGET}, une permission de
     * l'ancien budget.
     */
    VIEW_REGIE(DomainePermission.REGIES, "Consulter les régies, leurs approvisionnements et leurs dépenses."),

    // Pastoral & Cheptel
    /**
     * Consulter le cheptel : ranches, catégories, bovins, inventaires annuels
     * (herd compositions) et tableau de bord. Ces lectures étaient ouvertes à
     * toute session.
     */
    VIEW_CHEPTEL(DomainePermission.CHEPTEL, "Consulter le cheptel : ranches, catégories, bovins, inventaires annuels et tableau de bord."),
    CREATE_BOVIN(DomainePermission.CHEPTEL, "Déclarer une naissance au ranch."),
    VALIDATE_BOVIN(DomainePermission.CHEPTEL, "Valider ou rejeter une naissance, un mouvement ou une sortie."),
    UPDATE_BOVIN(DomainePermission.CHEPTEL, "Enregistrer une pesée."),
    CREATE_MOUVEMENT_CHEPTEL(DomainePermission.CHEPTEL, "Reclasser un bovin ou le transférer vers un autre ranch."),
    CREATE_SORTIE_CHEPTEL(DomainePermission.CHEPTEL, "Déclarer la sortie d'un bovin (vente, abattage, mortalité)."),
    GENERATE_HERD_COMPOSITION(DomainePermission.CHEPTEL, "Dresser l'inventaire annuel d'un ranch (herd composition)."),
    VALIDATE_HERD_COMPOSITION(DomainePermission.CHEPTEL, "Valider ou rejeter un inventaire annuel."),

    // Référentiel technique (sites, zootechnie, sanitaire, abattage, unités de mesure)
    /**
     * Consulter le référentiel technique : localités, sites d'exploitation,
     * espèces, races, produits animaux, éléments sanitaires, normes d'abattage,
     * unités de mesure et conversions. Ces lectures étaient ouvertes à toute
     * session.
     */
    VIEW_REFERENTIEL_TECHNIQUE(DomainePermission.REFERENTIELS, "Consulter le référentiel technique : localités, sites d'exploitation, espèces, races, produits, sanitaire, abattage, unités de mesure, conversions."),
    /**
     * Proposer un site d'exploitation. Le site reste inactif tant qu'il n'est
     * pas validé centralement, sauf si son auteur détient aussi
     * {@link #VALIDATE_SITE_EXPLOITATION}.
     */
    CREATE_SITE_EXPLOITATION(DomainePermission.REFERENTIELS, "Proposer un site d'exploitation (inactif jusqu'à sa validation centrale)."),
    /** Valider centralement un site d'exploitation proposé, ce qui l'active. */
    VALIDATE_SITE_EXPLOITATION(DomainePermission.REFERENTIELS, "Valider centralement un site d'exploitation proposé, ce qui l'active."),
    /**
     * Enrichir le référentiel technique : localités, espèces, races, produits
     * animaux, éléments sanitaires, normes d'abattage, unités de mesure et
     * règles de conversion. Ces routes s'ouvraient avec les permissions du
     * cheptel ({@code CREATE_BOVIN}) ou des unités organisationnelles
     * ({@code CREATE_UNITE}), sans rapport avec ce référentiel.
     */
    CREATE_REFERENTIEL_TECHNIQUE(DomainePermission.REFERENTIELS, "Enrichir le référentiel technique : localités, espèces, races, produits, sanitaire, abattage, unités de mesure, conversions."),

    // Paie
    /**
     * Consulter les périodes de paie, les bulletins de tous les employés et la
     * DIPE. Les bulletins s'ouvraient aussi avec la lecture des fiches d'employé
     * ou n'importe quelle permission de paie ; chacun lit les siens sans elle
     * ({@code /paie/mes-bulletins}).
     */
    VIEW_PAIE(DomainePermission.PAIE, "Consulter les périodes de paie, les bulletins de tous les employés et la DIPE."),
    CREATE_PERIODE_PAIE(DomainePermission.PAIE, "Ouvrir une période de paie mensuelle."),
    VALIDATE_PERIODE_PAIE(DomainePermission.PAIE, "Valider ou rejeter l'ouverture d'une période, et valider la paie calculée."),
    CALCULATE_PAIE(DomainePermission.PAIE, "Calculer la paie d'une période."),
    CLOSE_PERIODE_PAIE(DomainePermission.PAIE, "Clôturer définitivement une période de paie."),
    CREATE_VARIABLE_PAIE(DomainePermission.PAIE, "Saisir une variable de paie (prime, retenue, heures)."),
    VALIDATE_VARIABLE_PAIE(DomainePermission.PAIE, "Valider ou rejeter une variable de paie."),

    // Budget — clôture de l'exercice (les permissions de l'ancien module
    // budget, supprimé, l'ont été avec lui : changelog 43.0)
    /** Clôture de l’exercice budgétaire — DAF/DG uniquement */
    BUDGET_CLOTURE_EXERCICE(DomainePermission.BUDGET, "Clôturer un exercice budgétaire."),

    // Gestion budgétaire reconstruite (paquet budgetaire, US-BUD-1xx)
    /**
     * Voir et traiter le budget de toutes les structures (Direction Générale,
     * Service du Budget). Sans elle, le périmètre se limite aux structures que
     * donnent les postes occupés ({@code PerimetreBudgetaire}, US-BUD-115).
     */
    BUDGET_TOUTES_STRUCTURES(DomainePermission.BUDGET, "Voir et traiter le budget de toutes les structures (vue globale)."),
    /** Lire les exercices budgétaires et leur état. */
    GET_BUDGET_EXERCICE_INFO(DomainePermission.BUDGET, "Consulter les exercices budgétaires."),
    /** Demander la création d'un exercice budgétaire (chef du Service du Budget). */
    INIT_CREATE_BUDGET_EXERCICE(DomainePermission.BUDGET, "Demander l'ouverture d'un exercice budgétaire."),
    /**
     * Enregistrer la résolution du CA qui approuve le budget (chef du Service
     * du Budget, US-BUD-102). Provisoire, comme tout le module habilitations.
     */
    INIT_APPROUVER_BUDGET_EXERCICE(DomainePermission.BUDGET, "Enregistrer l'approbation du budget par le Conseil d'Administration."),
    /**
     * Enregistrer la décision exécutoire du budget et ouvrir ses crédits
     * (Directeur Général, US-BUD-103). Sans maker-checker : à ne donner
     * qu'au profil du DG. Provisoire, comme tout le module habilitations.
     */
    RENDRE_EXECUTOIRE_BUDGET_EXERCICE(DomainePermission.BUDGET, "Rendre le budget exécutoire (décision du Directeur Général)."),
    /** Valider ou rejeter une demande portant sur un exercice budgétaire. */
    VALIDATE_OR_REJECT_BUDGET_EXERCICE(DomainePermission.BUDGET, "Valider ou rejeter les demandes sur les exercices."),
    /** Lire la nomenclature budgétaire (programmes, actions) et ses fiches. */
    GET_BUDGET_NOMENCLATURE_INFO(DomainePermission.BUDGET, "Consulter la nomenclature budgétaire."),
    /** Demander la création d'un programme ou d'une action (chef du Service du Budget). */
    INIT_CREATE_BUDGET_NOMENCLATURE(DomainePermission.BUDGET, "Demander la création d'un programme ou d'une action."),
    /** Demander la modification, la désactivation ou la réactivation d'un élément de la nomenclature. */
    INIT_UPDATE_BUDGET_NOMENCLATURE(DomainePermission.BUDGET, "Demander la modification d'un élément de la nomenclature."),
    /** Valider ou rejeter une demande portant sur la nomenclature budgétaire. */
    VALIDATE_OR_REJECT_BUDGET_NOMENCLATURE(DomainePermission.BUDGET, "Valider ou rejeter les demandes sur la nomenclature."),
    /** Import d'une version signée du plan de codification (US-BUD-106) : modèle, analyse, soumission. */
    INIT_IMPORT_BUDGET_PLAN_CODIFICATION(DomainePermission.BUDGET, "Importer une version signée du plan de codification."),
    /** Décision sur l'import d'un plan : des centaines d'éléments d'un coup, d'où un droit distinct de la nomenclature. */
    VALIDATE_OR_REJECT_BUDGET_PLAN_CODIFICATION(DomainePermission.BUDGET, "Valider ou rejeter l'import d'un plan de codification."),
    /** Lire les structures budgétaires, leur ordonnateur et leur service d'engagement. */
    GET_BUDGET_STRUCTURE_INFO(DomainePermission.BUDGET, "Consulter les structures budgétaires."),
    /** Demander la déclaration d'une unité comme structure budgétaire (chef du Service du Budget). */
    INIT_CREATE_BUDGET_STRUCTURE(DomainePermission.BUDGET, "Demander la déclaration d'une structure budgétaire."),
    /** Demander la modification, la désactivation ou la réactivation d'une structure budgétaire. */
    INIT_UPDATE_BUDGET_STRUCTURE(DomainePermission.BUDGET, "Demander la modification d'une structure budgétaire."),
    /** Valider ou rejeter une demande portant sur une structure budgétaire. */
    VALIDATE_OR_REJECT_BUDGET_STRUCTURE(DomainePermission.BUDGET, "Valider ou rejeter les demandes sur les structures."),
    /** Lire les natures budgétaires et leur compte SYSCOHADA. */
    GET_BUDGET_NATURE_INFO(DomainePermission.BUDGET, "Consulter les natures budgétaires."),
    /** Demander la création d'une nature budgétaire (chef du Service du Budget). */
    INIT_CREATE_BUDGET_NATURE(DomainePermission.BUDGET, "Demander la création d'une nature budgétaire."),
    /** Demander la modification, la désactivation ou la réactivation d'une nature budgétaire. */
    INIT_UPDATE_BUDGET_NATURE(DomainePermission.BUDGET, "Demander la modification d'une nature budgétaire."),
    /** Valider ou rejeter une demande portant sur une nature budgétaire. */
    VALIDATE_OR_REJECT_BUDGET_NATURE(DomainePermission.BUDGET, "Valider ou rejeter les demandes sur les natures."),
    /** Lire les sources de financement. */
    GET_BUDGET_SOURCE_FINANCEMENT_INFO(DomainePermission.BUDGET, "Consulter les sources de financement."),
    /** Demander la création d'une source de financement (chef du Service du Budget). */
    INIT_CREATE_BUDGET_SOURCE_FINANCEMENT(DomainePermission.BUDGET, "Demander la création d'une source de financement."),
    /** Demander la modification, la désactivation ou la réactivation d'une source de financement. */
    INIT_UPDATE_BUDGET_SOURCE_FINANCEMENT(DomainePermission.BUDGET, "Demander la modification d'une source de financement."),
    /** Valider ou rejeter une demande portant sur une source de financement. */
    VALIDATE_OR_REJECT_BUDGET_SOURCE_FINANCEMENT(DomainePermission.BUDGET, "Valider ou rejeter les demandes sur les sources de financement."),
    /** Lire les seuils et paramètres datés et leur historique. */
    GET_BUDGET_PARAMETRE_INFO(DomainePermission.BUDGET, "Consulter les seuils et paramètres budgétaires."),
    /** Demander une nouvelle valeur datée d'un seuil ou paramètre, ou l'annulation d'une valeur programmée. */
    INIT_UPDATE_BUDGET_PARAMETRE(DomainePermission.BUDGET, "Demander une nouvelle valeur datée d'un seuil ou paramètre."),
    /** Valider ou rejeter une demande portant sur un seuil ou paramètre. */
    VALIDATE_OR_REJECT_BUDGET_PARAMETRE(DomainePermission.BUDGET, "Valider ou rejeter les demandes sur les seuils et paramètres."),
    /** Lire les lignes budgétaires d'un exercice et leurs montants. */
    GET_BUDGET_LIGNE_INFO(DomainePermission.BUDGET, "Consulter les lignes budgétaires et leurs montants."),
    LISTER_LIGNES_IMPUTABLES(DomainePermission.BUDGET, "Rechercher les lignes budgétaires imputables pour une saisie (achats, régies), avec leur disponible."),
    /** Demander la création d'une ligne budgétaire (chef du Service du Budget). */
    INIT_CREATE_BUDGET_LIGNE(DomainePermission.BUDGET, "Demander la création d'une ligne budgétaire."),
    /** Demander la modification ou la suppression d'une ligne d'un exercice en préparation. */
    INIT_UPDATE_BUDGET_LIGNE(DomainePermission.BUDGET, "Demander la modification ou la suppression d'une ligne en préparation."),
    /** Valider ou rejeter une demande portant sur une ligne budgétaire. */
    VALIDATE_OR_REJECT_BUDGET_LIGNE(DomainePermission.BUDGET, "Valider ou rejeter les demandes sur les lignes budgétaires."),
    /** Importer le budget d'un exercice préparé hors de l'ERP (chef du Service du Budget). */
    INIT_IMPORT_BUDGET_LIGNES(DomainePermission.BUDGET, "Importer le budget d'un exercice depuis Excel."),
    /** Valider ou rejeter l'import d'un budget (US-BUD-111). */
    VALIDATE_OR_REJECT_BUDGET_IMPORT(DomainePermission.BUDGET, "Valider ou rejeter l'import d'un budget."),
    /**
     * Autoriser les dépenses obligatoires avant la décision exécutoire
     * (US-BUD-223) : acte du chef du budget, dans la limite d'un douzième par
     * mois du crédit de l'exercice précédent.
     */
    AUTORISER_BUDGET_REGIME_TRANSITOIRE(DomainePermission.BUDGET, "Autoriser les dépenses obligatoires avant la décision exécutoire."),
    /** Lire les demandes de visa et les mises de côté de son périmètre. */
    GET_BUDGET_VISA_INFO(DomainePermission.BUDGET, "Consulter les visas budgétaires et les crédits mis de côté."),
    /** Demander le visa de TDR ou d'une fiche d'entretien ; les achats font leur demande eux-mêmes. */
    DEMANDER_BUDGET_VISA(DomainePermission.BUDGET, "Demander un visa budgétaire (TDR, fiche d'entretien)."),
    /** Attester le crédit et le mettre de côté, ou refuser : service du budget ou CSAFC de l'unité. */
    VISER_BUDGET(DomainePermission.BUDGET, "Viser les demandes et mettre le crédit de côté."),
    /** Rendre le crédit d'une demande visée (US-BUD-202) : le service qui vise, ou l'ordonnateur de l'unité. */
    LIBERER_BUDGET_VISA(DomainePermission.BUDGET, "Libérer le crédit mis de côté par un visa."),
    /** Autorisation du Directeur Général avant d'engager une réparation ou une étude. */
    AUTORISER_BUDGET_DEPENSE(DomainePermission.BUDGET, "Autoriser une réparation de véhicule ou une étude visée."),
    /** Lire les bons d'engagement et les bons de commande de son périmètre. */
    GET_BUDGET_ENGAGEMENT_INFO(DomainePermission.BUDGET, "Consulter les bons d'engagement et les bons de commande."),
    /** Établir un bon, joindre ses pièces, cocher le contrôle a priori et le transmettre : SB ou CSAFC. */
    ETABLIR_BUDGET_ENGAGEMENT(DomainePermission.BUDGET, "Établir un bon d'engagement et le transmettre à la signature."),
    /**
     * Ouvre la liste des bons à viser ou à signer. Le pouvoir de l'étape s'y ajoute (les quatre
     * permissions suivantes) : c'est lui qui dit quels bons y arrivent.
     */
    TRAITER_BUDGET_ENGAGEMENT(DomainePermission.BUDGET, "Viser, signer ou refuser les bons d'engagement arrivés à son étape."),
    /** Deuxième étape du circuit de la Direction Générale (H-12). */
    VISER_BUDGET_ENGAGEMENT_SDFBM(DomainePermission.BUDGET, "Viser les bons d'engagement en tant que SDFBM."),
    /** Troisième étape du circuit de la Direction Générale (H-12). */
    VISER_BUDGET_ENGAGEMENT_DAF(DomainePermission.BUDGET, "Viser les bons d'engagement en tant que DAF."),
    /** Dernière étape du circuit de la Direction Générale : le DG, ordonnateur, engage la SODEPA. */
    SIGNER_BUDGET_ENGAGEMENT_DG(DomainePermission.BUDGET, "Signer les bons d'engagement de la Direction Générale."),
    /** Signature du directeur d'une unité, pour les bons de son unité (H-14). */
    SIGNER_BUDGET_ENGAGEMENT_UNITE(DomainePermission.BUDGET, "Signer les bons d'engagement de son unité."),
    /** Annuler ou réduire un bon avec un motif ; pour un bon signé, une autre personne que son auteur. */
    ANNULER_BUDGET_ENGAGEMENT(DomainePermission.BUDGET, "Annuler ou réduire un bon d'engagement."),
    /** Engager la masse salariale du mois, une fois les états signés (RG-BUD-027). */
    ENGAGER_BUDGET_PAIE(DomainePermission.BUDGET, "Engager la paie du mois sur le budget."),
    /** Réapprovisionner la caisse B et imputer ses dépenses réelles (RG-BUD-030). */
    GERER_BUDGET_CAISSE_B(DomainePermission.BUDGET, "Réapprovisionner la caisse B et justifier ses dépenses."),
    /** Constater ce que la SODEPA doit sur un bon signé : l'ordonnateur, DG ou directeur d'unité (RG-BUD-025). */
    LIQUIDER_BUDGET_ENGAGEMENT(DomainePermission.BUDGET, "Liquider un bon d'engagement sur facture et service fait."),
    /** Passer une dépense liquidée en « payé » : la Trésorerie (F-BUD-034). */
    CONSTATER_BUDGET_PAIEMENT(DomainePermission.BUDGET, "Constater le paiement d'un bon d'engagement."),
    /** Lire et clore les écarts signalés par les autres modules (RG-BUD-039). */
    TRAITER_BUDGET_ANOMALIE(DomainePermission.BUDGET, "Consulter et traiter les anomalies d'échange avec les autres modules."),
    /** Suivi des bons de commande par le Service des Marchés : mise en demeure, annulation (RG-BUD-036). */
    GERER_BUDGET_BON_COMMANDE(DomainePermission.BUDGET, "Mettre en demeure et annuler les bons de commande non exécutés."),
    /** Lire les réallocations, leur dossier et l'état consolidé, dans son périmètre. */
    GET_BUDGET_REALLOCATION_INFO(DomainePermission.BUDGET, "Consulter les réallocations de crédits et leur dossier."),
    /** Demander le renforcement d'une ligne à partir d'une autre : responsable d'un service ou d'une unité. */
    DEMANDER_BUDGET_REALLOCATION(DomainePermission.BUDGET, "Demander une réallocation de crédits."),
    /** Analyser la demande et rédiger la note technique et financière : SB, SDFBM, DAF. */
    ANALYSER_BUDGET_REALLOCATION(DomainePermission.BUDGET, "Analyser une réallocation, demander un complément, la classer sans suite."),
    /** Proposer la réallocation au DG, ou la renvoyer à l'analyse : le DAF. */
    PROPOSER_BUDGET_REALLOCATION(DomainePermission.BUDGET, "Proposer une réallocation analysée ou la renvoyer à l'analyse (DAF)."),
    /** Enregistrer l'avis du comité de réallocation et recevoir ses relances : son président, son secrétaire. */
    DONNER_AVIS_BUDGET_REALLOCATION(DomainePermission.BUDGET, "Enregistrer l'avis du comité de réallocation."),
    /** Approuver, rejeter, demander un complément ou soumettre au CA : le DG (RG-BUD-016). */
    DECIDER_BUDGET_REALLOCATION(DomainePermission.BUDGET, "Décider d'une réallocation (Directeur Général)."),
    /** Exécuter une réallocation d'urgence avant tout avis : réservé au DG (RG-BUD-017). */
    PRENDRE_MESURE_CONSERVATOIRE_BUDGET(DomainePermission.BUDGET, "Prendre une mesure conservatoire de réallocation (Directeur Général)."),
    /** Verser au dossier la résolution du CA, la saisine des tutelles et leur réponse : SB, secrétariat du DG. */
    ENREGISTRER_ACTE_BUDGET_REALLOCATION(DomainePermission.BUDGET, "Enregistrer la résolution du CA et la saisine des tutelles."),
    /** Porter au budget une réallocation décidée : le Service du Budget. */
    EXECUTER_BUDGET_REALLOCATION(DomainePermission.BUDGET, "Exécuter une réallocation décidée."),
    /** Voir les recettes de son périmètre. */
    GET_BUDGET_RECETTE_INFO(DomainePermission.BUDGET, "Consulter les encaissements et la fiche mensuelle des recettes."),
    /** Saisir ce que la caisse A ou la banque a reçu : Trésorerie, CSAFC, Service du Budget. */
    CONSTATER_BUDGET_ENCAISSEMENT(DomainePermission.BUDGET, "Enregistrer un encaissement et l'imputer sur sa ligne de produits."),
    /** Vider la file « à imputer » : CSAFC pour son unité, Service du Budget. */
    IMPUTER_BUDGET_ENCAISSEMENT(DomainePermission.BUDGET, "Imputer les encaissements en attente, changer leur ligne ou les annuler."),
    /** Comparer budget, trésorerie et comptabilité, toutes structures : Service du Budget, SDFBM, DAF. */
    GET_BUDGET_RAPPROCHEMENT(DomainePermission.BUDGET, "Éditer le rapprochement du budget avec la trésorerie et la comptabilité."),
    /** Donner la cause d'un écart et ses justificatifs : CSAFC, chef de programme, Service du Budget. */
    EXPLIQUER_BUDGET_ECART(DomainePermission.BUDGET, "Expliquer les dépassements et les économies du mois."),
    /** Renseigner les indicateurs du PPA : le chef de programme, pour les siens. */
    SAISIR_BUDGET_INDICATEUR(DomainePermission.BUDGET, "Saisir la valeur atteinte des indicateurs de performance."),
    /** Lire les rapports de son périmètre. */
    GET_BUDGET_RAPPORT_INFO(DomainePermission.BUDGET, "Consulter les rapports budgétaires, les écarts et les indicateurs."),
    /** Établir et remettre un rapport : DUO et CSAFC pour l'unité, Service du Budget pour la SODEPA. */
    ETABLIR_BUDGET_RAPPORT(DomainePermission.BUDGET, "Générer et remettre les rapports budgétaires de son périmètre."),
    /** Préparer la fin d'exercice : le chef du Service du Budget. */
    PREPARER_BUDGET_CLOTURE(DomainePermission.BUDGET, "Préparer la clôture d'un exercice, proposer les reports et demander la clôture."),
    /** Décider des reports et clore : à ne donner qu'au profil du Directeur Général. */
    CLORE_BUDGET_EXERCICE(DomainePermission.BUDGET, "Décider des reports et clore un exercice (Directeur Général)."),
    /** Lire la campagne, la programmation et ses propres propositions (US-BUD-501 à 514) ; donnée aussi aux membres du groupe de travail. */
    GET_BUDGET_CAMPAGNE_INFO(DomainePermission.BUDGET, "Consulter la préparation du budget : campagne, programmation et projet."),
    /** Ouvrir la campagne, tenir son chronogramme et composer le groupe de travail (US-BUD-501 à 503). */
    PREPARER_BUDGET_CAMPAGNE(DomainePermission.BUDGET, "Ouvrir la campagne budgétaire, tenir son chronogramme et composer le groupe de travail."),
    /** Signer la lettre-circulaire et la décision du groupe de travail (US-BUD-501, 503). */
    SIGNER_BUDGET_CAMPAGNE(DomainePermission.BUDGET, "Signer la lettre-circulaire et la décision du groupe de travail (Directeur Général)."),
    /** Analyser et déposer le rapport d'évaluation (US-BUD-504). */
    EVALUER_BUDGET_EXECUTION(DomainePermission.BUDGET, "Rédiger et déposer le rapport d'évaluation de l'exécution."),
    /** Programmer son programme : CDMT, projet de performance, PPA budgétisé (US-BUD-505 à 507). */
    PROGRAMMER_BUDGET(DomainePermission.BUDGET, "Préparer le CDMT, le projet de performance et le PPA de son programme."),
    /** Saisir l'avant-projet de budget de son unité (US-BUD-508). */
    PREPARER_BUDGET_AVANT_PROJET(DomainePermission.BUDGET, "Saisir l'avant-projet de budget de son unité."),
    /** Transmettre l'avant-projet de son unité à la Direction Générale (US-BUD-508). */
    TRANSMETTRE_BUDGET_AVANT_PROJET(DomainePermission.BUDGET, "Transmettre l'avant-projet de budget de son unité."),
    /** Consolider les propositions, fixer les plafonds, clore les débats et produire les annexes (US-BUD-510 à 514). */
    CONSOLIDER_BUDGET_PROJET(DomainePermission.BUDGET, "Consolider le projet de budget, fixer les plafonds et produire les annexes."),
    /** Valider le projet de budget en interne ou le renvoyer en arbitrage (US-BUD-512). */
    VALIDER_BUDGET_PROJET(DomainePermission.BUDGET, "Valider en interne le projet de budget (Directeur Général)."),
    /** Proposer un changement de la liste de contrôle a priori. */
    INIT_UPDATE_BUDGET_POINT_CONTROLE(DomainePermission.BUDGET, "Demander l'ajout ou le retrait d'un point de contrôle des engagements."),
    /** Décider des changements de la liste de contrôle a priori. */
    VALIDATE_OR_REJECT_BUDGET_POINT_CONTROLE(DomainePermission.BUDGET, "Valider ou rejeter les demandes sur les points de contrôle."),

    // GED : jusqu'ici ouverte par huit permissions d'autres domaines (achats,
    // comptabilité, RH, ancien budget, workflow).
    /** Consulter, rechercher les documents de la GED et vérifier leur intégrité. */
    VIEW_DOCUMENT_GED(DomainePermission.GED, "Consulter et rechercher les documents de la GED, vérifier leur intégrité."),
    /** Téléverser ou enregistrer un document dans la GED (nouvelle version si le fichier existe). */
    ARCHIVE_DOCUMENT_GED(DomainePermission.GED, "Téléverser ou enregistrer un document dans la GED."),
    /** Sceller un document de la GED par une signature électronique, au nom de l'utilisateur connecté. */
    SIGN_DOCUMENT_GED(DomainePermission.GED, "Sceller un document de la GED par une signature électronique."),
    /** Supprimer un document de la GED dont la durée légale de conservation est échue. */
    DELETE_DOCUMENT_GED(DomainePermission.GED, "Supprimer un document de la GED dont la durée de conservation est échue."),
    /** Administrer les types de documents, schémas de métadonnées et modèles GED. */
    ADMIN_GED_TYPES(DomainePermission.GED, "Administrer les types de documents, schémas de métadonnées et modèles GED."),
    /** Créer, renommer et organiser les dossiers du plan de classement GED. */
    MANAGE_GED_DOSSIERS(DomainePermission.GED, "Créer, renommer et organiser les dossiers du plan de classement GED."),
    /** Gérer les règles de contrôle d'accès (ACL) sur les dossiers et documents GED. */
    MANAGE_GED_ACL(DomainePermission.GED, "Gérer les règles de contrôle d'accès (ACL) sur les dossiers et documents GED."),
    /** Publier ou retirer un document validé sur le portail public externe GED. */
    PUBLISH_PUBLIC_GED(DomainePermission.GED, "Publier ou retirer un document validé sur le portail public externe GED."),
    /** Forcer la libération d'un verrou d'édition exclusif sur un document GED (action auditée). */
    FORCE_UNLOCK_GED(DomainePermission.GED, "Forcer la libération d'un verrou d'édition exclusif sur un document GED (action auditée)."),
    /** Enregistrer le courrier entrant/sortant/interne, gérer les correspondants et générer les bordereaux PDF GEC. */
    MANAGE_GEC_COURRIER(DomainePermission.GED, "Enregistrer les courriers GEC, gérer les correspondants, les bannettes et générer les bordereaux PDF."),
    /** Ventiler et sous-imputer un courrier GEC vers les unités organisationnelles et postes destinataires. */
    IMPUTER_COURRIER_GEC(DomainePermission.GED, "Ventiler et sous-imputer les courriers GEC vers les directions, services et postes."),

    // Workflow Universel
    /**
     * Gérer le catalogue des opérations métier (consulter, activer, désactiver)
     * et relancer le circuit d'une demande restée sans circuit. Les circuits
     * eux-mêmes relèvent des permissions {@code WORKFLOW_CIRCUIT_*}.
     */
    WORKFLOW_CONFIG(DomainePermission.CIRCUITS, "Gérer le catalogue des opérations métier et relancer le circuit d'une demande en attente."),
    /** Consulter les circuits de validation, leurs versions, leurs étapes et leurs acteurs. */
    WORKFLOW_CIRCUIT_LIRE(DomainePermission.CIRCUITS, "Consulter les circuits de validation, leurs étapes et leurs acteurs."),
    /** Créer un circuit de validation ; il naît désactivé, sauf à détenir aussi l'activation. */
    WORKFLOW_CIRCUIT_CREER(DomainePermission.CIRCUITS, "Créer un circuit de validation, à l'état de brouillon."),
    /** Modifier un circuit : informations, étapes, acteurs ; activer ou désactiver une étape ou un acteur. */
    WORKFLOW_CIRCUIT_MODIFIER(DomainePermission.CIRCUITS, "Modifier un circuit : informations, étapes et valideurs."),
    /** Activer ou désactiver un circuit : seul un circuit actif reçoit de nouvelles demandes. */
    WORKFLOW_CIRCUIT_ACTIVER(DomainePermission.CIRCUITS, "Activer ou désactiver un circuit de validation."),
    /** Dupliquer un circuit pour en faire un nouveau brouillon. */
    WORKFLOW_CIRCUIT_DUPLIQUER(DomainePermission.CIRCUITS, "Dupliquer un circuit pour en faire un nouveau brouillon."),
    /** Lancer une instance d'essai d'un circuit, sans objet métier, pour vérifier ses valideurs. */
    WORKFLOW_CIRCUIT_TESTER(DomainePermission.CIRCUITS, "Lancer une instance d'essai d'un circuit, sans objet métier."),
    /**
     * Lister et consulter toutes les instances de workflow, leurs étapes, leurs
     * états et leur historique, suivre les SLA. Permission de lecture : elle ne
     * permet ni de décider ni d'initier à la place d'un autre (voir
     * {@link #WORKFLOW_SUBSTITUTION}).
     */
    WORKFLOW_SUPERVISION(DomainePermission.CIRCUITS, "Lister et consulter toutes les instances, leurs étapes et leur historique (lecture seule)."),
    /** Suspendre une instance en cours, ou la reprendre. Chaque usage est tracé dans son historique. */
    WORKFLOW_INSTANCE_SUSPENDRE(DomainePermission.CIRCUITS, "Suspendre une instance en cours, ou la reprendre (action tracée)."),
    /**
     * Décider une tâche de circuit dont on est l'acteur : approuver, rejeter,
     * demander un complément, ou reprendre une opération renvoyée en révision.
     */
    WORKFLOW_DECISION(DomainePermission.CIRCUITS, "Approuver, rejeter, demander un complément ou reprendre une révision sur une tâche dont on est l'acteur."),
    /**
     * Agir à la place d'un autre acteur d'un circuit : décider une tâche
     * assignée à quelqu'un d'autre, ou initier un circuit pour le compte d'un
     * autre utilisateur. Chaque usage est tracé dans l'historique du circuit.
     */
    WORKFLOW_SUBSTITUTION(DomainePermission.CIRCUITS, "Décider une tâche assignée à un autre, ou initier un circuit pour son compte (action tracée)."),

    // Administration système, supervision & audit global
    /** Consulter et modifier les paramètres système, purger leur cache. */
    SYSTEM_CONFIG(DomainePermission.SYSTEME, "Consulter et modifier les paramètres système, purger leur cache."),
    /** Accéder aux sondes et métriques techniques (/actuator/**). */
    SYSTEM_MONITORING(DomainePermission.SYSTEME, "Consulter les sondes de santé et métriques techniques (/actuator/**)."),
    /**
     * Consulter les journaux globaux d'audit archivés dans ClickHouse (transactions
     * et activités de tous les utilisateurs). S'ouvrait aussi avec la supervision
     * ou le paramétrage du workflow, ou la lecture des fiches utilisateur.
     */
    AUDIT_GLOBAL_READ(DomainePermission.SYSTEME, "Consulter les journaux globaux d'audit et d'activités ClickHouse."),

    /**
     * Administrer la messagerie professionnelle : voir l'état des boîtes,
     * doter les comptes existants, retenter une création, gérer les boîtes
     * partagées et leur rattachement aux postes. Ne donne accès au contenu
     * d'aucune boîte.
     */
    MESSAGERIE_ADMINISTRER(DomainePermission.MESSAGERIE, "Administrer les boîtes de la messagerie professionnelle, sans accès à leur contenu."),
    /**
     * Ouvrir une discussion instantanée sans y participer, pour une heure et sur
     * un motif qui se garde. Donne aussi accès au journal de ces consultations.
     */
    DISCUSSIONS_CONSULTER(DomainePermission.MESSAGERIE, "Ouvrir une discussion instantanée sans y participer, sur un motif enregistré ; lire le journal de ces consultations.");

    private final DomainePermission domaine;
    private final String description;

    Permissions(DomainePermission domaine, String description) {
        this.domaine = domaine;
        this.description = description;
    }

    /** Domaine fonctionnel sous lequel l'écran d'attribution range la permission. */
    public DomainePermission domaine() {
        return domaine;
    }

    /** Ce que la permission ouvre, en une phrase, pour qui l'attribue. */
    public String description() {
        return description;
    }
}

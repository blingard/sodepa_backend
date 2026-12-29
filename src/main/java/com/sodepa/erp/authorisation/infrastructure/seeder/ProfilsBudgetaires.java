package com.sodepa.erp.authorisation.infrastructure.seeder;

import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.utils.Permissions;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Profils de la procédure budgétaire (US-BUD-115, § 3 de la spécification).
 *
 * <p>
 * Un profil dit ce que son porteur peut faire ; le périmètre (ses postes, ou
 * {@link Permissions#BUDGET_TOUTES_STRUCTURES}) dit sur quelles structures.
 * Le DUO, le CSAFC et le lecteur n'ont pas la vue globale : le même profil
 * sert donc à toutes les unités. Le chef de programme l'a, un programme
 * traversant les structures ; il lit, explique les écarts, renseigne ses
 * indicateurs, et décline ses activités en tâches par la nomenclature.
 * </p>
 *
 * <p>
 * Le Directeur Général et le DAF gardent leurs profils de gouvernance
 * ({@code PROFIL_DG}, {@code PROFIL_DAF_VALIDATION}), complétés par
 * {@link #DIRECTION_GENERALE} et {@link #DAF}.
 * </p>
 *
 * <p>
 * Le chef et l'agent du Service du Budget peuvent tous deux analyser et exécuter
 * une réallocation. Une même personne ne franchissant pas deux étapes d'un
 * dossier, réserver l'exécution au chef bloquerait toute demande qu'il a analysée.
 * </p>
 */
final class ProfilsBudgetaires {

    /** Lire le budget : exercices, référentiels, paramètres, lignes et montants. */
    private static final Set<Permissions> LECTURE = EnumSet.of(
            Permissions.GET_BUDGET_EXERCICE_INFO, Permissions.GET_BUDGET_NOMENCLATURE_INFO,
            Permissions.GET_BUDGET_STRUCTURE_INFO, Permissions.GET_BUDGET_NATURE_INFO,
            Permissions.GET_BUDGET_SOURCE_FINANCEMENT_INFO, Permissions.GET_BUDGET_PARAMETRE_INFO,
            Permissions.GET_BUDGET_LIGNE_INFO, Permissions.GET_BUDGET_VISA_INFO,
            Permissions.GET_BUDGET_ENGAGEMENT_INFO, Permissions.GET_BUDGET_REALLOCATION_INFO,
            Permissions.GET_BUDGET_RECETTE_INFO, Permissions.GET_BUDGET_RAPPORT_INFO,
            Permissions.GET_BUDGET_CAMPAGNE_INFO);

    /** Ce que la procédure budgétaire ajoute au profil du Directeur Général. */
    static final Set<Permissions> DIRECTION_GENERALE = EnumSet.of(
            Permissions.BUDGET_TOUTES_STRUCTURES, Permissions.RENDRE_EXECUTOIRE_BUDGET_EXERCICE,
            Permissions.VALIDATE_OR_REJECT_BUDGET_IMPORT, Permissions.VALIDATE_OR_REJECT_BUDGET_POINT_CONTROLE,
            Permissions.GET_BUDGET_VISA_INFO, Permissions.AUTORISER_BUDGET_DEPENSE, Permissions.GET_BUDGET_ENGAGEMENT_INFO,
            Permissions.TRAITER_BUDGET_ENGAGEMENT, Permissions.SIGNER_BUDGET_ENGAGEMENT_DG,
            Permissions.ANNULER_BUDGET_ENGAGEMENT, Permissions.LIQUIDER_BUDGET_ENGAGEMENT,
            Permissions.GET_BUDGET_REALLOCATION_INFO, Permissions.DECIDER_BUDGET_REALLOCATION,
            Permissions.PRENDRE_MESURE_CONSERVATOIRE_BUDGET, Permissions.GET_BUDGET_RECETTE_INFO,
            Permissions.GET_BUDGET_RAPPROCHEMENT, Permissions.GET_BUDGET_RAPPORT_INFO,
            Permissions.CLORE_BUDGET_EXERCICE, Permissions.GET_BUDGET_CAMPAGNE_INFO,
            Permissions.SIGNER_BUDGET_CAMPAGNE, Permissions.VALIDER_BUDGET_PROJET);

    /** Ce que la procédure budgétaire ajoute au profil du DAF. */
    static final Set<Permissions> DAF = EnumSet.of(
            Permissions.BUDGET_TOUTES_STRUCTURES, Permissions.VALIDATE_OR_REJECT_BUDGET_IMPORT,
            Permissions.VALIDATE_OR_REJECT_BUDGET_POINT_CONTROLE,
            Permissions.GET_BUDGET_VISA_INFO, Permissions.GET_BUDGET_ENGAGEMENT_INFO,
            Permissions.TRAITER_BUDGET_ENGAGEMENT, Permissions.VISER_BUDGET_ENGAGEMENT_DAF,
            Permissions.GET_BUDGET_REALLOCATION_INFO, Permissions.ANALYSER_BUDGET_REALLOCATION,
            Permissions.PROPOSER_BUDGET_REALLOCATION, Permissions.GET_BUDGET_RECETTE_INFO,
            Permissions.GET_BUDGET_RAPPROCHEMENT, Permissions.GET_BUDGET_RAPPORT_INFO,
            Permissions.GET_BUDGET_CAMPAGNE_INFO);

    private ProfilsBudgetaires() {
    }

    static List<ProfilFonctionnelEntity> profils() {
        return List.of(
                profil("PROFIL_SDFBM", "Sous-Directeur Finances, Budget et Matériel (SDFBM)",
                        "Valide les référentiels et les lignes du budget, vise les engagements de la Direction Générale",
                        true, Permissions.BUDGET_TOUTES_STRUCTURES,
                        Permissions.VALIDATE_OR_REJECT_BUDGET_NOMENCLATURE,
                        Permissions.VALIDATE_OR_REJECT_BUDGET_PLAN_CODIFICATION,
                        Permissions.VALIDATE_OR_REJECT_BUDGET_STRUCTURE,
                        Permissions.VALIDATE_OR_REJECT_BUDGET_NATURE,
                        Permissions.VALIDATE_OR_REJECT_BUDGET_SOURCE_FINANCEMENT,
                        Permissions.VALIDATE_OR_REJECT_BUDGET_PARAMETRE,
                        Permissions.VALIDATE_OR_REJECT_BUDGET_LIGNE, Permissions.VALIDATE_OR_REJECT_BUDGET_IMPORT,
                        Permissions.VALIDATE_OR_REJECT_BUDGET_EXERCICE,
                        Permissions.VALIDATE_OR_REJECT_BUDGET_POINT_CONTROLE,
                        Permissions.TRAITER_BUDGET_ENGAGEMENT, Permissions.VISER_BUDGET_ENGAGEMENT_SDFBM,
                        Permissions.ANALYSER_BUDGET_REALLOCATION, Permissions.GET_BUDGET_RAPPROCHEMENT),
                profil("PROFIL_CHEF_BUDGET", "Chef du Service du Budget",
                        "Prépare le budget et ses référentiels, suit son exécution dans toutes les structures",
                        false, Permissions.BUDGET_TOUTES_STRUCTURES,
                        Permissions.INIT_CREATE_BUDGET_EXERCICE, Permissions.INIT_APPROUVER_BUDGET_EXERCICE,
                        Permissions.AUTORISER_BUDGET_REGIME_TRANSITOIRE,
                        Permissions.INIT_CREATE_BUDGET_NOMENCLATURE, Permissions.INIT_UPDATE_BUDGET_NOMENCLATURE,
                        Permissions.INIT_IMPORT_BUDGET_PLAN_CODIFICATION, Permissions.INIT_IMPORT_BUDGET_LIGNES,
                        Permissions.INIT_CREATE_BUDGET_STRUCTURE, Permissions.INIT_UPDATE_BUDGET_STRUCTURE,
                        Permissions.INIT_CREATE_BUDGET_NATURE, Permissions.INIT_UPDATE_BUDGET_NATURE,
                        // Une nature se rattache à un compte du plan : il faut pouvoir le chercher.
                        Permissions.LIST_ALL_COMPTE,
                        Permissions.INIT_CREATE_BUDGET_SOURCE_FINANCEMENT, Permissions.INIT_UPDATE_BUDGET_SOURCE_FINANCEMENT,
                        Permissions.INIT_UPDATE_BUDGET_PARAMETRE,
                        Permissions.INIT_CREATE_BUDGET_LIGNE, Permissions.INIT_UPDATE_BUDGET_LIGNE,
                        Permissions.LISTER_LIGNES_IMPUTABLES, Permissions.VISER_BUDGET, Permissions.LIBERER_BUDGET_VISA,
                        Permissions.ETABLIR_BUDGET_ENGAGEMENT, Permissions.ANNULER_BUDGET_ENGAGEMENT,
                        Permissions.INIT_UPDATE_BUDGET_POINT_CONTROLE, Permissions.TRAITER_BUDGET_ANOMALIE,
                        Permissions.ENGAGER_BUDGET_PAIE, Permissions.GERER_BUDGET_CAISSE_B,
                        Permissions.DEMANDER_BUDGET_REALLOCATION, Permissions.ANALYSER_BUDGET_REALLOCATION,
                        Permissions.ENREGISTRER_ACTE_BUDGET_REALLOCATION, Permissions.EXECUTER_BUDGET_REALLOCATION,
                        Permissions.CONSTATER_BUDGET_ENCAISSEMENT, Permissions.IMPUTER_BUDGET_ENCAISSEMENT,
                        Permissions.GET_BUDGET_RAPPROCHEMENT, Permissions.EXPLIQUER_BUDGET_ECART,
                        Permissions.SAISIR_BUDGET_INDICATEUR, Permissions.ETABLIR_BUDGET_RAPPORT,
                        Permissions.PREPARER_BUDGET_CLOTURE, Permissions.EVALUER_BUDGET_EXECUTION,
                        Permissions.PREPARER_BUDGET_AVANT_PROJET, Permissions.TRANSMETTRE_BUDGET_AVANT_PROJET,
                        Permissions.CONSOLIDER_BUDGET_PROJET),
                profil("PROFIL_AGENT_BUDGET", "Agent du Service du Budget",
                        "Saisit les lignes du budget et traite les dépenses de toutes les structures",
                        false, Permissions.BUDGET_TOUTES_STRUCTURES,
                        Permissions.INIT_CREATE_BUDGET_LIGNE, Permissions.INIT_UPDATE_BUDGET_LIGNE,
                        Permissions.LISTER_LIGNES_IMPUTABLES, Permissions.DEMANDER_BUDGET_VISA,
                        Permissions.VISER_BUDGET, Permissions.LIBERER_BUDGET_VISA, Permissions.ETABLIR_BUDGET_ENGAGEMENT,
                        Permissions.ENGAGER_BUDGET_PAIE, Permissions.GERER_BUDGET_CAISSE_B,
                        Permissions.DEMANDER_BUDGET_REALLOCATION, Permissions.ANALYSER_BUDGET_REALLOCATION,
                        Permissions.ENREGISTRER_ACTE_BUDGET_REALLOCATION, Permissions.EXECUTER_BUDGET_REALLOCATION,
                        Permissions.CONSTATER_BUDGET_ENCAISSEMENT, Permissions.IMPUTER_BUDGET_ENCAISSEMENT,
                        Permissions.GET_BUDGET_RAPPROCHEMENT, Permissions.EXPLIQUER_BUDGET_ECART,
                        Permissions.SAISIR_BUDGET_INDICATEUR, Permissions.ETABLIR_BUDGET_RAPPORT),
                profil("PROFIL_DUO", "Directeur d'Unité Opérationnelle (DUO)",
                        "Ordonnateur de son unité : suit le budget de sa structure et signe ses engagements",
                        true, Permissions.LIBERER_BUDGET_VISA,
                        Permissions.TRAITER_BUDGET_ENGAGEMENT, Permissions.SIGNER_BUDGET_ENGAGEMENT_UNITE,
                        Permissions.ANNULER_BUDGET_ENGAGEMENT, Permissions.LIQUIDER_BUDGET_ENGAGEMENT,
                        Permissions.DEMANDER_BUDGET_REALLOCATION, Permissions.ETABLIR_BUDGET_RAPPORT,
                        Permissions.PREPARER_BUDGET_AVANT_PROJET, Permissions.TRANSMETTRE_BUDGET_AVANT_PROJET),
                profil("PROFIL_CSAFC", "Chef du Service Administratif, Financier et Comptable d'une unité (CSAFC)",
                        "Service d'engagement de son unité : suit et impute les dépenses de sa structure",
                        false, Permissions.LISTER_LIGNES_IMPUTABLES, Permissions.DEMANDER_BUDGET_VISA,
                        Permissions.VISER_BUDGET, Permissions.LIBERER_BUDGET_VISA, Permissions.ETABLIR_BUDGET_ENGAGEMENT,
                        Permissions.GERER_BUDGET_CAISSE_B, Permissions.DEMANDER_BUDGET_REALLOCATION,
                        Permissions.CONSTATER_BUDGET_ENCAISSEMENT, Permissions.IMPUTER_BUDGET_ENCAISSEMENT,
                        Permissions.EXPLIQUER_BUDGET_ECART, Permissions.ETABLIR_BUDGET_RAPPORT,
                        Permissions.PREPARER_BUDGET_AVANT_PROJET),
                profil("PROFIL_CHEF_MARCHES_BUDGET", "Chef du Service des Marchés — suivi des commandes",
                        "Suit les bons de commande, met les fournisseurs en demeure et annule les bons expirés",
                        false, Permissions.BUDGET_TOUTES_STRUCTURES, Permissions.GERER_BUDGET_BON_COMMANDE),
                profil("PROFIL_TRESORERIE_BUDGET", "Trésorerie — paiements et encaissements",
                        "Constate le paiement des dépenses liquidées et l'encaissement des recettes",
                        false, Permissions.BUDGET_TOUTES_STRUCTURES, Permissions.CONSTATER_BUDGET_PAIEMENT,
                        Permissions.CONSTATER_BUDGET_ENCAISSEMENT),
                profil("PROFIL_COMITE_REALLOCATION", "Comité de réallocation budgétaire — président et secrétaire",
                        "Enregistre l'avis du comité et reçoit les relances quand le délai est dépassé",
                        false, Permissions.BUDGET_TOUTES_STRUCTURES, Permissions.DONNER_AVIS_BUDGET_REALLOCATION),
                profil("PROFIL_SECRETARIAT_DG_BUDGET", "Secrétariat du DG — actes de réallocation",
                        "Enregistre la saisine des tutelles, leur réponse et les résolutions du CA",
                        false, Permissions.BUDGET_TOUTES_STRUCTURES, Permissions.ENREGISTRER_ACTE_BUDGET_REALLOCATION),
                profil("PROFIL_CHEF_PROGRAMME", "Chef de programme",
                        "Prépare le CDMT et le projet de performance de son programme, suit ses crédits et ses écarts",
                        false, Permissions.BUDGET_TOUTES_STRUCTURES, Permissions.EXPLIQUER_BUDGET_ECART,
                        Permissions.SAISIR_BUDGET_INDICATEUR, Permissions.PROGRAMMER_BUDGET,
                        Permissions.INIT_CREATE_BUDGET_NOMENCLATURE),
                profil("PROFIL_DPD_BUDGET", "DPD et CSPP — élaboration du budget",
                        "Conduit la campagne budgétaire, évalue l'exécution et consolide le projet de budget",
                        false, Permissions.BUDGET_TOUTES_STRUCTURES, Permissions.PREPARER_BUDGET_CAMPAGNE,
                        Permissions.EVALUER_BUDGET_EXECUTION, Permissions.CONSOLIDER_BUDGET_PROJET),
                profil("PROFIL_EVALUATION_BUDGET", "DCAI et contrôle de gestion — évaluation du budget",
                        "Rédige le rapport d'évaluation de l'exécution du budget",
                        false, Permissions.BUDGET_TOUTES_STRUCTURES, Permissions.EVALUER_BUDGET_EXECUTION),
                profil("PROFIL_LECTEUR_BUDGET", "Lecteur du budget",
                        "Consulte le budget de sa structure, en lecture",
                        false));
    }

    private static ProfilFonctionnelEntity profil(String code, String libelle, String description, boolean mfa,
                                                  Permissions... propres) {
        Set<Permissions> permissions = new HashSet<>(LECTURE);
        permissions.addAll(List.of(propres));
        return ProfilFonctionnelEntity.builder().code(code).libelle(libelle).description(description)
                .mfaRequis(mfa).permissions(permissions).actif(true).build();
    }
}

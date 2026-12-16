package com.sodepa.erp.workflow.application.lanceurs;

import com.sodepa.erp.utils.Permissions;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static java.util.Map.entry;

/**
 * Le droit de créer chaque type d'entité : celui qu'un circuit donne à ceux
 * qu'il désigne pour le lancer.
 * <p>
 * Un type absent ne peut pas désigner de lanceurs : son droit de création
 * ouvre aussi d'autres actions. Les profils et les règles de séparation des
 * tâches se créent avec {@code INIT_UPDATE_USER}, qui modifie aussi les
 * comptes.
 * </p>
 */
public final class DroitsDeCreation {

    private static final Map<String, Permissions> PAR_ENTITE = Map.ofEntries(
            entry("BANQUE", Permissions.INIT_CREATE_BANK),
            entry("TIERS", Permissions.INIT_CREATE_TIERS),
            entry("COMPTE", Permissions.INIT_CREATE_COMPTE),
            entry("JOURNAL", Permissions.INIT_CREATE_JOURNAL),
            entry("IMMOBILISATION", Permissions.INIT_CREATE_IMMOBILISATION),
            entry("ECRITURE", Permissions.INIT_CREATE_ECRITURE),
            entry("FOURNISSEUR", Permissions.CREATE_PROVIDER),
            entry("EXPRESSION_BESOIN", Permissions.CREATE_EXPRESSION),
            entry("MARCHE_DOSSIER", Permissions.CREATE_FOLDER),
            entry("MARCHE_RECEPTION_PV", Permissions.CREATE_RECEPTION),
            entry("EMPLOYE", Permissions.CREATE_EMPLOYE),
            entry("DEROGATION_PERMISSION", Permissions.CREATE_DEROGATION),
            entry("PAIE_PERIODE", Permissions.CREATE_PERIODE_PAIE),
            entry("PAIE_VARIABLE", Permissions.CREATE_VARIABLE_PAIE),
            entry("UNITE_ORGANISATIONNELLE", Permissions.CREATE_UNITE),
            entry("POSTE", Permissions.CREATE_POSTE),
            entry("AFFECTATION_POSTE", Permissions.CREATE_AFFECTATION),
            entry("DELEGATION_SIGNATURE", Permissions.CREATE_DELEGATION),
            entry("USER", Permissions.INIT_CREATE_USER),
            entry("REGIE_APPROVISIONNEMENT", Permissions.CREATE_APPROVISIONNEMENT),
            entry("REGIE_DEPENSE", Permissions.CREATE_DEPENSE_REGIE),
            entry("BOVIN_NAISSANCE", Permissions.CREATE_BOVIN),
            entry("HERD_COMPOSITION", Permissions.GENERATE_HERD_COMPOSITION),
            entry("BUDGET_EXERCICE", Permissions.INIT_CREATE_BUDGET_EXERCICE),
            entry("BUDGET_NOMENCLATURE", Permissions.INIT_CREATE_BUDGET_NOMENCLATURE),
            entry("BUDGET_STRUCTURE", Permissions.INIT_CREATE_BUDGET_STRUCTURE),
            entry("BUDGET_NATURE", Permissions.INIT_CREATE_BUDGET_NATURE),
            entry("BUDGET_SOURCE_FINANCEMENT", Permissions.INIT_CREATE_BUDGET_SOURCE_FINANCEMENT),
            entry("BUDGET_LIGNE", Permissions.INIT_CREATE_BUDGET_LIGNE));

    /**
     * Ce qu'il faut pouvoir lire pour créer chaque type : l'écran qui porte le bouton. Choisir un
     * employé ou un fournisseur dans un formulaire ne demande aucun droit de plus : le droit de créer
     * ouvre une liste réduite, sans salaire ni RIB. De même, créer une période ou une variable de paie
     * ouvre la liste des périodes, sans montant ni bulletin : ces deux types sont absents.
     */
    private static final Map<String, Set<Permissions>> CONSULTATION = Map.ofEntries(
            entry("BANQUE", Set.of(Permissions.GET_FULL_BANK_INFO, Permissions.LIST_ALL_BANKS)),
            entry("TIERS", Set.of(Permissions.GET_FULL_TIERS_INFO, Permissions.LIST_ALL_TIERS)),
            entry("COMPTE", Set.of(Permissions.GET_FULL_COMPTE_INFO, Permissions.LIST_ALL_COMPTE)),
            entry("JOURNAL", Set.of(Permissions.GET_FULL_JOURNAL_INFO, Permissions.LIST_ALL_JOURNAUX)),
            entry("IMMOBILISATION", Set.of(Permissions.GET_FULL_IMMOBILISATION_INFO)),
            entry("ECRITURE", Set.of(Permissions.VIEW_ECRITURE, Permissions.LIST_ALL_JOURNAUX)),
            entry("FOURNISSEUR", Set.of(Permissions.LIST_PROVIDERS)),
            entry("EXPRESSION_BESOIN", Set.of(Permissions.LIST_EXPRESSIONS, Permissions.VIEW_EXPRESSION)),
            entry("MARCHE_DOSSIER", Set.of(Permissions.LIST_FOLDERS, Permissions.VIEW_FOLDER)),
            entry("MARCHE_RECEPTION_PV", Set.of(Permissions.LIST_RECEPTIONS, Permissions.LIST_FOLDERS)),
            entry("EMPLOYE", Set.of(Permissions.LIST_EMPLOYE, Permissions.VIEW_EMPLOYE)),
            entry("DEROGATION_PERMISSION", Set.of(Permissions.VIEW_DEROGATION)),
            entry("UNITE_ORGANISATIONNELLE", Set.of(Permissions.GET_ORGANIGRAMME_INFO)),
            entry("POSTE", Set.of(Permissions.GET_ORGANIGRAMME_INFO)),
            entry("AFFECTATION_POSTE", Set.of(Permissions.GET_ORGANIGRAMME_INFO)),
            entry("DELEGATION_SIGNATURE", Set.of(Permissions.GET_ORGANIGRAMME_INFO)),
            entry("USER", Set.of(Permissions.GET_FULL_USER_INFO)),
            entry("REGIE_APPROVISIONNEMENT", Set.of(Permissions.VIEW_REGIE)),
            entry("REGIE_DEPENSE", Set.of(Permissions.VIEW_REGIE)),
            entry("BOVIN_NAISSANCE", Set.of(Permissions.VIEW_CHEPTEL)),
            entry("HERD_COMPOSITION", Set.of(Permissions.VIEW_CHEPTEL)),
            entry("BUDGET_EXERCICE", Set.of(Permissions.GET_BUDGET_EXERCICE_INFO)),
            entry("BUDGET_NOMENCLATURE", Set.of(Permissions.GET_BUDGET_NOMENCLATURE_INFO)),
            entry("BUDGET_STRUCTURE", Set.of(Permissions.GET_BUDGET_STRUCTURE_INFO)),
            entry("BUDGET_NATURE", Set.of(Permissions.GET_BUDGET_NATURE_INFO)),
            entry("BUDGET_SOURCE_FINANCEMENT", Set.of(Permissions.GET_BUDGET_SOURCE_FINANCEMENT_INFO)),
            entry("BUDGET_LIGNE", Set.of(Permissions.GET_BUDGET_LIGNE_INFO)));

    private DroitsDeCreation() {
    }

    /** Le droit de créer ce type, s'il peut se donner par un circuit. */
    public static Optional<Permissions> pour(String entite) {
        return entite == null ? Optional.empty() : Optional.ofNullable(PAR_ENTITE.get(entite));
    }

    /** Les droits de lire que reçoit, avec celui de créer, qui est désigné pour lancer ce type. */
    public static Set<Permissions> consultation(String entite) {
        return CONSULTATION.getOrDefault(entite, Set.of());
    }

    /** Les types dont un circuit peut désigner les lanceurs. */
    public static Set<String> entites() {
        return PAR_ENTITE.keySet();
    }
}

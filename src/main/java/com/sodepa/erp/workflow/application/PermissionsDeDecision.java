package com.sodepa.erp.workflow.application;

import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.Permissions;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * Permission exigée pour décider (valider ou rejeter) une demande maker-checker,
 * objet par objet.
 * <p>
 * Le workflow applique la décision finale sous l'identité du dernier valideur,
 * et l'adaptateur de l'objet contrôle alors cette permission. Si le dernier
 * valideur ne la détient pas, toute la décision est refusée à la fin du
 * circuit. Cette table permet de le détecter dès l'enregistrement du circuit
 * ({@link ControleDerniereEtapeCircuit}).
 * </p>
 * <p>
 * Elle recopie le contrôle de chaque méthode appelée par
 * {@link WorkflowCompletionOrchestrator#executeMakerCheckerDecision} ; un test
 * vérifie que chaque objet décidé par l'orchestrateur y figure.
 * </p>
 */
public final class PermissionsDeDecision {

    private static final Map<MakerCheckerEntityName, Permissions> TABLE = new EnumMap<>(MakerCheckerEntityName.class);

    static {
        TABLE.put(MakerCheckerEntityName.BANQUE, Permissions.VALIDATE_OR_REJECT_BANK_INFO);
        TABLE.put(MakerCheckerEntityName.FISCALYEARCLOSING, Permissions.INIT_CREATE_FISCAL_YEAR_CLOSING);
        TABLE.put(MakerCheckerEntityName.TIERS, Permissions.VALIDATE_OR_REJECT_TIERS);
        TABLE.put(MakerCheckerEntityName.COMPTE, Permissions.VALIDATE_OR_REJECT_COMPTE);
        TABLE.put(MakerCheckerEntityName.IMMOBILISATION, Permissions.VALIDATE_OR_REJECT_IMMOBILISATION);
        TABLE.put(MakerCheckerEntityName.JOURNAL, Permissions.VALIDATE_OR_REJECT_JOURNAL);
        TABLE.put(MakerCheckerEntityName.ECRITURE, Permissions.VALIDATE_OR_REJECT_ECRITURE);
        TABLE.put(MakerCheckerEntityName.USER, Permissions.VALIDATE_OR_REJECT_USER);
        TABLE.put(MakerCheckerEntityName.FOURNISSEUR, Permissions.VALIDATE_PROVIDER);
        TABLE.put(MakerCheckerEntityName.EXPRESSION_BESOIN, Permissions.VALIDATE_EXPRESSION);
        TABLE.put(MakerCheckerEntityName.MARCHE_DOSSIER, Permissions.VALIDATE_FOLDER);
        TABLE.put(MakerCheckerEntityName.MARCHE_RECEPTION_PV, Permissions.VALIDATE_RECEPTION);
        TABLE.put(MakerCheckerEntityName.LIQUIDATION_FACTURE, Permissions.VALIDATE_LIQUIDATION);
        TABLE.put(MakerCheckerEntityName.BUDGET_EXERCICE, Permissions.VALIDATE_OR_REJECT_BUDGET_EXERCICE);
        TABLE.put(MakerCheckerEntityName.BUDGET_NOMENCLATURE, Permissions.VALIDATE_OR_REJECT_BUDGET_NOMENCLATURE);
        TABLE.put(MakerCheckerEntityName.BUDGET_STRUCTURE, Permissions.VALIDATE_OR_REJECT_BUDGET_STRUCTURE);
        TABLE.put(MakerCheckerEntityName.BUDGET_NATURE, Permissions.VALIDATE_OR_REJECT_BUDGET_NATURE);
        TABLE.put(MakerCheckerEntityName.BUDGET_POINT_CONTROLE, Permissions.VALIDATE_OR_REJECT_BUDGET_POINT_CONTROLE);
        TABLE.put(MakerCheckerEntityName.BUDGET_SOURCE_FINANCEMENT, Permissions.VALIDATE_OR_REJECT_BUDGET_SOURCE_FINANCEMENT);
        TABLE.put(MakerCheckerEntityName.BUDGET_PARAMETRE, Permissions.VALIDATE_OR_REJECT_BUDGET_PARAMETRE);
        TABLE.put(MakerCheckerEntityName.BUDGET_LIGNE, Permissions.VALIDATE_OR_REJECT_BUDGET_LIGNE);
        TABLE.put(MakerCheckerEntityName.BUDGET_PLAN_CODIFICATION, Permissions.VALIDATE_OR_REJECT_BUDGET_PLAN_CODIFICATION);
        TABLE.put(MakerCheckerEntityName.BUDGET_IMPORT, Permissions.VALIDATE_OR_REJECT_BUDGET_IMPORT);
        TABLE.put(MakerCheckerEntityName.UNITE_ORGANISATIONNELLE, Permissions.VALIDATE_UNITE);
        TABLE.put(MakerCheckerEntityName.POSTE, Permissions.VALIDATE_POSTE);
        TABLE.put(MakerCheckerEntityName.AFFECTATION_POSTE, Permissions.VALIDATE_AFFECTATION);
        TABLE.put(MakerCheckerEntityName.DELEGATION_SIGNATURE, Permissions.VALIDATE_DELEGATION);
        TABLE.put(MakerCheckerEntityName.PAIE_PERIODE, Permissions.VALIDATE_PERIODE_PAIE);
        TABLE.put(MakerCheckerEntityName.PAIE_VARIABLE, Permissions.VALIDATE_VARIABLE_PAIE);
        TABLE.put(MakerCheckerEntityName.BOVIN_NAISSANCE, Permissions.VALIDATE_BOVIN);
        TABLE.put(MakerCheckerEntityName.BOVIN_MOUVEMENT, Permissions.VALIDATE_BOVIN);
        TABLE.put(MakerCheckerEntityName.BOVIN_SORTIE, Permissions.VALIDATE_BOVIN);
        TABLE.put(MakerCheckerEntityName.HERD_COMPOSITION, Permissions.VALIDATE_HERD_COMPOSITION);
        TABLE.put(MakerCheckerEntityName.EMPLOYE, Permissions.VALIDATE_EMPLOYE);
        TABLE.put(MakerCheckerEntityName.DEROGATION_PERMISSION, Permissions.VALIDATE_DEROGATION);
        TABLE.put(MakerCheckerEntityName.REGIE_APPROVISIONNEMENT, Permissions.VALIDATE_APPROVISIONNEMENT);
        TABLE.put(MakerCheckerEntityName.REGIE_DEPENSE, Permissions.VALIDATE_DEPENSE_REGIE);
        TABLE.put(MakerCheckerEntityName.PROFIL_COMPTE, Permissions.VALIDATE_OR_REJECT_USER);
        TABLE.put(MakerCheckerEntityName.PROFIL_POSTE, Permissions.VALIDATE_OR_REJECT_USER);
        TABLE.put(MakerCheckerEntityName.PROFIL_FONCTIONNEL, Permissions.VALIDATE_OR_REJECT_USER);
        TABLE.put(MakerCheckerEntityName.REGLE_SOD, Permissions.VALIDATE_OR_REJECT_USER);
        TABLE.put(MakerCheckerEntityName.MOT_DE_PASSE_PROVISOIRE, Permissions.VALIDATE_OR_REJECT_USER);
    }

    private PermissionsDeDecision() {
    }

    /** Permission de décision de l'objet ; vide pour un objet sans contrôle à la décision. */
    public static Optional<Permissions> pour(MakerCheckerEntityName objet) {
        return Optional.ofNullable(objet == null ? null : TABLE.get(objet));
    }

    /** Objets couverts, pour les tests de cohérence. */
    static Map<MakerCheckerEntityName, Permissions> table() {
        return Map.copyOf(TABLE);
    }
}

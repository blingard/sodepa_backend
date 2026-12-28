package com.sodepa.erp.budgetaire;

import com.sodepa.erp.budgetaire.anomalie.infrastructure.adapter.AnomalieAdapter;
import com.sodepa.erp.budgetaire.anomalie.presentation.rest.AnomalieRestController;
import com.sodepa.erp.budgetaire.caisse.infrastructure.adapter.CaisseBAdapter;
import com.sodepa.erp.budgetaire.caisse.presentation.rest.CaisseBRestController;
import com.sodepa.erp.budgetaire.cloture.infrastructure.adapter.ClotureAdapter;
import com.sodepa.erp.budgetaire.cloture.infrastructure.adapter.ReportAdapter;
import com.sodepa.erp.budgetaire.cloture.presentation.rest.ClotureBudgetaireRestController;
import com.sodepa.erp.budgetaire.ecart.infrastructure.adapter.EcartAdapter;
import com.sodepa.erp.budgetaire.ecart.presentation.rest.EcartRestController;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.AnnulationEngagementAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.BonCommandeAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.EditionEngagementAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.EngagementAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.PointControleAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.PropositionEngagementAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.SignatureEngagementAdapter;
import com.sodepa.erp.budgetaire.engagement.presentation.rest.BonCommandeRestController;
import com.sodepa.erp.budgetaire.engagement.presentation.rest.EditionEngagementRestController;
import com.sodepa.erp.budgetaire.engagement.presentation.rest.EngagementRestController;
import com.sodepa.erp.budgetaire.engagement.presentation.rest.PointControleRestController;
import com.sodepa.erp.budgetaire.engagement.presentation.rest.PropositionEngagementRestController;
import com.sodepa.erp.budgetaire.engagement.presentation.rest.SignatureEngagementRestController;
import com.sodepa.erp.budgetaire.engagement.presentation.rest.SuiviEngagementRestController;
import com.sodepa.erp.budgetaire.etat.infrastructure.adapter.EtatsDepensesAdapter;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.HistoriqueLigneAdapter;
import com.sodepa.erp.budgetaire.execution.presentation.rest.HistoriqueLigneRestController;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.DecisionExecutoireAdapter;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.ExerciceBudgetaireAdapter;
import com.sodepa.erp.budgetaire.exercice.presentation.rest.ExerciceBudgetaireRestController;
import com.sodepa.erp.budgetaire.importation.infrastructure.adapter.ImportBudgetAdapter;
import com.sodepa.erp.budgetaire.importation.presentation.rest.ImportBudgetRestController;
import com.sodepa.erp.budgetaire.indicateur.infrastructure.adapter.IndicateurAdapter;
import com.sodepa.erp.budgetaire.indicateur.presentation.rest.IndicateurRestController;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.ligne.presentation.rest.LigneBudgetaireRestController;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter.LiquidationAdapter;
import com.sodepa.erp.budgetaire.liquidation.presentation.rest.LiquidationRestController;
import com.sodepa.erp.budgetaire.nature.infrastructure.adapter.NatureBudgetaireAdapter;
import com.sodepa.erp.budgetaire.nature.presentation.rest.NatureBudgetaireRestController;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.adapter.NomenclatureAdapter;
import com.sodepa.erp.budgetaire.nomenclature.presentation.rest.NomenclatureRestController;
import com.sodepa.erp.budgetaire.paie.infrastructure.adapter.PaieBudgetaireAdapter;
import com.sodepa.erp.budgetaire.paie.presentation.rest.PaieBudgetaireRestController;
import com.sodepa.erp.budgetaire.paiement.infrastructure.adapter.PaiementAdapter;
import com.sodepa.erp.budgetaire.paiement.presentation.rest.PaiementRestController;
import com.sodepa.erp.budgetaire.parametre.infrastructure.adapter.ParametreBudgetaireAdapter;
import com.sodepa.erp.budgetaire.parametre.presentation.rest.ParametreBudgetaireRestController;
import com.sodepa.erp.budgetaire.plan.infrastructure.adapter.HistoriquePlansAdapter;
import com.sodepa.erp.budgetaire.plan.infrastructure.adapter.PlanCodificationAdapter;
import com.sodepa.erp.budgetaire.plan.presentation.rest.PlanCodificationRestController;
import com.sodepa.erp.budgetaire.rapport.infrastructure.adapter.RapportAdapter;
import com.sodepa.erp.budgetaire.rapport.presentation.rest.RapportRestController;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ActesReallocationAdapter;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.AnalyseReallocationAdapter;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ConsultationReallocationAdapter;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.DecisionReallocationAdapter;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.DemandeReallocationAdapter;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ExecutionReallocationAdapter;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.VersionsBudgetAdapter;
import com.sodepa.erp.budgetaire.reallocation.presentation.rest.CircuitReallocationRestController;
import com.sodepa.erp.budgetaire.reallocation.presentation.rest.ReallocationRestController;
import com.sodepa.erp.budgetaire.reallocation.presentation.rest.VersionsBudgetRestController;
import com.sodepa.erp.budgetaire.recette.infrastructure.adapter.EncaissementAdapter;
import com.sodepa.erp.budgetaire.recette.infrastructure.adapter.FicheRecettesAdapter;
import com.sodepa.erp.budgetaire.recette.infrastructure.adapter.RapprochementMensuelAdapter;
import com.sodepa.erp.budgetaire.recette.presentation.rest.RecetteRestController;
import com.sodepa.erp.budgetaire.situation.infrastructure.adapter.SituationBudgetaireAdapter;
import com.sodepa.erp.budgetaire.situation.presentation.rest.SituationBudgetaireRestController;
import com.sodepa.erp.budgetaire.source.infrastructure.adapter.SourceFinancementAdapter;
import com.sodepa.erp.budgetaire.source.presentation.rest.SourceFinancementRestController;
import com.sodepa.erp.budgetaire.structure.infrastructure.adapter.StructureBudgetaireAdapter;
import com.sodepa.erp.budgetaire.structure.presentation.rest.StructureBudgetaireRestController;
import com.sodepa.erp.budgetaire.transitoire.infrastructure.adapter.RegimeTransitoireAdapter;
import com.sodepa.erp.budgetaire.transitoire.presentation.rest.RegimeTransitoireRestController;
import com.sodepa.erp.budgetaire.visa.infrastructure.adapter.VisaBudgetaireAdapter;
import com.sodepa.erp.budgetaire.visa.presentation.rest.VisaBudgetaireRestController;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import static com.sodepa.erp.utils.Permissions.*;
import static com.sodepa.erp.utils.Permissions.CLORE_BUDGET_EXERCICE;
import static com.sodepa.erp.utils.Permissions.CONSTATER_BUDGET_ENCAISSEMENT;
import static com.sodepa.erp.utils.Permissions.ETABLIR_BUDGET_RAPPORT;
import static com.sodepa.erp.utils.Permissions.EXPLIQUER_BUDGET_ECART;
import static com.sodepa.erp.utils.Permissions.GET_BUDGET_RAPPORT_INFO;
import static com.sodepa.erp.utils.Permissions.GET_BUDGET_RAPPROCHEMENT;
import static com.sodepa.erp.utils.Permissions.GET_BUDGET_RECETTE_INFO;
import static com.sodepa.erp.utils.Permissions.IMPUTER_BUDGET_ENCAISSEMENT;
import static com.sodepa.erp.utils.Permissions.PREPARER_BUDGET_CLOTURE;
import static com.sodepa.erp.utils.Permissions.SAISIR_BUDGET_INDICATEUR;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/**
 * Référentiels budgétaires (lot 3) : chaque route exige une seule permission
 * (sauf {@link #PLUSIEURS_DROITS}), celle que son adaptateur contrôle ensuite.
 * <p>
 * Les adaptateurs contrôlaient déjà leurs droits, mais les routes n'en
 * déclaraient aucun. Une seule table sert ici aux deux côtés : l'annotation de
 * chaque route, lue par réflexion, et le contrôle de la méthode d'adaptateur de
 * même nom, appelée avec ses dépendances (hors {@link UtilsService}) et ses
 * arguments à {@code null} : un refus obtenu prouve que le contrôle passe avant
 * tout accès aux données. Une route ajoutée sans entrée dans la table fait
 * échouer le test. Un contrôleur dont les routes relèvent de plusieurs
 * adaptateurs a une entrée par adaptateur : ensemble, elles couvrent ses routes.
 * </p>
 */
@ExtendWith(MockitoExtension.class)
class ReferentielsBudgetairesPermissionsTest {

    private record Referentiel(Class<?> controleur, Class<?> adaptateur, Map<String, Permissions> routes) {
    }

    private static final List<Referentiel> REFERENTIELS = List.of(
            new Referentiel(ExerciceBudgetaireRestController.class, ExerciceBudgetaireAdapter.class, Map.of(
                    "initCreer", INIT_CREATE_BUDGET_EXERCICE,
                    "verifierCreation", INIT_CREATE_BUDGET_EXERCICE,
                    "initApprouver", INIT_APPROUVER_BUDGET_EXERCICE,
                    "document", GET_BUDGET_EXERCICE_INFO,
                    "decider", VALIDATE_OR_REJECT_BUDGET_EXERCICE,
                    "demandesEnAttente", VALIDATE_OR_REJECT_BUDGET_EXERCICE,
                    "lister", GET_BUDGET_EXERCICE_INFO,
                    "consulter", GET_BUDGET_EXERCICE_INFO)),
            new Referentiel(ExerciceBudgetaireRestController.class, DecisionExecutoireAdapter.class, Map.of(
                    "rendreExecutoire", RENDRE_EXECUTOIRE_BUDGET_EXERCICE)),
            new Referentiel(LigneBudgetaireRestController.class, LigneBudgetaireAdapter.class, Map.of(
                    "initCreer", INIT_CREATE_BUDGET_LIGNE,
                    "verifierCreation", INIT_CREATE_BUDGET_LIGNE,
                    "initModifier", INIT_UPDATE_BUDGET_LIGNE,
                    "initSupprimer", INIT_UPDATE_BUDGET_LIGNE,
                    "decider", VALIDATE_OR_REJECT_BUDGET_LIGNE,
                    "demandesEnAttente", VALIDATE_OR_REJECT_BUDGET_LIGNE,
                    "lister", GET_BUDGET_LIGNE_INFO,
                    "totaliser", GET_BUDGET_LIGNE_INFO,
                    "lignesImputables", Permissions.LISTER_LIGNES_IMPUTABLES,
                    "consulter", GET_BUDGET_LIGNE_INFO)),
            new Referentiel(ImportBudgetRestController.class, ImportBudgetAdapter.class, Map.of(
                    "modele", INIT_IMPORT_BUDGET_LIGNES,
                    "analyser", INIT_IMPORT_BUDGET_LIGNES,
                    "initImporter", INIT_IMPORT_BUDGET_LIGNES,
                    "decider", VALIDATE_OR_REJECT_BUDGET_IMPORT,
                    "demandesEnAttente", VALIDATE_OR_REJECT_BUDGET_IMPORT,
                    "lister", GET_BUDGET_LIGNE_INFO,
                    "lignesDeVersion", GET_BUDGET_LIGNE_INFO,
                    "fichier", GET_BUDGET_LIGNE_INFO)),
            new Referentiel(SituationBudgetaireRestController.class, SituationBudgetaireAdapter.class, Map.of(
                    "consulter", GET_BUDGET_LIGNE_INFO,
                    "exporter", GET_BUDGET_LIGNE_INFO)),
            new Referentiel(HistoriqueLigneRestController.class, HistoriqueLigneAdapter.class, Map.of(
                    "historique", GET_BUDGET_LIGNE_INFO,
                    "exporterHistorique", GET_BUDGET_LIGNE_INFO)),
            new Referentiel(NatureBudgetaireRestController.class, NatureBudgetaireAdapter.class, Map.of(
                    "initCreer", INIT_CREATE_BUDGET_NATURE,
                    "verifierCreation", INIT_CREATE_BUDGET_NATURE,
                    "initModifier", INIT_UPDATE_BUDGET_NATURE,
                    "initDesactiver", INIT_UPDATE_BUDGET_NATURE,
                    "initReactiver", INIT_UPDATE_BUDGET_NATURE,
                    "decider", VALIDATE_OR_REJECT_BUDGET_NATURE,
                    "demandesEnAttente", VALIDATE_OR_REJECT_BUDGET_NATURE,
                    "lister", GET_BUDGET_NATURE_INFO,
                    "consulter", GET_BUDGET_NATURE_INFO)),
            new Referentiel(NomenclatureRestController.class, NomenclatureAdapter.class, Map.of(
                    "initCreer", INIT_CREATE_BUDGET_NOMENCLATURE,
                    "verifierCreation", INIT_CREATE_BUDGET_NOMENCLATURE,
                    "initModifier", INIT_UPDATE_BUDGET_NOMENCLATURE,
                    "initDesactiver", INIT_UPDATE_BUDGET_NOMENCLATURE,
                    "initReactiver", INIT_UPDATE_BUDGET_NOMENCLATURE,
                    "decider", VALIDATE_OR_REJECT_BUDGET_NOMENCLATURE,
                    "demandesEnAttente", VALIDATE_OR_REJECT_BUDGET_NOMENCLATURE,
                    "arbre", GET_BUDGET_NOMENCLATURE_INFO,
                    "consulter", GET_BUDGET_NOMENCLATURE_INFO)),
            new Referentiel(PlanCodificationRestController.class, PlanCodificationAdapter.class, Map.of(
                    "modele", INIT_IMPORT_BUDGET_PLAN_CODIFICATION,
                    "analyser", INIT_IMPORT_BUDGET_PLAN_CODIFICATION,
                    "initImporter", INIT_IMPORT_BUDGET_PLAN_CODIFICATION,
                    "decider", VALIDATE_OR_REJECT_BUDGET_PLAN_CODIFICATION,
                    "demandesEnAttente", VALIDATE_OR_REJECT_BUDGET_PLAN_CODIFICATION,
                    "ecarts", GET_BUDGET_NOMENCLATURE_INFO,
                    "document", GET_BUDGET_NOMENCLATURE_INFO)),
            new Referentiel(PlanCodificationRestController.class, HistoriquePlansAdapter.class, Map.of(
                    "lister", GET_BUDGET_NOMENCLATURE_INFO,
                    "consulter", GET_BUDGET_NOMENCLATURE_INFO,
                    "comparer", GET_BUDGET_NOMENCLATURE_INFO)),
            new Referentiel(RegimeTransitoireRestController.class, RegimeTransitoireAdapter.class, Map.of(
                    "autoriser", AUTORISER_BUDGET_REGIME_TRANSITOIRE,
                    "lever", AUTORISER_BUDGET_REGIME_TRANSITOIRE,
                    "consulter", GET_BUDGET_EXERCICE_INFO)),
            new Referentiel(VisaBudgetaireRestController.class, EtatsDepensesAdapter.class, Map.of(
                    "exporterVisas", GET_BUDGET_VISA_INFO)),
            new Referentiel(VisaBudgetaireRestController.class, VisaBudgetaireAdapter.class, Map.of(
                    "demander", DEMANDER_BUDGET_VISA,
                    "abandonner", DEMANDER_BUDGET_VISA,
                    "lister", GET_BUDGET_VISA_INFO,
                    "consulter", GET_BUDGET_VISA_INFO,
                    "document", GET_BUDGET_VISA_INFO,
                    "viser", VISER_BUDGET,
                    "refuser", VISER_BUDGET,
                    "liberer", VISER_BUDGET,
                    "autoriser", AUTORISER_BUDGET_DEPENSE)),
            new Referentiel(EngagementRestController.class, EtatsDepensesAdapter.class, Map.of(
                    "exporterEngagements", GET_BUDGET_ENGAGEMENT_INFO)),
            new Referentiel(EngagementRestController.class, EngagementAdapter.class, Map.ofEntries(
                    Map.entry("etablir", ETABLIR_BUDGET_ENGAGEMENT),
                    Map.entry("corriger", ETABLIR_BUDGET_ENGAGEMENT),
                    Map.entry("joindrePiece", ETABLIR_BUDGET_ENGAGEMENT),
                    Map.entry("retirerPiece", ETABLIR_BUDGET_ENGAGEMENT),
                    Map.entry("controler", ETABLIR_BUDGET_ENGAGEMENT),
                    Map.entry("transmettre", ETABLIR_BUDGET_ENGAGEMENT),
                    Map.entry("lister", GET_BUDGET_ENGAGEMENT_INFO),
                    Map.entry("consulter", GET_BUDGET_ENGAGEMENT_INFO),
                    Map.entry("regle", GET_BUDGET_ENGAGEMENT_INFO),
                    Map.entry("reprises", GET_BUDGET_ENGAGEMENT_INFO),
                    Map.entry("telechargerPiece", GET_BUDGET_ENGAGEMENT_INFO))),
            new Referentiel(SignatureEngagementRestController.class, SignatureEngagementAdapter.class, Map.of(
                    "aSigner", TRAITER_BUDGET_ENGAGEMENT,
                    "signer", TRAITER_BUDGET_ENGAGEMENT,
                    "refuser", TRAITER_BUDGET_ENGAGEMENT)),
            new Referentiel(SuiviEngagementRestController.class, AnnulationEngagementAdapter.class, Map.of(
                    "annuler", ANNULER_BUDGET_ENGAGEMENT,
                    "reduire", ANNULER_BUDGET_ENGAGEMENT)),
            new Referentiel(EditionEngagementRestController.class, EditionEngagementAdapter.class, Map.of(
                    "editer", GET_BUDGET_ENGAGEMENT_INFO,
                    "editerCommande", GET_BUDGET_ENGAGEMENT_INFO)),
            new Referentiel(LiquidationRestController.class, EtatsDepensesAdapter.class, Map.of(
                    "exporterLiquidations", GET_BUDGET_ENGAGEMENT_INFO)),
            new Referentiel(LiquidationRestController.class, LiquidationAdapter.class, Map.of(
                    "liquider", LIQUIDER_BUDGET_ENGAGEMENT,
                    "completer", ETABLIR_BUDGET_ENGAGEMENT,
                    "lister", GET_BUDGET_ENGAGEMENT_INFO)),
            new Referentiel(PaiementRestController.class, PaiementAdapter.class, Map.of(
                    "constater", CONSTATER_BUDGET_PAIEMENT,
                    "lister", GET_BUDGET_ENGAGEMENT_INFO)),
            new Referentiel(PaieBudgetaireRestController.class, PaieBudgetaireAdapter.class, Map.of(
                    "engager", ENGAGER_BUDGET_PAIE,
                    "signer", TRAITER_BUDGET_ENGAGEMENT,
                    "lister", GET_BUDGET_ENGAGEMENT_INFO)),
            new Referentiel(CaisseBRestController.class, CaisseBAdapter.class, Map.of(
                    "reapprovisionner", GERER_BUDGET_CAISSE_B,
                    "justifier", GERER_BUDGET_CAISSE_B,
                    "lister", GET_BUDGET_ENGAGEMENT_INFO)),
            new Referentiel(AnomalieRestController.class, EtatsDepensesAdapter.class, Map.of(
                    "exporterAnomalies", TRAITER_BUDGET_ANOMALIE)),
            new Referentiel(AnomalieRestController.class, AnomalieAdapter.class, Map.of(
                    "lister", TRAITER_BUDGET_ANOMALIE,
                    "traiter", TRAITER_BUDGET_ANOMALIE)),
            new Referentiel(PropositionEngagementRestController.class, PropositionEngagementAdapter.class, Map.of(
                    "propositions", ETABLIR_BUDGET_ENGAGEMENT)),
            new Referentiel(BonCommandeRestController.class, EtatsDepensesAdapter.class, Map.of(
                    "exporterBonsCommande", GET_BUDGET_ENGAGEMENT_INFO)),
            new Referentiel(BonCommandeRestController.class, BonCommandeAdapter.class, Map.of(
                    "lister", GET_BUDGET_ENGAGEMENT_INFO,
                    "mettreEnDemeure", GERER_BUDGET_BON_COMMANDE,
                    "annuler", GERER_BUDGET_BON_COMMANDE)),
            new Referentiel(PointControleRestController.class, PointControleAdapter.class, Map.of(
                    "initAjouter", INIT_UPDATE_BUDGET_POINT_CONTROLE,
                    "initRetirer", INIT_UPDATE_BUDGET_POINT_CONTROLE,
                    "initRetablir", INIT_UPDATE_BUDGET_POINT_CONTROLE,
                    "decider", VALIDATE_OR_REJECT_BUDGET_POINT_CONTROLE,
                    "demandesEnAttente", VALIDATE_OR_REJECT_BUDGET_POINT_CONTROLE,
                    "lister", GET_BUDGET_ENGAGEMENT_INFO)),
            new Referentiel(ReallocationRestController.class, ConsultationReallocationAdapter.class, Map.of(
                    "lister", GET_BUDGET_REALLOCATION_INFO,
                    "aTraiter", GET_BUDGET_REALLOCATION_INFO,
                    "etatConsolide", GET_BUDGET_REALLOCATION_INFO,
                    "exporterEtat", GET_BUDGET_REALLOCATION_INFO,
                    "consulter", GET_BUDGET_REALLOCATION_INFO,
                    "telechargerPiece", GET_BUDGET_REALLOCATION_INFO,
                    "exporterTableau", GET_BUDGET_REALLOCATION_INFO)),
            new Referentiel(ReallocationRestController.class, EtatsDepensesAdapter.class, Map.of(
                    "exporterReallocations", GET_BUDGET_REALLOCATION_INFO)),
            new Referentiel(ReallocationRestController.class, DemandeReallocationAdapter.class, Map.of(
                    "demander", DEMANDER_BUDGET_REALLOCATION,
                    "completer", DEMANDER_BUDGET_REALLOCATION,
                    "abandonner", DEMANDER_BUDGET_REALLOCATION,
                    "chercherLignes", DEMANDER_BUDGET_REALLOCATION,
                    "classer", DEMANDER_BUDGET_REALLOCATION)),
            new Referentiel(CircuitReallocationRestController.class, AnalyseReallocationAdapter.class, Map.of(
                    "analyser", ANALYSER_BUDGET_REALLOCATION,
                    "demanderComplement", ANALYSER_BUDGET_REALLOCATION,
                    "classerSansSuite", ANALYSER_BUDGET_REALLOCATION,
                    "proposer", PROPOSER_BUDGET_REALLOCATION,
                    "renvoyer", PROPOSER_BUDGET_REALLOCATION)),
            new Referentiel(CircuitReallocationRestController.class, DecisionReallocationAdapter.class, Map.of(
                    "donnerAvis", DONNER_AVIS_BUDGET_REALLOCATION,
                    "decider", DECIDER_BUDGET_REALLOCATION,
                    "prendreMesure", PRENDRE_MESURE_CONSERVATOIRE_BUDGET)),
            new Referentiel(CircuitReallocationRestController.class, ActesReallocationAdapter.class, Map.of(
                    "enregistrerResolution", ENREGISTRER_ACTE_BUDGET_REALLOCATION,
                    "saisirTutelle", ENREGISTRER_ACTE_BUDGET_REALLOCATION,
                    "enregistrerReponse", ENREGISTRER_ACTE_BUDGET_REALLOCATION)),
            new Referentiel(CircuitReallocationRestController.class, ExecutionReallocationAdapter.class, Map.of(
                    "executer", EXECUTER_BUDGET_REALLOCATION)),
            new Referentiel(VersionsBudgetRestController.class, VersionsBudgetAdapter.class, Map.of(
                    "listerVersions", GET_BUDGET_LIGNE_INFO,
                    "listerLignesVersion", GET_BUDGET_LIGNE_INFO,
                    "exporterLignesVersion", GET_BUDGET_LIGNE_INFO)),
            new Referentiel(ParametreBudgetaireRestController.class, ParametreBudgetaireAdapter.class, Map.of(
                    "initProgrammer", INIT_UPDATE_BUDGET_PARAMETRE,
                    "initAnnuler", INIT_UPDATE_BUDGET_PARAMETRE,
                    "decider", VALIDATE_OR_REJECT_BUDGET_PARAMETRE,
                    "demandesEnAttente", VALIDATE_OR_REJECT_BUDGET_PARAMETRE,
                    "lister", GET_BUDGET_PARAMETRE_INFO,
                    "tranchesAchat", GET_BUDGET_PARAMETRE_INFO,
                    "procedureAchat", GET_BUDGET_PARAMETRE_INFO,
                    "consulter", GET_BUDGET_PARAMETRE_INFO)),
            new Referentiel(SourceFinancementRestController.class, SourceFinancementAdapter.class, Map.of(
                    "initCreer", INIT_CREATE_BUDGET_SOURCE_FINANCEMENT,
                    "verifierCreation", INIT_CREATE_BUDGET_SOURCE_FINANCEMENT,
                    "initModifier", INIT_UPDATE_BUDGET_SOURCE_FINANCEMENT,
                    "initDesactiver", INIT_UPDATE_BUDGET_SOURCE_FINANCEMENT,
                    "initReactiver", INIT_UPDATE_BUDGET_SOURCE_FINANCEMENT,
                    "decider", VALIDATE_OR_REJECT_BUDGET_SOURCE_FINANCEMENT,
                    "demandesEnAttente", VALIDATE_OR_REJECT_BUDGET_SOURCE_FINANCEMENT,
                    "lister", GET_BUDGET_SOURCE_FINANCEMENT_INFO,
                    "consulter", GET_BUDGET_SOURCE_FINANCEMENT_INFO)),
            new Referentiel(RecetteRestController.class, EncaissementAdapter.class, Map.of(
                    "lister", GET_BUDGET_RECETTE_INFO,
                    "constater", CONSTATER_BUDGET_ENCAISSEMENT,
                    "imputer", IMPUTER_BUDGET_ENCAISSEMENT,
                    "annuler", IMPUTER_BUDGET_ENCAISSEMENT)),
            new Referentiel(RecetteRestController.class, EtatsDepensesAdapter.class, Map.of(
                    "exporterEncaissements", GET_BUDGET_RECETTE_INFO)),
            new Referentiel(RecetteRestController.class, FicheRecettesAdapter.class, Map.of(
                    "consulterFiche", GET_BUDGET_RECETTE_INFO,
                    "exporterFiche", GET_BUDGET_RECETTE_INFO)),
            new Referentiel(RecetteRestController.class, RapprochementMensuelAdapter.class, Map.of(
                    "consulterRapprochement", GET_BUDGET_RAPPROCHEMENT,
                    "exporterRapprochement", GET_BUDGET_RAPPROCHEMENT)),
            new Referentiel(EcartRestController.class, EcartAdapter.class, Map.of(
                    "listerEcarts", GET_BUDGET_RAPPORT_INFO,
                    "expliquer", EXPLIQUER_BUDGET_ECART,
                    "piece", GET_BUDGET_RAPPORT_INFO)),
            new Referentiel(IndicateurRestController.class, IndicateurAdapter.class, Map.of(
                    "listerIndicateurs", GET_BUDGET_RAPPORT_INFO,
                    "saisirValeur", SAISIR_BUDGET_INDICATEUR)),
            new Referentiel(RapportRestController.class, RapportAdapter.class, Map.of(
                    "listerRapports", GET_BUDGET_RAPPORT_INFO,
                    "consulterRapport", GET_BUDGET_RAPPORT_INFO,
                    "exporterRapport", GET_BUDGET_RAPPORT_INFO,
                    "genererRapports", ETABLIR_BUDGET_RAPPORT,
                    "remettreRapport", ETABLIR_BUDGET_RAPPORT)),
            new Referentiel(ClotureBudgetaireRestController.class, ClotureAdapter.class, Map.of(
                    "etatCloture", GET_BUDGET_RAPPORT_INFO,
                    "exporterCloture", GET_BUDGET_RAPPORT_INFO,
                    "demanderCloture", PREPARER_BUDGET_CLOTURE,
                    "validerCloture", CLORE_BUDGET_EXERCICE,
                    "refuserCloture", CLORE_BUDGET_EXERCICE)),
            new Referentiel(ClotureBudgetaireRestController.class, ReportAdapter.class, Map.of(
                    "proposerReports", PREPARER_BUDGET_CLOTURE,
                    "designerLigne", PREPARER_BUDGET_CLOTURE,
                    "deciderReports", CLORE_BUDGET_EXERCICE)),
            new Referentiel(StructureBudgetaireRestController.class, StructureBudgetaireAdapter.class, Map.of(
                    "initCreer", INIT_CREATE_BUDGET_STRUCTURE,
                    "verifierCreation", INIT_CREATE_BUDGET_STRUCTURE,
                    "initModifier", INIT_UPDATE_BUDGET_STRUCTURE,
                    "initDesactiver", INIT_UPDATE_BUDGET_STRUCTURE,
                    "initReactiver", INIT_UPDATE_BUDGET_STRUCTURE,
                    "decider", VALIDATE_OR_REJECT_BUDGET_STRUCTURE,
                    "demandesEnAttente", VALIDATE_OR_REJECT_BUDGET_STRUCTURE,
                    "lister", GET_BUDGET_STRUCTURE_INFO,
                    "consulter", GET_BUDGET_STRUCTURE_INFO)));

    /** Routes ouvertes à plusieurs droits, celui de la table en tête. */
    private static final Map<String, List<Permissions>> PLUSIEURS_DROITS = Map.of(
            // Le DUO libère une demande de son unité (US-BUD-202).
            "VisaBudgetaireRestController.liberer", List.of(VISER_BUDGET, SIGNER_BUDGET_ENGAGEMENT_UNITE),
            // Qui saisit une imputation choisit sa ligne dans la liste (US-BUD-241).
            "LigneBudgetaireRestController.lignesImputables", List.of(Permissions.LISTER_LIGNES_IMPUTABLES,
                    Permissions.CREATE_EXPRESSION, Permissions.UPDATE_EXPRESSION, Permissions.CREATE_FOLDER,
                    Permissions.ENGAGE_BUDGET, Permissions.CREATE_DEPENSE_REGIE));

    @Mock
    private UtilsService utilsService;

    @Test
    @DisplayName("chaque route exige exactement la permission de la table")
    void chaqueRouteExigeSaPermission() {
        List<String> ecarts = new ArrayList<>();
        Map<Class<?>, Map<String, Permissions>> tables = new LinkedHashMap<>();
        REFERENTIELS.forEach(r -> tables.computeIfAbsent(r.controleur(), c -> new HashMap<>()).putAll(r.routes()));
        for (Map.Entry<Class<?>, Map<String, Permissions>> table : tables.entrySet()) {
            Class<?> controleur = table.getKey();
            TreeSet<String> routes = new TreeSet<>();
            for (Method m : controleur.getDeclaredMethods()) {
                if (!AnnotatedElementUtils.hasAnnotation(m, RequestMapping.class)) {
                    continue;
                }
                routes.add(m.getName());
                Permissions attendue = table.getValue().get(m.getName());
                PreAuthorize annotation = m.getAnnotation(PreAuthorize.class);
                String lue = annotation == null ? "aucune annotation" : annotation.value();
                List<Permissions> plusieurs = PLUSIEURS_DROITS.get(controleur.getSimpleName() + "." + m.getName());
                String voulue = plusieurs == null ? "hasAuthority('" + attendue + "')"
                        : "hasAnyAuthority(" + plusieurs.stream().map(p -> "'" + p + "'")
                        .collect(java.util.stream.Collectors.joining(", ")) + ")";
                if (!voulue.equals(lue)) {
                    ecarts.add(controleur.getSimpleName() + "." + m.getName() + " : " + lue + " au lieu de " + voulue);
                }
            }
            assertEquals(new TreeSet<>(table.getValue().keySet()), routes,
                    controleur.getSimpleName() + " : la table doit couvrir toutes ses routes, et elles seules");
        }
        assertEquals(List.of(), ecarts);
    }

    @Test
    @DisplayName("sans la permission de sa route, chaque méthode d'adaptateur refuse avant de toucher aux données")
    void chaqueAdaptateurRefuseSansLaPermissionDeSaRoute() throws Exception {
        doThrow(new AccesRefuseException("refus")).when(utilsService).hasPermission(any());
        doThrow(new AccesRefuseException("refus")).when(utilsService).hasAnyPermission(any(Permissions[].class));
        List<String> ecarts = new ArrayList<>();
        for (Referentiel r : REFERENTIELS) {
            Object adaptateur = instancier(r.adaptateur());
            for (Map.Entry<String, Permissions> route : r.routes().entrySet()) {
                String nom = r.adaptateur().getSimpleName() + "." + route.getKey();
                Method methode = methodePublique(r.adaptateur(), route.getKey());
                clearInvocations(utilsService);
                try {
                    methode.invoke(adaptateur, argumentsVides(methode));
                    ecarts.add(nom + " : aucun refus");
                    continue;
                } catch (InvocationTargetException e) {
                    if (!(e.getCause() instanceof AccesRefuseException)) {
                        ecarts.add(nom + " : " + e.getCause().getClass().getSimpleName() + " au lieu d'un refus");
                        continue;
                    }
                }
                List<Permissions> plusieurs = PLUSIEURS_DROITS.get(r.controleur().getSimpleName() + "." + route.getKey());
                if (plusieurs == null) {
                    verify(utilsService).hasPermission(route.getValue());
                } else {
                    verify(utilsService).hasAnyPermission(plusieurs.toArray(Permissions[]::new));
                }
            }
        }
        assertEquals(List.of(), ecarts);
    }

    /** Construit l'adaptateur avec le seul {@link UtilsService} doublé, ses autres dépendances à {@code null}. */
    private Object instancier(Class<?> type) throws Exception {
        Constructor<?> constructeur = Arrays.stream(type.getConstructors())
                .max(Comparator.comparingInt(Constructor::getParameterCount))
                .orElseThrow();
        Object[] arguments = Arrays.stream(constructeur.getParameterTypes())
                .map(p -> p == UtilsService.class ? utilsService : valeurVide(p))
                .toArray();
        return constructeur.newInstance(arguments);
    }

    private static Method methodePublique(Class<?> type, String nom) {
        List<Method> trouvees = Arrays.stream(type.getMethods())
                .filter(m -> m.getName().equals(nom) && !Modifier.isStatic(m.getModifiers()))
                .toList();
        assertEquals(1, trouvees.size(), type.getSimpleName() + "." + nom + " doit exister, sans surcharge");
        return trouvees.get(0);
    }

    private static Object[] argumentsVides(Method methode) {
        return Arrays.stream(methode.getParameterTypes()).map(ReferentielsBudgetairesPermissionsTest::valeurVide).toArray();
    }

    private static Object valeurVide(Class<?> type) {
        if (type == boolean.class) {
            return false;
        }
        if (type == int.class) {
            return 0;
        }
        if (type == long.class) {
            return 0L;
        }
        return null;
    }
}

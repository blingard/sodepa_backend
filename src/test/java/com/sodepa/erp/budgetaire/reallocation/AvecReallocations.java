package com.sodepa.erp.budgetaire.reallocation;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.depense.DepenseIntegrationTest;
import com.sodepa.erp.budgetaire.execution.application.inputs.EngagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.Imputation;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.DemandeOperation;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.MoteurExecution;
import com.sodepa.erp.budgetaire.reallocation.application.DecisionDg;
import com.sodepa.erp.budgetaire.reallocation.application.DegreUrgence;
import com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.PointAnalyse;
import com.sodepa.erp.budgetaire.reallocation.application.SensAvis;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.AnalyserReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.DeciderReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.DemanderReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.DonnerAvisInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.TexteReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ActesReallocationAdapter;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.AnalyseReallocationAdapter;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ConsultationReallocationAdapter;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.DecisionReallocationAdapter;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.DemandeReallocationAdapter;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ExecutionReallocationAdapter;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.ReponseAnalyse;
import com.sodepa.erp.utils.Permissions;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.mockito.Mockito.when;

/**
 * Outils des tests de réallocation : la demande du guide, et une personne par
 * étape de la procédure.
 *
 * <p>
 * Le directeur du ranch de Ndokayo demande 1 500 000 FCFA de la ligne
 * « carburant » vers la ligne « vaccins ». La demande est de niveau 1 ou 2
 * selon le montant : la ligne carburant a 40 000 000 au budget, donc 2 000 000
 * au seuil de 5 %.
 * </p>
 */
public abstract class AvecReallocations extends DepenseIntegrationTest {

    protected static final String COMITE = "44444444-4444-4444-4444-444444444441";
    protected static final String SECRETARIAT = "44444444-4444-4444-4444-444444444442";
    /** Autre agent du Service du Budget que celui qui a analysé la demande. */
    protected static final String EXECUTANT = "44444444-4444-4444-4444-444444444443";
    protected static final long DEMANDE = 1_500_000L;

    @Autowired protected DemandeReallocationAdapter demandes;
    @Autowired protected AnalyseReallocationAdapter analyses;
    @Autowired protected DecisionReallocationAdapter decisions;
    @Autowired protected ActesReallocationAdapter actes;
    @Autowired protected ExecutionReallocationAdapter executions;
    @Autowired protected ConsultationReallocationAdapter consultation;
    @Autowired private MoteurExecution moteur;

    /** « Ranch de Ndokayo × achat des vaccins × carburant », 40 000 000 ouverts. */
    protected UUID carburant;
    /** « Achat des vaccins » du ranch de Faro, 10 000 000 ouverts. */
    protected UUID vaccinsFaro;
    protected UUID structureFaro;

    @BeforeEach
    void ouvrirLesLignes() {
        carburant = jeu.ligne(jeu.achatVaccins, jeu.ajouterNature("6053", "Carburant"), 40_000_000L);
        structureFaro = jeu.ajouterStructure("IT_FARO", "Ranch de Faro");
        vaccinsFaro = jeu.ligne(structureFaro, jeu.achatVaccins, jeu.produitsVeterinaires, 10_000_000L);
        ouvrir(carburant, 40_000_000L);
        ouvrir(vaccinsFaro, 10_000_000L);
    }

    /** Chacun a le pouvoir de sa fonction ; les deux agents du Service du Budget ont les mêmes. */
    @BeforeEach
    void donnerLesPouvoirs() {
        pouvoir(Permissions.DEMANDER_BUDGET_REALLOCATION, () -> directeur);
        pouvoir(Permissions.PROPOSER_BUDGET_REALLOCATION, () -> DAF);
        pouvoir(Permissions.DONNER_AVIS_BUDGET_REALLOCATION, () -> COMITE);
        pouvoir(Permissions.DECIDER_BUDGET_REALLOCATION, () -> DG);
        pouvoir(Permissions.PRENDRE_MESURE_CONSERVATOIRE_BUDGET, () -> DG);
        pouvoir(Permissions.ENREGISTRER_ACTE_BUDGET_REALLOCATION, () -> SECRETARIAT);
        for (Permissions duServiceDuBudget : List.of(Permissions.ANALYSER_BUDGET_REALLOCATION,
                Permissions.EXECUTER_BUDGET_REALLOCATION)) {
            when(utilsService.detientUnePermission(duServiceDuBudget))
                    .thenAnswer(i -> Set.of(AGENT_SB, EXECUTANT).contains(connecte()));
        }
    }

    /** Engage un crédit dans la transaction du test : le port, lui, ouvre la sienne et ne verrait pas ces lignes. */
    protected void engager(UUID ligne, long montant) {
        moteur.executer(DemandeOperation.engagement(new EngagementInput("BE-" + ligne,
                new PieceOrigine("BUDGET", "BE", "BE-IT"), null, null, List.of(new Imputation(ligne, montant)))))
                .exigerAcceptee();
    }

    protected static DemanderReallocationInput fiche(UUID source, UUID cible, long montant, DegreUrgence urgence) {
        return new DemanderReallocationInput(source, cible, montant, "Vaccins contre la fièvre aphteuse",
                "Le cheptel a augmenté de 400 têtes depuis le vote du budget.", urgence,
                "Campagne de vaccination complète.", "Une partie du troupeau resterait sans vaccin.",
                List.of(pdf("rapport-technique")));
    }

    /** Demande du directeur du ranch, soumise. */
    protected ReallocationDetailOutput demandee(UUID source, UUID cible, long montant, DegreUrgence urgence) {
        connecteEnUnite(directeur);
        return demandes.demander(fiche(source, cible, montant, urgence));
    }

    protected ReallocationDetailOutput demandee(long montant) {
        return demandee(carburant, vaccins, montant, DegreUrgence.NORMALE);
    }

    protected static List<ReponseAnalyse> toutSatisfait() {
        return avec(null, null);
    }

    /** Analyse où ce seul point n'est pas satisfait. */
    protected static List<ReponseAnalyse> avec(PointAnalyse nonSatisfait, String observation) {
        return Arrays.stream(PointAnalyse.values())
                .map(p -> new ReponseAnalyse(p, p != nonSatisfait, p == nonSatisfait ? observation : null)).toList();
    }

    protected ReallocationDetailOutput analysee(UUID id) {
        return analysee(id, toutSatisfait());
    }

    protected ReallocationDetailOutput analysee(UUID id, List<ReponseAnalyse> points) {
        connecte(AGENT_SB);
        return analyses.analyser(new AnalyserReallocationInput(id, "Le crédit de carburant suffit jusqu'en décembre.",
                points, pdf("note-technique")));
    }

    protected ReallocationDetailOutput proposee(UUID id) {
        connecte(DAF);
        return analyses.proposer(new TexteReallocationInput(id, "Avis favorable de la DAF."));
    }

    protected static DonnerAvisInput avisFavorable(UUID id) {
        return new DonnerAvisInput(id, LocalDate.of(2026, 11, 28), List.of("M. Bello, président", "Mme Ngo"),
                SensAvis.FAVORABLE, "Besoin avéré.", "Conforme à la procédure.", "Crédit disponible.",
                "Santé animale.", "Ressources propres.", pdf("proces-verbal"));
    }

    protected ReallocationDetailOutput avisDonne(UUID id) {
        connecte(COMITE);
        return decisions.donnerAvis(avisFavorable(id));
    }

    protected ReallocationDetailOutput decidee(UUID id, DecisionDg decision, String commentaire) {
        connecte(DG);
        return decisions.decider(new DeciderReallocationInput(id, decision, commentaire));
    }

    /** Mène la demande jusqu'au bureau du DG, par le comité si son niveau l'exige. */
    protected ReallocationDetailOutput aDecider(UUID id) {
        analysee(id);
        return proposee(id).reallocation().etat() == EtatReallocation.AU_COMITE ? avisDonne(id)
                : consultation.consulter(id);
    }

    protected ReallocationDetailOutput approuvee(UUID id) {
        aDecider(id);
        return decidee(id, DecisionDg.APPROUVER, null);
    }

    protected ReallocationDetailOutput executee(UUID id) {
        connecte(EXECUTANT);
        return executions.executer(id);
    }

    /** Demande menée jusqu'au bout : le crédit est déplacé. */
    protected ReallocationDetailOutput realisee(UUID source, UUID cible, long montant) {
        UUID id = demandee(source, cible, montant, DegreUrgence.NORMALE).reallocation().id();
        approuvee(id);
        return executee(id);
    }

    protected List<UUID> boite() {
        em.flush();
        em.clear();
        return consultation.aTraiter(PageRequest.of(0, 20)).content().stream().map(ReallocationOutput::id).toList();
    }

    /** Contenu d'un classeur, une ligne de texte par rang. */
    protected static List<String> rangs(FichierExport fichier) {
        try (var classeur = WorkbookFactory.create(new ByteArrayInputStream(fichier.contenu()))) {
            List<String> rangs = new ArrayList<>();
            classeur.getSheetAt(0).forEach(r -> {
                StringBuilder rang = new StringBuilder();
                r.forEach(c -> rang.append(c.getCellType() == CellType.NUMERIC
                        ? String.valueOf((long) c.getNumericCellValue()) : c.toString()).append(" | "));
                rangs.add(rang.toString());
            });
            return rangs;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

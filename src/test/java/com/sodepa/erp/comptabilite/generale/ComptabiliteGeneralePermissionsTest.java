package com.sodepa.erp.comptabilite.generale;

import com.sodepa.erp.comptabilite.generale.application.usecase.EcartConversionUseCase;
import com.sodepa.erp.comptabilite.generale.application.usecase.FecUseCase;
import com.sodepa.erp.comptabilite.generale.application.usecase.ReportingUseCase;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.BankAdapter;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.CompteAdapter;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.EcritureAdapter;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.ExerciceComptableService;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.ImmobilisationAdapter;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.JournalAdapter;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.RapprochementAdapter;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.TiersAdapter;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.ExerciceComptableRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Comptabilité générale (lot 3) : chaque route exige une permission, et le
 * service qu'elle appelle contrôle la même. Ce test couvre les méthodes qui
 * ne contrôlaient rien (listes de choix, consultation des écritures,
 * exercices, relevés, états financiers, réévaluation).
 * <p>
 * Les dépendances autres que {@link UtilsService} sont laissées à
 * {@code null} : un refus obtenu prouve que le contrôle passe avant tout
 * accès aux données (sinon l'appel échouerait sur un
 * {@code NullPointerException}).
 * </p>
 */
@ExtendWith(MockitoExtension.class)
class ComptabiliteGeneralePermissionsTest {

    @Mock private UtilsService utilsService;
    @Mock private ExerciceComptableRepository exerciceRepository;

    @InjectMocks private BankAdapter banques;
    @InjectMocks private CompteAdapter comptes;
    @InjectMocks private TiersAdapter tiers;
    @InjectMocks private JournalAdapter journaux;
    @InjectMocks private EcritureAdapter ecritures;
    @InjectMocks private ImmobilisationAdapter immobilisations;
    @InjectMocks private RapprochementAdapter rapprochement;
    @InjectMocks private ExerciceComptableService exercices;
    @InjectMocks private ReportingUseCase reporting;
    @InjectMocks private FecUseCase fec;
    @InjectMocks private EcartConversionUseCase ecartConversion;

    @Test
    @DisplayName("sans la permission de la route, chaque méthode refuse avant de toucher aux données")
    void chaqueMethodeRefuseSansSaPermission() {
        UUID id = UUID.randomUUID();
        LocalDate debut = LocalDate.of(2026, 1, 1);
        LocalDate fin = LocalDate.of(2026, 12, 31);
        Map<String, Cas> cas = new LinkedHashMap<>();
        cas.put("banque active", new Cas(() -> banques.getActiveBankById(id), Permissions.LIST_ALL_BANKS));
        cas.put("liste des banques", new Cas(() -> banques.listAllActiveBank(), Permissions.LIST_ALL_BANKS));
        cas.put("compte actif", new Cas(() -> comptes.getActiveCompteById(id), Permissions.LIST_ALL_COMPTE));
        cas.put("liste des comptes", new Cas(() -> comptes.listAllComptes(), Permissions.LIST_ALL_COMPTE));
        cas.put("tiers actif", new Cas(() -> tiers.getActiveTiersById(id), Permissions.LIST_ALL_TIERS));
        cas.put("liste des tiers", new Cas(() -> tiers.listAllActiveTiers(), Permissions.LIST_ALL_TIERS));
        cas.put("journal actif", new Cas(() -> journaux.getActiveJournalById(id), Permissions.LIST_ALL_JOURNAUX));
        cas.put("liste des journaux", new Cas(() -> journaux.listAllJournaux(), Permissions.LIST_ALL_JOURNAUX));
        cas.put("simulation de TVA", new Cas(() -> ecritures.simulerTva(null), Permissions.INIT_CREATE_ECRITURE));
        cas.put("soumission d'une écriture", new Cas(() -> ecritures.soumettrePourValidation(id), Permissions.INIT_CREATE_ECRITURE));
        cas.put("liste des écritures", new Cas(() -> ecritures.listerEcritures(), Permissions.VIEW_ECRITURE));
        cas.put("écriture", new Cas(() -> ecritures.getEcritureById(id), Permissions.VIEW_ECRITURE));
        cas.put("plan d'amortissement", new Cas(() -> immobilisations.getPlanAmortissement(id), Permissions.GET_FULL_IMMOBILISATION_INFO));
        cas.put("relevé manuel", new Cas(() -> rapprochement.saisirReleveManuel(null), Permissions.INIT_CREATE_RELEVE_BANCAIRE));
        cas.put("synchronisation", new Cas(() -> rapprochement.synchroniserReleveAutomatique(null), Permissions.INIT_CREATE_RELEVE_BANCAIRE));
        cas.put("rapprochement", new Cas(() -> rapprochement.effectuerRapprochementAutomatique(null), Permissions.INIT_UPDATE_RELEVE_BANCAIRE));
        cas.put("liste des relevés", new Cas(() -> rapprochement.getRelevesByPage(null), Permissions.LIST_RELEVE_BANCAIRE));
        cas.put("relevé", new Cas(() -> rapprochement.getReleveById(id), Permissions.LIST_RELEVE_BANCAIRE));
        cas.put("liste des exercices", new Cas(() -> exercices.listerExercices(), Permissions.VIEW_ECRITURE));
        cas.put("exercice", new Cas(() -> exercices.obtenirExerciceParAnnee(2026), Permissions.VIEW_ECRITURE));
        cas.put("ouverture d'un exercice", new Cas(() -> exercices.ouvrirExercice(2027, null, null), Permissions.MANAGE_EXERCICE_COMPTABLE));
        cas.put("périodes", new Cas(() -> exercices.listerPeriodesExercice(2026), Permissions.VIEW_ECRITURE));
        cas.put("statut d'une période", new Cas(() -> exercices.changerStatutPeriode("2026-01", "FERMEE"), Permissions.MANAGE_EXERCICE_COMPTABLE));
        cas.put("schémas d'écriture", new Cas(() -> exercices.listerSchemasEcritures(), Permissions.VIEW_ECRITURE));
        cas.put("création d'un schéma", new Cas(() -> exercices.creerSchemaEcriture(null), Permissions.MANAGE_SCHEMA_ECRITURE));
        cas.put("livre-journal", new Cas(() -> reporting.genererLivreJournal(debut, fin), Permissions.VIEW_ETATS_FINANCIERS));
        cas.put("grand livre", new Cas(() -> reporting.genererGrandLivre(debut, fin), Permissions.VIEW_ETATS_FINANCIERS));
        cas.put("balance", new Cas(() -> reporting.genererBalance(debut, fin), Permissions.VIEW_ETATS_FINANCIERS));
        cas.put("bilan", new Cas(() -> reporting.genererBilan(fin), Permissions.VIEW_ETATS_FINANCIERS));
        cas.put("compte de résultat", new Cas(() -> reporting.genererCompteResultat(2026), Permissions.VIEW_ETATS_FINANCIERS));
        cas.put("TFT", new Cas(() -> reporting.genererTft(2026), Permissions.VIEW_ETATS_FINANCIERS));
        cas.put("déclaration de TVA", new Cas(() -> reporting.genererDeclarationTva(2026, 1), Permissions.VIEW_ETATS_FINANCIERS));
        cas.put("FEC", new Cas(() -> fec.genererFec(2026), Permissions.VIEW_ETATS_FINANCIERS));
        cas.put("réévaluation des devises", new Cas(() -> ecartConversion.execute(null), Permissions.INIT_CREATE_FISCAL_YEAR_CLOSING));

        doThrow(new AccesRefuseException("refus")).when(utilsService).hasPermission(any());
        List<String> ecarts = new ArrayList<>();
        cas.forEach((nom, c) -> {
            clearInvocations(utilsService);
            Throwable refus = assertThrows(Throwable.class, c.appel(), nom);
            if (!(refus instanceof AccesRefuseException)) {
                ecarts.add(nom + " : " + refus.getClass().getSimpleName() + " au lieu d'un refus");
                return;
            }
            verify(utilsService).hasPermission(c.permission());
        });
        assertEquals(List.of(), ecarts);
        verifyNoInteractions(exerciceRepository);
    }

    @Test
    @DisplayName("au démarrage, l'exercice de l'année s'ouvre sans session ni habilitation")
    void ouvertureAuDemarrageSansControle() {
        exercices.ouvrirExerciceAuDemarrage(2026, null, null);

        verify(exerciceRepository).save(any());
        verifyNoInteractions(utilsService);
    }

    private record Cas(Executable appel, Permissions permission) {
    }
}

package com.sodepa.erp.budgetaire.parametre;

import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.parametre.application.TrancheAchat;
import com.sodepa.erp.budgetaire.parametre.application.inputs.AnnulerValeurInput;
import com.sodepa.erp.budgetaire.parametre.application.inputs.ProcedureAchatInput;
import com.sodepa.erp.budgetaire.parametre.application.inputs.ProgrammerValeurInput;
import com.sodepa.erp.budgetaire.parametre.application.outputs.EtatValeurParametre;
import com.sodepa.erp.budgetaire.parametre.application.outputs.FicheParametreOutput;
import com.sodepa.erp.budgetaire.parametre.application.outputs.ParametreOutput;
import com.sodepa.erp.budgetaire.parametre.application.outputs.TrancheAchatOutput;
import com.sodepa.erp.budgetaire.parametre.infrastructure.adapter.ParametreBudgetaireAdapter;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.CodeParametre;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.ValeurParametreEntity;
import com.sodepa.erp.budgetaire.parametre.infrastructure.event.DemandeParametreEvent;
import com.sodepa.erp.budgetaire.parametre.infrastructure.repo.ValeurParametreRepository;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.WorkflowService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Règles de US-BUD-112 : seuils et paramètres datés. */
@ExtendWith(MockitoExtension.class)
class ParametreBudgetaireAdapterTest {

    /** Lundi 30 novembre 2026, à Douala. */
    private static final Clock HORLOGE = Clock.fixed(Instant.parse("2026-11-30T09:00:00Z"), ZoneId.of("Africa/Douala"));
    private static final LocalDate AUJOURDHUI = LocalDate.of(2026, 11, 30);
    private static final LocalDate INITIALE = LocalDate.of(2026, 1, 1);
    private static final LocalDate PREMIER_MARS = LocalDate.of(2027, 3, 1);
    private static final String CHEF_BUDGET = "11111111-1111-1111-1111-111111111111";
    private static final String VALIDATEUR = "22222222-2222-2222-2222-222222222222";
    private static final String NOTE = "Note de service n° 012/DG du 15/11/2026";

    @Mock private ValeurParametreRepository valeurRepository;
    @Mock private MakerCheckerRequestJpaRepo demandeRepository;
    @Mock private WorkflowService workflowService;
    @Mock private UtilsService utilsService;
    @Mock private UserRepository utilisateurRepository;

    /** Contenu de la table, valeurs initiales du changelog 37.0. */
    private final List<ValeurParametreEntity> table = new ArrayList<>();
    private ParametreBudgetaireAdapter adapter;

    @BeforeEach
    void preparer() {
        adapter = new ParametreBudgetaireAdapter(valeurRepository,
                new CircuitReferentielBudgetaire(demandeRepository, workflowService, utilsService, utilisateurRepository, HORLOGE),
                utilsService, HORLOGE);
        semer(CodeParametre.ACHAT_TROIS_PRO_FORMA, "100000");
        semer(CodeParametre.ACHAT_BON_COMMANDE, "500000");
        semer(CodeParametre.ACHAT_LETTRE_COMMANDE, "15000000");
        semer(CodeParametre.ACHAT_MARCHE, "50000000");
        semer(CodeParametre.BON_COMMANDE_DELAI_EXECUTION, "3");
        semer(CodeParametre.BON_COMMANDE_DELAI_MISE_EN_DEMEURE, "15");
        semer(CodeParametre.CAISSE_B_PLAFOND_APPROVISIONNEMENT, "7500000");
        semer(CodeParametre.AVANCE_MISSION_TAUX, "65");
        semer(CodeParametre.REALLOCATION_SEUIL_SIMPLE, "5");
        semer(CodeParametre.ALERTE_CONSOMMATION_PREMIERE, "80");
        semer(CodeParametre.ALERTE_CONSOMMATION_SECONDE, "100");
        semer(CodeParametre.RAPPORT_MENSUEL_UNITES_JOUR, "5");
        semer(CodeParametre.RAPPORT_MENSUEL_SODEPA_JOUR, "10");
        semer(CodeParametre.ARCHIVAGE_SUPPORTS_COMMANDE, "10");
        lenient().when(valeurRepository.findByAnnuleeFalse())
                .thenAnswer(i -> table.stream().filter(v -> !v.isAnnulee()).toList());
        lenient().when(demandeRepository.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(anyString(), any(), any()))
                .thenReturn(List.of());
    }

    private ValeurParametreEntity semer(CodeParametre code, String valeur) {
        return ajouter(code, valeur, INITIALE);
    }

    private ValeurParametreEntity ajouter(CodeParametre code, String valeur, LocalDate dateEffet) {
        // Stockée en numeric(18,4), comme la relit la base.
        ValeurParametreEntity v = ValeurParametreEntity.builder().id(UUID.randomUUID()).code(code)
                .valeur(new BigDecimal(valeur).setScale(4)).dateEffet(dateEffet).acteReference("Valeur initiale")
                .annulee(false).creePar("SYSTEME").creeLe(HORLOGE.instant()).validePar("SYSTEME")
                .valideLe(HORLOGE.instant()).version(0L).build();
        table.add(v);
        return v;
    }

    private void connecte(String userId) {
        when(utilsService.getCurrentUserData()).thenReturn(new UserData(
                "u", "Utilisateur", userId, Set.of(), "u@sodepa.cm", Set.of(), "s", "jwt", "iam",
                Set.of(), false));
    }

    private static MakerCheckerRequestEntity demande(DemandeParametreEvent charge) {
        return MakerCheckerRequestEntity.builder()
                .id(UUID.randomUUID()).entityName(MakerCheckerEntityName.BUDGET_PARAMETRE)
                .entityPk(ParametreBudgetaireAdapter.identifiantPour(charge.code()).toString())
                .makerId(CHEF_BUDGET).status(MakerCheckerStatus.PENDING)
                .payload(charge.versCharge()).checkerOperationType(charge.operation().typeMakerChecker())
                .createdAt(HORLOGE.instant().minus(1, ChronoUnit.HOURS))
                .expiredAt(HORLOGE.instant().plus(10, ChronoUnit.DAYS)).build();
    }

    /** Valide la demande : la valeur enregistrée rejoint la table. */
    private ValeurParametreEntity valider(DemandeParametreEvent charge) {
        MakerCheckerRequestEntity d = demande(charge);
        when(demandeRepository.findById(d.getId())).thenReturn(Optional.of(d));
        connecte(VALIDATEUR);
        ArgumentCaptor<ValeurParametreEntity> enregistree = ArgumentCaptor.forClass(ValeurParametreEntity.class);
        when(valeurRepository.saveAndFlush(enregistree.capture())).thenAnswer(i -> i.getArgument(0));

        adapter.decider(new DeciderDemandeInput(d.getId(), MakerCheckerStatus.ACCEPTED, null));

        ValeurParametreEntity v = enregistree.getValue();
        if (!table.contains(v)) {
            table.add(v);
        }
        return v;
    }

    private static void assertCode(String code, ApiException e) {
        assertEquals(code, e.getCode());
    }

    private static BigDecimal fcfa(long montant) {
        return BigDecimal.valueOf(montant);
    }

    // ─── Scénario : valeurs initiales ───────────────────────────────────────

    @Test
    @DisplayName("Valeurs initiales : les cinq tranches d'achat et les paramètres de la spécification § 8")
    void trouveLesValeursInitiales() {
        List<TrancheAchatOutput> tranches = adapter.tranchesAchat(null);

        assertEquals(List.of(TrancheAchat.SANS_COMMANDE, TrancheAchat.TROIS_PRO_FORMA, TrancheAchat.BON_COMMANDE,
                TrancheAchat.LETTRE_COMMANDE, TrancheAchat.MARCHE), tranches.stream().map(TrancheAchatOutput::tranche).toList());
        assertEquals(List.of(fcfa(0), fcfa(100_000), fcfa(500_000), fcfa(15_000_000), fcfa(50_000_000)),
                tranches.stream().map(TrancheAchatOutput::montantMin).toList());
        assertEquals(java.util.Arrays.asList(fcfa(99_999), fcfa(499_999), fcfa(14_999_999), fcfa(49_999_999), null),
                tranches.stream().map(TrancheAchatOutput::montantMax).toList());

        List<ParametreOutput> parametres = adapter.lister(null);
        assertEquals(CodeParametre.values().length, parametres.size());
        assertEquals(fcfa(7_500_000), valeurDe(parametres, CodeParametre.CAISSE_B_PLAFOND_APPROVISIONNEMENT));
        assertEquals(new BigDecimal("65"), valeurDe(parametres, CodeParametre.AVANCE_MISSION_TAUX));
        assertEquals(new BigDecimal("5"), valeurDe(parametres, CodeParametre.REALLOCATION_SEUIL_SIMPLE));
        assertEquals(new BigDecimal("80"), valeurDe(parametres, CodeParametre.ALERTE_CONSOMMATION_PREMIERE));
        assertEquals(new BigDecimal("100"), valeurDe(parametres, CodeParametre.ALERTE_CONSOMMATION_SECONDE));
        assertEquals(AUJOURDHUI, parametres.get(0).date());
        verify(utilsService, org.mockito.Mockito.times(2)).hasPermission(Permissions.GET_BUDGET_PARAMETRE_INFO);
    }

    private static BigDecimal valeurDe(List<ParametreOutput> parametres, CodeParametre code) {
        return parametres.stream().filter(p -> p.code() == code).findFirst().orElseThrow().valeur();
    }

    // ─── Scénario : nouvelle valeur datée ───────────────────────────────────

    @Test
    @DisplayName("Bon de commande à 750 000 au 01/03/2027 : soumis au maker-checker, puis appliqué à sa date")
    void programmeLeSeuilDuBonDeCommande() {
        UUID demandeId = UUID.randomUUID();
        when(workflowService.submitChange(any(), anyString(), any(), any())).thenReturn(demandeId);

        SubmissionOutput accuse = adapter.initProgrammer(
                new ProgrammerValeurInput("achat_bon_commande", fcfa(750_000), PREMIER_MARS, "  " + NOTE + " "));

        verify(utilsService).hasPermission(Permissions.INIT_UPDATE_BUDGET_PARAMETRE);
        assertEquals(demandeId, accuse.requestId());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> charge = ArgumentCaptor.forClass(Map.class);
        verify(workflowService).submitChange(eq(MakerCheckerEntityName.BUDGET_PARAMETRE),
                eq(ParametreBudgetaireAdapter.identifiantPour(CodeParametre.ACHAT_BON_COMMANDE).toString()),
                charge.capture(), eq(MakerCheckerOperationType.UPDATE));
        assertEquals(Map.of("operation", "PROGRAMMER", "code", "ACHAT_BON_COMMANDE",
                "valeurId", accuse.entityId().toString(), "valeur", "750000", "dateEffet", "2027-03-01",
                "acteReference", NOTE), charge.getValue());
        // Rien n'est écrit avant validation.
        verify(valeurRepository, never()).saveAndFlush(any());

        ValeurParametreEntity enregistree = valider(DemandeParametreEvent.depuisCharge(charge.getValue()));

        assertEquals(accuse.entityId(), enregistree.getId());
        assertEquals(CHEF_BUDGET, enregistree.getCreePar());
        assertEquals(VALIDATEUR, enregistree.getValidePar());
        assertEquals(NOTE, enregistree.getActeReference());
        // Une dépense du 28/02/2027 applique encore 500 000 ; une du 01/03/2027, 750 000.
        assertEquals(0, fcfa(500_000).compareTo(adapter.valeur(CodeParametre.ACHAT_BON_COMMANDE, PREMIER_MARS.minusDays(1))));
        assertEquals(0, fcfa(750_000).compareTo(adapter.valeur(CodeParametre.ACHAT_BON_COMMANDE, PREMIER_MARS)));
        assertEquals(TrancheAchat.BON_COMMANDE, adapter.trancheAchat(fcfa(600_000), PREMIER_MARS.minusDays(1)));
        assertEquals(TrancheAchat.TROIS_PRO_FORMA, adapter.trancheAchat(fcfa(600_000), PREMIER_MARS));
    }

    @Test
    @DisplayName("Table partagée : la procédure d'un montant se lit dans la même table, à la date de l'opération")
    void determineLaProcedureDAchat() {
        ajouter(CodeParametre.ACHAT_BON_COMMANDE, "750000", PREMIER_MARS);

        assertEquals(TrancheAchat.SANS_COMMANDE, adapter.trancheAchat(fcfa(99_999), AUJOURDHUI));
        assertEquals(TrancheAchat.TROIS_PRO_FORMA, adapter.trancheAchat(fcfa(100_000), AUJOURDHUI));
        assertEquals(TrancheAchat.BON_COMMANDE, adapter.trancheAchat(fcfa(14_999_999), AUJOURDHUI));
        assertEquals(TrancheAchat.LETTRE_COMMANDE, adapter.trancheAchat(fcfa(15_000_000), AUJOURDHUI));
        assertEquals(TrancheAchat.MARCHE, adapter.trancheAchat(fcfa(50_000_000), AUJOURDHUI));

        var procedure = adapter.procedureAchat(new ProcedureAchatInput(fcfa(600_000), PREMIER_MARS));
        assertEquals(TrancheAchat.TROIS_PRO_FORMA, procedure.tranche().tranche());
        assertEquals(fcfa(749_999), procedure.tranche().montantMax());
    }

    // ─── Refus ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Une date d'effet passée ou du jour est refusée : une opération faite garde sa valeur")
    void refuseUneDateEffetNonFuture() {
        RequeteInvalideException e = assertThrows(RequeteInvalideException.class, () -> adapter.initProgrammer(
                new ProgrammerValeurInput("ACHAT_BON_COMMANDE", fcfa(750_000), AUJOURDHUI, NOTE)));

        assertCode("DATE_EFFET_PASSEE", e);
        verifyNoInteractions(workflowService);
    }

    @Test
    @DisplayName("Sans acte de référence, la demande est refusée")
    void exigeLActeDeReference() {
        RequeteInvalideException e = assertThrows(RequeteInvalideException.class, () -> adapter.initProgrammer(
                new ProgrammerValeurInput("ACHAT_BON_COMMANDE", fcfa(750_000), PREMIER_MARS, " ")));

        assertCode("ACTE_OBLIGATOIRE", e);
    }

    @Test
    @DisplayName("La valeur respecte l'unité : FCFA entiers, taux d'au plus 100 %, jour du mois jusqu'au 28")
    void controleLUnite() {
        assertCode("VALEUR_INVALIDE", assertThrows(RequeteInvalideException.class, () -> adapter.initProgrammer(
                new ProgrammerValeurInput("ACHAT_BON_COMMANDE", new BigDecimal("750000.50"), PREMIER_MARS, NOTE))));
        assertCode("VALEUR_INVALIDE", assertThrows(RequeteInvalideException.class, () -> adapter.initProgrammer(
                new ProgrammerValeurInput("AVANCE_MISSION_TAUX", new BigDecimal("120"), PREMIER_MARS, NOTE))));
        assertCode("VALEUR_INVALIDE", assertThrows(RequeteInvalideException.class, () -> adapter.initProgrammer(
                new ProgrammerValeurInput("RAPPORT_MENSUEL_SODEPA_JOUR", new BigDecimal("31"), PREMIER_MARS, NOTE))));
        verifyNoInteractions(workflowService);
    }

    @Test
    @DisplayName("Un seuil d'achat qui dépasserait le suivant est refusé")
    void refuseDesSeuilsIncoherents() {
        RequeteInvalideException e = assertThrows(RequeteInvalideException.class, () -> adapter.initProgrammer(
                new ProgrammerValeurInput("ACHAT_BON_COMMANDE", fcfa(15_000_000), PREMIER_MARS, NOTE)));

        assertCode("PARAMETRES_INCOHERENTS", e);
        assertTrue(e.getMessage().contains("01/03/2027"), e.getMessage());
        assertTrue(e.getMessage().contains("15 000 000 FCFA"), e.getMessage());
    }

    @Test
    @DisplayName("L'ordre est vérifié aussi aux dates d'effet déjà programmées après la nouvelle")
    void verifieLOrdreAuxDatesUlterieures() {
        // Le bon de commande descendra à 300 000 au 01/05/2027 : trois pro forma à
        // 400 000 au 01/03/2027 passerait ce jour-là, puis le dépasserait.
        ajouter(CodeParametre.ACHAT_BON_COMMANDE, "300000", LocalDate.of(2027, 5, 1));

        RequeteInvalideException e = assertThrows(RequeteInvalideException.class, () -> adapter.initProgrammer(
                new ProgrammerValeurInput("ACHAT_TROIS_PRO_FORMA", fcfa(400_000), PREMIER_MARS, NOTE)));

        assertCode("PARAMETRES_INCOHERENTS", e);
        assertTrue(e.getMessage().contains("01/05/2027"), e.getMessage());
    }

    @Test
    @DisplayName("Une valeur identique à celle en vigueur à cette date est refusée")
    void refuseUneValeurInchangee() {
        assertCode("AUCUNE_MODIFICATION", assertThrows(RequeteInvalideException.class, () -> adapter.initProgrammer(
                new ProgrammerValeurInput("ACHAT_BON_COMMANDE", fcfa(500_000), PREMIER_MARS, NOTE))));
    }

    @Test
    @DisplayName("Deux valeurs d'un paramètre ne prennent pas effet le même jour")
    void refuseUneDateDejaOccupee() {
        ajouter(CodeParametre.ACHAT_BON_COMMANDE, "750000", PREMIER_MARS);

        assertCode("VALEUR_DEJA_PROGRAMMEE", assertThrows(ConflitMetierException.class, () -> adapter.initProgrammer(
                new ProgrammerValeurInput("ACHAT_BON_COMMANDE", fcfa(800_000), PREMIER_MARS, NOTE))));
    }

    @Test
    @DisplayName("Un code inconnu rend 404")
    void refuseUnCodeInconnu() {
        assertThrows(RessourceIntrouvableException.class, () -> adapter.initProgrammer(
                new ProgrammerValeurInput("SEUIL_IMAGINAIRE", fcfa(1), PREMIER_MARS, NOTE)));
    }

    @Test
    @DisplayName("Une demande dont la date d'effet est atteinte au moment de valider est refusée")
    void refuseDAppliquerUneDateAtteinte() {
        DemandeParametreEvent charge = DemandeParametreEvent.programmation(CodeParametre.ACHAT_BON_COMMANDE,
                UUID.randomUUID(), fcfa(750_000), AUJOURDHUI, NOTE);
        MakerCheckerRequestEntity d = demande(charge);
        when(demandeRepository.findById(d.getId())).thenReturn(Optional.of(d));
        connecte(VALIDATEUR);

        ConflitMetierException e = assertThrows(ConflitMetierException.class, () -> adapter.decider(
                new DeciderDemandeInput(d.getId(), MakerCheckerStatus.ACCEPTED, null)));

        assertCode("DATE_EFFET_ATTEINTE", e);
        verify(valeurRepository, never()).saveAndFlush(any());
    }

    // ─── Noms des acteurs (#169) ────────────────────────────────────────────

    @Test
    @DisplayName("Historique : les auteurs et validateurs de toutes les valeurs sont nommés en une seule lecture")
    void nommeLesActeursDeLHistorique() {
        ValeurParametreEntity initiale = table.stream()
                .filter(v -> v.getCode() == CodeParametre.ACHAT_BON_COMMANDE).findFirst().orElseThrow();
        ValeurParametreEntity annulee = ajouter(CodeParametre.ACHAT_BON_COMMANDE, "750000", PREMIER_MARS);
        annulee.setCreePar(CHEF_BUDGET);
        annulee.setValidePar(VALIDATEUR);
        annulee.setAnnulee(true);
        annulee.setAnnuleePar(CHEF_BUDGET);
        when(valeurRepository.findByCodeOrderByDateEffetDescCreeLeDesc(CodeParametre.ACHAT_BON_COMMANDE))
                .thenReturn(List.of(annulee, initiale));
        when(utilisateurRepository.findAllById(Set.of(UUID.fromString(CHEF_BUDGET), UUID.fromString(VALIDATEUR))))
                .thenReturn(List.of(
                        UtilisateurEntity.builder().id(UUID.fromString(CHEF_BUDGET)).prenom("Awa").nom("Mbarga").build(),
                        UtilisateurEntity.builder().id(UUID.fromString(VALIDATEUR)).prenom("Paul").nom("Ndzana").build()));

        var valeurs = adapter.consulter("ACHAT_BON_COMMANDE").valeurs();

        assertEquals(CodeParametre.ACHAT_BON_COMMANDE.libelle(), valeurs.get(0).libelle());
        assertEquals(CodeParametre.ACHAT_BON_COMMANDE.unite(), valeurs.get(0).unite());
        assertEquals("Awa Mbarga", valeurs.get(0).creeParNom());
        assertEquals("Paul Ndzana", valeurs.get(0).valideParNom());
        assertEquals("Awa Mbarga", valeurs.get(0).annuleeParNom());
        assertEquals("SYSTEME", valeurs.get(1).creePar());
        assertNull(valeurs.get(1).creeParNom(), "une valeur initiale n'a pas d'auteur à nommer");
        assertNull(valeurs.get(1).annuleeParNom());
        verify(utilisateurRepository, times(1)).findAllById(any());
    }

    // ─── Annulation ─────────────────────────────────────────────────────────

    @Test
    @DisplayName("Une valeur programmée s'annule ; l'historique la garde, marquée annulée")
    void annuleUneValeurProgrammee() {
        ValeurParametreEntity programmee = ajouter(CodeParametre.ACHAT_BON_COMMANDE, "750000", PREMIER_MARS);
        when(valeurRepository.findById(programmee.getId())).thenReturn(Optional.of(programmee));
        when(workflowService.submitChange(any(), anyString(), any(), any())).thenReturn(UUID.randomUUID());

        SubmissionOutput accuse = adapter.initAnnuler(
                new AnnulerValeurInput("ACHAT_BON_COMMANDE", programmee.getId(), "Note de service retirée"));
        assertEquals(programmee.getId(), accuse.entityId());
        verify(workflowService).submitChange(any(), anyString(), any(), eq(MakerCheckerOperationType.DELETE));

        valider(DemandeParametreEvent.annulation(CodeParametre.ACHAT_BON_COMMANDE, programmee.getId(),
                "Note de service retirée"));

        assertTrue(programmee.isAnnulee());
        assertEquals(CHEF_BUDGET, programmee.getAnnuleePar());
        assertEquals(0, fcfa(500_000).compareTo(adapter.valeur(CodeParametre.ACHAT_BON_COMMANDE, PREMIER_MARS)));

        when(valeurRepository.findByCodeOrderByDateEffetDescCreeLeDesc(CodeParametre.ACHAT_BON_COMMANDE))
                .thenReturn(table.stream().filter(v -> v.getCode() == CodeParametre.ACHAT_BON_COMMANDE).toList());
        FicheParametreOutput fiche = adapter.consulter("ACHAT_BON_COMMANDE");
        assertEquals(List.of(EtatValeurParametre.EN_VIGUEUR, EtatValeurParametre.ANNULEE),
                fiche.valeurs().stream().map(v -> v.etat()).sorted().toList());
        assertNull(fiche.parametre().prochaineValeur());
    }

    @Test
    @DisplayName("Une valeur en vigueur ne s'annule plus")
    void refuseDAnnulerUneValeurEnVigueur() {
        ValeurParametreEntity initiale = table.stream()
                .filter(v -> v.getCode() == CodeParametre.ACHAT_BON_COMMANDE).findFirst().orElseThrow();
        when(valeurRepository.findById(initiale.getId())).thenReturn(Optional.of(initiale));

        assertCode("VALEUR_EN_VIGUEUR", assertThrows(ConflitMetierException.class, () -> adapter.initAnnuler(
                new AnnulerValeurInput("ACHAT_BON_COMMANDE", initiale.getId(), "Erreur"))));
        verifyNoInteractions(workflowService);
    }
}

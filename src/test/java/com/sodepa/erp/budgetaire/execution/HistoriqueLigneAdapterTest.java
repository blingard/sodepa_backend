package com.sodepa.erp.budgetaire.execution;

import com.sodepa.erp.budgetaire.commun.export.ExportTableaux;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.commun.export.TableauExport;
import com.sodepa.erp.budgetaire.execution.application.inputs.ExporterHistoriqueInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.HistoriqueLigneInput;
import com.sodepa.erp.budgetaire.execution.application.outputs.MouvementLigneOutput;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.HistoriqueLigneAdapter;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.MouvementBudgetaireEntity;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.OperationBudgetaireEntity;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeMouvement;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeOperation;
import com.sodepa.erp.budgetaire.execution.infrastructure.repo.MouvementBudgetaireRepository;
import com.sodepa.erp.budgetaire.execution.infrastructure.repo.OperationBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.application.outputs.LigneBudgetaireOutput;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("US-BUD-114 — historique d'une ligne (adaptateur)")
class HistoriqueLigneAdapterTest {

    private static final UUID LIGNE = UUID.fromString("0f000000-0000-0000-0000-00000000a114");
    private static final UUID AWA = UUID.fromString("0f000000-0000-0000-0000-0000000a0a0a");
    private static final Instant MAINTENANT = Instant.parse("2026-11-30T09:00:00Z");

    @Mock private MouvementBudgetaireRepository mouvementRepository;
    @Mock private OperationBudgetaireRepository operationRepository;
    @Mock private LigneBudgetaireAdapter lignes;
    @Mock private UserRepository utilisateurRepository;
    @Mock private ExportTableaux export;
    @Mock private UtilsService utilsService;

    private HistoriqueLigneAdapter adapter;

    @BeforeEach
    void creer() {
        adapter = new HistoriqueLigneAdapter(mouvementRepository, operationRepository, lignes, utilisateurRepository,
                export, utilsService, Clock.fixed(MAINTENANT, ZoneId.of("Africa/Douala")));
    }

    private static OperationBudgetaireEntity operation(long numero, TypeOperation type, String auteur, String motif) {
        return OperationBudgetaireEntity.builder().id(UUID.randomUUID()).numero(numero).type(type)
                .moduleOrigine("ACHATS").typePiece("BON_ENGAGEMENT").referencePiece("BE-" + numero)
                .motif(motif).dateOperation(LocalDate.of(2026, 11, 28)).auteur(auteur).enregistreLe(MAINTENANT)
                .build();
    }

    private static MouvementBudgetaireEntity mouvement(OperationBudgetaireEntity o, TypeMouvement type, long montant) {
        return MouvementBudgetaireEntity.builder().id(UUID.randomUUID()).operationId(o.getId()).rang(1).ligneId(LIGNE)
                .type(type).montant(montant).disponibleApres(1_000L).build();
    }

    @Test
    @DisplayName("Nom de l'auteur lu une fois pour la page ; auteur technique sans nom ; motif des seules corrections")
    void historique() {
        OperationBudgetaireEntity correction = operation(3, TypeOperation.CORRECTION, AWA.toString(), "Erreur de ligne");
        OperationBudgetaireEntity engagement = operation(2, TypeOperation.ENGAGEMENT, "systeme", "ignoré");
        MouvementBudgetaireEntity m1 = mouvement(correction, TypeMouvement.DESENGAGEMENT, -500L);
        MouvementBudgetaireEntity m2 = mouvement(engagement, TypeMouvement.ENGAGEMENT, 500L);
        when(mouvementRepository.historique(eq(LIGNE), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(m1, m2), PageRequest.of(0, 20), 2));
        when(operationRepository.findAllById(anyIterable())).thenReturn(List.of(engagement, correction));
        when(utilisateurRepository.findAllById(Set.of(AWA))).thenReturn(List.of(
                UtilisateurEntity.builder().id(AWA).prenom("Awa").nom("Bello").build()));

        List<MouvementLigneOutput> page = adapter.historique(new HistoriqueLigneInput(LIGNE, PageRequest.of(0, 20)))
                .content();

        verify(utilsService).hasPermission(Permissions.GET_BUDGET_LIGNE_INFO);
        verify(lignes).consulter(LIGNE);
        assertThat(page).extracting(MouvementLigneOutput::id).containsExactly(m1.getId(), m2.getId());
        assertThat(page.get(0).numeroOperation()).isEqualTo(3);
        assertThat(page.get(0).auteurNom()).isEqualTo("Awa Bello");
        assertThat(page.get(0).motif()).isEqualTo("Erreur de ligne");
        assertThat(page.get(1).auteurId()).isEqualTo("systeme");
        assertThat(page.get(1).auteurNom()).isNull();
        assertThat(page.get(1).motif()).isNull();
        assertThat(page.get(1).pieceReference()).isEqualTo("BE-2");
    }

    @Test
    @DisplayName("Page de plus de 100 lignes ramenée à 100")
    void taillePlafonnee() {
        when(mouvementRepository.historique(eq(LIGNE), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 100), 0));

        adapter.historique(new HistoriqueLigneInput(LIGNE, PageRequest.of(0, 5_000)));

        verify(mouvementRepository).historique(LIGNE, PageRequest.of(0, 100));
    }

    @Test
    @DisplayName("Export sans format : 400 FORMAT_OBLIGATOIRE, sans rien lire")
    void formatObligatoire() {
        assertThatThrownBy(() -> adapter.exporterHistorique(new ExporterHistoriqueInput(LIGNE, null)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCode()).isEqualTo("FORMAT_OBLIGATOIRE"));
        verifyNoInteractions(mouvementRepository, export);
    }

    @Test
    @DisplayName("Export de plus de 20 000 mouvements : 400 HISTORIQUE_TROP_VOLUMINEUX, sans le produire")
    void tropVolumineux() {
        when(mouvementRepository.countByLigneId(LIGNE)).thenReturn(20_001L);

        assertThatThrownBy(() -> adapter.exporterHistorique(new ExporterHistoriqueInput(LIGNE, FormatExport.XLSX)))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getCode()).isEqualTo("HISTORIQUE_TROP_VOLUMINEUX"));
        verify(mouvementRepository, never()).historique(any(), any());
        verifyNoInteractions(export);
    }

    @Test
    @DisplayName("Nom du fichier sans espace ni accent, type MIME du format")
    void nomDuFichier() {
        LigneBudgetaireOutput ligne = mock(LigneBudgetaireOutput.class);
        when(ligne.elementCode()).thenReturn("P01-A01 é");
        when(ligne.natureCode()).thenReturn("6043");
        when(ligne.exerciceAnnee()).thenReturn(2027);
        lenient().when(ligne.creditInitial()).thenReturn(0L);
        when(lignes.consulter(LIGNE)).thenReturn(ligne);
        when(mouvementRepository.historique(eq(LIGNE), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));
        when(utilsService.getCurrentUserData()).thenReturn(new UserData("awa.bello", "", AWA.toString(), Set.of(),
                "awa@sodepa.cm", Set.of(), "session", "jwt", "iam", Set.of(), false));
        when(export.produire(any(TableauExport.class), eq(FormatExport.PDF))).thenReturn(new byte[]{1});

        FichierExport fichier = adapter.exporterHistorique(new ExporterHistoriqueInput(LIGNE, FormatExport.PDF));

        assertThat(fichier.nomFichier()).isEqualTo("historique-P01-A01__-6043-2027.pdf");
        assertThat(fichier.typeMime()).isEqualTo("application/pdf");
    }
}

package com.sodepa.erp.tresorerie.caisses;

import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.tresorerie.caisses.application.outputs.CaisseOutput;
import com.sodepa.erp.tresorerie.caisses.application.usecase.CaisseService;
import com.sodepa.erp.tresorerie.caisses.infrastructure.entities.CaisseEntity;
import com.sodepa.erp.tresorerie.caisses.infrastructure.entities.TypeCaisse;
import com.sodepa.erp.tresorerie.caisses.infrastructure.repo.CaisseRepository;
import com.sodepa.erp.tresorerie.caisses.presentation.requests.CaisseRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CaisseServiceTest {

    @Mock
    private CaisseRepository caisseRepository;

    @InjectMocks
    private CaisseService service;

    private static CaisseRequest requeteValide(String code, BigDecimal fonds, BigDecimal plafond) {
        return new CaisseRequest(
                code,
                "Caisse B — Abattoir Yaoundé",
                TypeCaisse.CAISSE_B_MENUES_DEPENSES,
                "aiy",
                "Abattoir Industriel de Yaoundé",
                "5712",
                "xaf",
                fonds,
                plafond,
                BigDecimal.valueOf(100_000),
                BigDecimal.valueOf(1_500_000),
                "Mme Ateba Solange",
                "SOD-2020-088",
                "M. Etoa Jean-Pierre",
                "SOD-2022-103",
                null,
                true
        );
    }

    @Test
    void creer_normaliseChampsEtCalculeTauxUtilisation() {
        CaisseRequest req = requeteValide(" cai-aiy-b ", BigDecimal.valueOf(1_000_000), BigDecimal.valueOf(7_500_000));
        when(caisseRepository.existsByCodeIgnoreCase("CAI-AIY-B")).thenReturn(false);
        when(caisseRepository.save(any(CaisseEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        CaisseOutput out = service.creer(req);

        assertThat(out.code()).isEqualTo("CAI-AIY-B");
        assertThat(out.uniteOrganisationnelleCode()).isEqualTo("AIY");
        assertThat(out.devise()).isEqualTo("XAF");
        assertThat(out.tauxUtilisationPlafond()).isEqualByComparingTo("20.00");
        assertThat(out.alerteDepassementPlafond()).isFalse();
    }

    @Test
    void creer_rejetteDoublonDeCode() {
        CaisseRequest req = requeteValide("CAI-DG-B", BigDecimal.valueOf(500_000), BigDecimal.valueOf(5_000_000));
        when(caisseRepository.existsByCodeIgnoreCase("CAI-DG-B")).thenReturn(true);

        assertThatThrownBy(() -> service.creer(req))
                .isInstanceOf(ConflitMetierException.class)
                .hasMessageContaining("CAI-DG-B");
    }

    @Test
    void creer_rejetteFondsSuperieurAuPlafond() {
        CaisseRequest req = requeteValide("CAI-TEST", BigDecimal.valueOf(8_000_000), BigDecimal.valueOf(7_500_000));
        when(caisseRepository.existsByCodeIgnoreCase("CAI-TEST")).thenReturn(false);

        assertThatThrownBy(() -> service.creer(req))
                .isInstanceOf(RequeteInvalideException.class)
                .hasMessageContaining("plafond");
    }

    @Test
    void modifier_metAJourFicheEtDetecteAlertePlafond() {
        UUID id = UUID.randomUUID();
        CaisseEntity existant = CaisseEntity.builder()
                .id(id)
                .code("CAI-AIY-A")
                .libelle("Ancien libellé")
                .typeCaisse(TypeCaisse.CAISSE_A_RECETTES)
                .uniteOrganisationnelleCode("AIY")
                .compteComptableCode("5712")
                .devise("XAF")
                .fondsDeCaisseFcfa(BigDecimal.ZERO)
                .plafondEncaisseFcfa(BigDecimal.valueOf(7_500_000))
                .plafondDepenseUnitaireFcfa(BigDecimal.ZERO)
                .soldeActuelFcfa(BigDecimal.ZERO)
                .caissierTitulaireNom("Titulaire")
                .actif(true)
                .build();

        CaisseRequest req = new CaisseRequest(
                "CAI-AIY-A", "Caisse A Recettes AIY", TypeCaisse.CAISSE_A_RECETTES,
                "AIY", "Abattoir Yaoundé", "5712", "XAF",
                BigDecimal.ZERO, BigDecimal.valueOf(7_500_000), BigDecimal.ZERO,
                BigDecimal.valueOf(8_000_000),
                "Mme Ateba", "SOD-01", "M. Etoa", "SOD-02", null, true
        );

        when(caisseRepository.findById(id)).thenReturn(Optional.of(existant));
        when(caisseRepository.existsByCodeIgnoreCaseAndIdNot("CAI-AIY-A", id)).thenReturn(false);
        when(caisseRepository.save(any(CaisseEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        CaisseOutput out = service.modifier(id, req);

        assertThat(out.alerteDepassementPlafond()).isTrue();
        assertThat(out.tauxUtilisationPlafond()).isGreaterThan(BigDecimal.valueOf(100));
    }

    @Test
    void basculerActif_rejetteIdInconnu() {
        UUID id = UUID.randomUUID();
        when(caisseRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.basculerActif(id, false))
                .isInstanceOf(RessourceIntrouvableException.class);
    }

    @Test
    void lister_normaliseUniteVideEnChaineVide() {
        when(caisseRepository.findAllFiltered("", TypeCaisse.CAISSE_A_RECETTES, true)).thenReturn(List.of());

        List<CaisseOutput> result = service.lister("  ", TypeCaisse.CAISSE_A_RECETTES, true);

        assertThat(result).isEmpty();
        verify(caisseRepository).findAllFiltered("", TypeCaisse.CAISSE_A_RECETTES, true);
    }
}

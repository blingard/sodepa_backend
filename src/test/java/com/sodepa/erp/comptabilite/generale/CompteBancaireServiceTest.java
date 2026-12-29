package com.sodepa.erp.comptabilite.generale;

import com.sodepa.erp.comptabilite.generale.application.outputs.CompteBancaireOutput;
import com.sodepa.erp.comptabilite.generale.application.usecase.CompteBancaireService;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.BanqueEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.CompteBancaireEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.BanqueRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.CompteBancaireRepository;
import com.sodepa.erp.comptabilite.generale.presentation.requests.CompteBancaireRequest;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CompteBancaireServiceTest {

    @Mock
    private CompteBancaireRepository compteBancaireRepository;

    @Mock
    private BanqueRepository banqueRepository;

    @InjectMocks
    private CompteBancaireService service;

    private UUID banqueId;
    private BanqueEntity banque;

    @BeforeEach
    void setUp() {
        banqueId = UUID.randomUUID();
        banque = BanqueEntity.builder()
                .id(banqueId)
                .code("AFB")
                .nom("Afriland First Bank")
                .compteComptableCode("521")
                .logo("")
                .status(true)
                .build();
    }

    @Test
    void creer_enregistreCompteBancaireAvecNormalisation() {
        CompteBancaireRequest req = new CompteBancaireRequest(
                " 10005-00001-01234567890-45 ",
                "CM21 10005 00001 01234567890 45",
                "CM2110005000010123456789045",
                "Yaoundé Hippodrome",
                "SODEPA — Direction Générale",
                "DG + DAF (signature conjointe)",
                " dg ",
                "5211",
                " ",
                "Chéquier CHQ-2026-01 (0001001-0001100)",
                null
        );

        when(banqueRepository.findById(banqueId)).thenReturn(Optional.of(banque));
        when(compteBancaireRepository.existsByNumeroCompteIgnoreCase("10005-00001-01234567890-45")).thenReturn(false);
        when(compteBancaireRepository.save(any(CompteBancaireEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        CompteBancaireOutput out = service.creer(banqueId, req);

        assertThat(out.banqueId()).isEqualTo(banqueId);
        assertThat(out.banqueCode()).isEqualTo("AFB");
        assertThat(out.numeroCompte()).isEqualTo("10005-00001-01234567890-45");
        assertThat(out.uniteOrganisationnelleCode()).isEqualTo("DG");
        assertThat(out.devise()).isEqualTo("XAF");
        assertThat(out.actif()).isTrue();
    }

    @Test
    void creer_rejetteNumeroCompteEnDoublon() {
        CompteBancaireRequest req = new CompteBancaireRequest(
                "10005-00001-01234567890-45", null, null, "Yaoundé", "SODEPA", null, "DG", "5211", "XAF", null, true);

        when(banqueRepository.findById(banqueId)).thenReturn(Optional.of(banque));
        when(compteBancaireRepository.existsByNumeroCompteIgnoreCase("10005-00001-01234567890-45")).thenReturn(true);

        assertThatThrownBy(() -> service.creer(banqueId, req))
                .isInstanceOf(ConflitMetierException.class)
                .hasMessageContaining("10005-00001-01234567890-45");
    }

    @Test
    void creer_rejetteBanqueInconnue() {
        CompteBancaireRequest req = new CompteBancaireRequest(
                "10005-00001", null, null, "Yaoundé", "SODEPA", null, "DG", "5211", "XAF", null, true);

        when(banqueRepository.findById(banqueId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.creer(banqueId, req))
                .isInstanceOf(RessourceIntrouvableException.class);
    }

    @Test
    void modifier_metAJourCompteExistant() {
        UUID compteId = UUID.randomUUID();
        CompteBancaireEntity existant = CompteBancaireEntity.builder()
                .id(compteId)
                .banque(banque)
                .numeroCompte("OLD-001")
                .agence("Ancienne agence")
                .titulaire("SODEPA")
                .compteComptableCode("5211")
                .devise("XAF")
                .actif(true)
                .build();

        CompteBancaireRequest req = new CompteBancaireRequest(
                "NEW-002", "RIB-NEW", null, "Yaoundé Centre", "SODEPA — AIY", "DG + DAF", "aiy", "5212", "XAF", "CHQ-02", false);

        when(compteBancaireRepository.findById(compteId)).thenReturn(Optional.of(existant));
        when(compteBancaireRepository.existsByNumeroCompteIgnoreCaseAndIdNot("NEW-002", compteId)).thenReturn(false);
        when(compteBancaireRepository.save(any(CompteBancaireEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        CompteBancaireOutput out = service.modifier(compteId, req);

        assertThat(out.numeroCompte()).isEqualTo("NEW-002");
        assertThat(out.agence()).isEqualTo("Yaoundé Centre");
        assertThat(out.uniteOrganisationnelleCode()).isEqualTo("AIY");
        assertThat(out.actif()).isFalse();
    }

    @Test
    void listerTous_normaliseFiltreUniteVideEnChaineVide() {
        when(compteBancaireRepository.findAllFiltered("", true)).thenReturn(List.of());

        List<CompteBancaireOutput> result = service.listerTous("   ", true);

        assertThat(result).isEmpty();
        verify(compteBancaireRepository).findAllFiltered("", true);
    }
}

package com.sodepa.erp.comptabilite.generale;

import com.sodepa.erp.comptabilite.generale.infrastructure.entities.BanqueEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.JournalEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.BanqueRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.CompteRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.JournalRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.TiersRepository;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.support.PostgresIntegrationTest;
import com.sodepa.erp.utils.CodeJournal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * La recherche des listes de la comptabilité se fait en base : par code, par
 * libellé (sans casse ni accents) ou par identifiant exact.
 */
class RechercheListesIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private BanqueRepository banques;

    @Autowired
    private JournalRepository journaux;

    @Autowired
    private TiersRepository tiers;

    @Autowired
    private CompteRepository comptes;

    private static String motif(String terme) {
        return "%" + CleMetier.normaliser(terme) + "%";
    }

    @Test
    @DisplayName("une banque se trouve par son code, une partie de son nom ou son identifiant")
    void banque() {
        UUID id = UUID.randomUUID();
        banques.saveAndFlush(BanqueEntity.builder().id(id).code("BQ-2026-0042")
                .nom("Société Générale Cameroun").compteComptableCode("521100").logo("").status(true).build());
        banques.saveAndFlush(BanqueEntity.builder().id(UUID.randomUUID()).code("BQ-2026-0043")
                .nom("Afriland First Bank").compteComptableCode("521200").logo("").status(true).build());
        PageRequest page = PageRequest.of(0, 20);

        assertThat(banques.rechercher(motif("bq-2026-0042"), "bq-2026-0042", page).getContent())
                .extracting(BanqueEntity::getId).containsExactly(id);
        assertThat(banques.rechercher(motif("GENERALE"), "GENERALE", page).getContent())
                .extracting(BanqueEntity::getId).containsExactly(id);
        assertThat(banques.rechercher(motif(id.toString()), id.toString(), page).getContent())
                .extracting(BanqueEntity::getId).containsExactly(id);
        assertThat(banques.rechercher(motif("ecobank"), "ecobank", page).getTotalElements()).isZero();
    }

    @Test
    @DisplayName("un journal se trouve par son code, stocké en énumération, ou son intitulé")
    void journal() {
        JournalEntity achats = journaux.saveAndFlush(JournalEntity.builder().id(UUID.randomUUID())
                .code(CodeJournal.HA).intitule("Journal des achats").typeJournal("ACHAT").actif(true).build());
        PageRequest page = PageRequest.of(0, 20);

        assertThat(journaux.rechercher(motif("ha"), "ha", page).getContent())
                .extracting(JournalEntity::getId).contains(achats.getId());
        assertThat(journaux.rechercher(motif("achats"), "achats", page).getContent())
                .extracting(JournalEntity::getId).containsExactly(achats.getId());
    }

    @Test
    @DisplayName("tiers et comptes acceptent la même recherche")
    void tiersEtComptes() {
        PageRequest page = PageRequest.of(0, 20);
        assertThat(tiers.rechercher(motif("introuvable"), "introuvable", page).getTotalElements()).isZero();
        assertThat(comptes.rechercher(motif("introuvable"), "introuvable", page).getTotalElements()).isZero();
    }
}

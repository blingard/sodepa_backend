package com.sodepa.erp.comptabilite;

import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.CompteSeeder;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.CompteEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.CompteRepository;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.support.PostgresIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@Import(CompteSeeder.class)
@DisplayName("Chargement du plan comptable SYSCOHADA")
class CompteSeederIntegrationTest extends PostgresIntegrationTest {

    private static final int COMPTES_DU_PLAN = 450;

    @Autowired
    private CompteSeeder seeder;
    @Autowired
    private CompteRepository comptes;
    @Autowired
    private MakerCheckerRequestJpaRepo demandes;

    @BeforeEach
    void vider() {
        comptes.deleteAllInBatch();
    }

    @Test
    @DisplayName("le plan entier est enregistré, chaque compte sous son parent, sans demande à valider")
    void chargeLePlan() {
        long demandesAvant = demandes.count();

        seeder.run();
        comptes.flush();

        assertThat(comptes.count()).isEqualTo(COMPTES_DU_PLAN);
        assertThat(demandes.count()).isEqualTo(demandesAvant);
        Set<String> codes = comptes.findAll().stream().map(CompteEntity::getCode).collect(Collectors.toSet());
        assertThat(comptes.findAll())
                .filteredOn(c -> c.getNiveau() > 1)
                .allMatch(c -> codes.contains(c.getParentCode()));
    }

    @Test
    @DisplayName("des comptes isolés créés par d'autres modules sont gardés et n'empêchent pas le chargement")
    void completeAutourDesComptesIsoles() {
        comptes.saveAndFlush(compte("681300", "Dotations aux amortissements", 3));
        comptes.saveAndFlush(compte("10", "Capital déjà saisi", 2));

        seeder.run();
        comptes.flush();

        assertThat(comptes.count()).isEqualTo(COMPTES_DU_PLAN + 1L);
        assertThat(comptes.findByCode("10").orElseThrow().getIntitule()).isEqualTo("Capital déjà saisi");
    }

    @Test
    @DisplayName("un plan déjà chargé n'est pas complété au démarrage suivant")
    void neRechargePas() {
        comptes.saveAndFlush(compte("1", "Classe 1", 1));

        seeder.run();

        assertThat(comptes.count()).isEqualTo(1);
    }

    private static CompteEntity compte(String code, String intitule, int niveau) {
        return CompteEntity.builder().id(UUID.randomUUID()).code(code).intitule(intitule).niveau(niveau)
                .isAuxiliaire(false).build();
    }
}

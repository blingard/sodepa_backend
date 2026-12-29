package com.sodepa.erp.tresorerie.caisses.infrastructure.seeder;

import com.sodepa.erp.tresorerie.caisses.infrastructure.entities.CaisseEntity;
import com.sodepa.erp.tresorerie.caisses.infrastructure.entities.TypeCaisse;
import com.sodepa.erp.tresorerie.caisses.infrastructure.repo.CaisseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Peuplement idempotent du référentiel des caisses SODEPA (M37) :
 * Caisse Centrale du Siège, Caisses A (Recettes) et Caisses B (Menues dépenses) par unité.
 */
@Component
@Order(55)
@RequiredArgsConstructor
@Slf4j
public class CaisseReferentielSeeder implements ApplicationRunner {

    private final CaisseRepository caisseRepository;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<CaisseEntity> caissesRef = List.of(
                CaisseEntity.builder()
                        .id(UUID.randomUUID())
                        .code("CAI-DG-CENTRALE")
                        .libelle("Caisse Centrale — Siège Direction Générale")
                        .typeCaisse(TypeCaisse.CAISSE_CENTRALE)
                        .uniteOrganisationnelleCode("DG")
                        .uniteOrganisationnelleNom("Direction Générale — Yaoundé")
                        .compteComptableCode("5711")
                        .devise("XAF")
                        .fondsDeCaisseFcfa(BigDecimal.valueOf(2_500_000))
                        .plafondEncaisseFcfa(BigDecimal.valueOf(7_500_000))
                        .plafondDepenseUnitaireFcfa(BigDecimal.valueOf(100_000))
                        .soldeActuelFcfa(BigDecimal.valueOf(2_500_000))
                        .caissierTitulaireNom("Mme Ngo Bissek Clarisse")
                        .caissierTitulaireMatricule("SOD-2019-014")
                        .caissierSuppleantNom("M. Mbarga Paul")
                        .caissierSuppleantMatricule("SOD-2021-042")
                        .actif(true)
                        .build(),
                CaisseEntity.builder()
                        .id(UUID.randomUUID())
                        .code("CAI-DG-B")
                        .libelle("Caisse B Menues Dépenses — Siège")
                        .typeCaisse(TypeCaisse.CAISSE_B_MENUES_DEPENSES)
                        .uniteOrganisationnelleCode("DG")
                        .uniteOrganisationnelleNom("Direction Générale — Yaoundé")
                        .compteComptableCode("5711")
                        .devise("XAF")
                        .fondsDeCaisseFcfa(BigDecimal.valueOf(1_500_000))
                        .plafondEncaisseFcfa(BigDecimal.valueOf(5_000_000))
                        .plafondDepenseUnitaireFcfa(BigDecimal.valueOf(100_000))
                        .soldeActuelFcfa(BigDecimal.valueOf(1_250_000))
                        .caissierTitulaireNom("M. Mbarga Paul")
                        .caissierTitulaireMatricule("SOD-2021-042")
                        .caissierSuppleantNom("Mme Ngo Bissek Clarisse")
                        .caissierSuppleantMatricule("SOD-2019-014")
                        .actif(true)
                        .build(),
                CaisseEntity.builder()
                        .id(UUID.randomUUID())
                        .code("CAI-AIY-A")
                        .libelle("Caisse A Recettes — Abattoir Industriel de Yaoundé")
                        .typeCaisse(TypeCaisse.CAISSE_A_RECETTES)
                        .uniteOrganisationnelleCode("AIY")
                        .uniteOrganisationnelleNom("Abattoir Industriel de Yaoundé (Etoudi)")
                        .compteComptableCode("5712")
                        .devise("XAF")
                        .fondsDeCaisseFcfa(BigDecimal.ZERO)
                        .plafondEncaisseFcfa(BigDecimal.valueOf(7_500_000))
                        .plafondDepenseUnitaireFcfa(BigDecimal.ZERO)
                        .soldeActuelFcfa(BigDecimal.valueOf(3_450_000))
                        .caissierTitulaireNom("Mme Ateba Solange")
                        .caissierTitulaireMatricule("SOD-2020-088")
                        .caissierSuppleantNom("M. Etoa Jean-Pierre")
                        .caissierSuppleantMatricule("SOD-2022-103")
                        .actif(true)
                        .build(),
                CaisseEntity.builder()
                        .id(UUID.randomUUID())
                        .code("CAI-AIY-B")
                        .libelle("Caisse B Menues Dépenses — Abattoir de Yaoundé")
                        .typeCaisse(TypeCaisse.CAISSE_B_MENUES_DEPENSES)
                        .uniteOrganisationnelleCode("AIY")
                        .uniteOrganisationnelleNom("Abattoir Industriel de Yaoundé (Etoudi)")
                        .compteComptableCode("5712")
                        .devise("XAF")
                        .fondsDeCaisseFcfa(BigDecimal.valueOf(1_000_000))
                        .plafondEncaisseFcfa(BigDecimal.valueOf(3_000_000))
                        .plafondDepenseUnitaireFcfa(BigDecimal.valueOf(100_000))
                        .soldeActuelFcfa(BigDecimal.valueOf(875_000))
                        .caissierTitulaireNom("M. Etoa Jean-Pierre")
                        .caissierTitulaireMatricule("SOD-2022-103")
                        .caissierSuppleantNom("Mme Ateba Solange")
                        .caissierSuppleantMatricule("SOD-2020-088")
                        .actif(true)
                        .build(),
                CaisseEntity.builder()
                        .id(UUID.randomUUID())
                        .code("CAI-AID-A")
                        .libelle("Caisse A Recettes — Abattoir Industriel de Douala")
                        .typeCaisse(TypeCaisse.CAISSE_A_RECETTES)
                        .uniteOrganisationnelleCode("AID")
                        .uniteOrganisationnelleNom("Abattoir Industriel de Douala (Bonendale)")
                        .compteComptableCode("5713")
                        .devise("XAF")
                        .fondsDeCaisseFcfa(BigDecimal.ZERO)
                        .plafondEncaisseFcfa(BigDecimal.valueOf(7_500_000))
                        .plafondDepenseUnitaireFcfa(BigDecimal.ZERO)
                        .soldeActuelFcfa(BigDecimal.valueOf(4_120_000))
                        .caissierTitulaireNom("M. Moukouri Samuel")
                        .caissierTitulaireMatricule("SOD-2018-054")
                        .caissierSuppleantNom("Mme Ewane Mireille")
                        .caissierSuppleantMatricule("SOD-2023-019")
                        .actif(true)
                        .build(),
                CaisseEntity.builder()
                        .id(UUID.randomUUID())
                        .code("CAI-AID-B")
                        .libelle("Caisse B Menues Dépenses — Abattoir de Douala")
                        .typeCaisse(TypeCaisse.CAISSE_B_MENUES_DEPENSES)
                        .uniteOrganisationnelleCode("AID")
                        .uniteOrganisationnelleNom("Abattoir Industriel de Douala (Bonendale)")
                        .compteComptableCode("5713")
                        .devise("XAF")
                        .fondsDeCaisseFcfa(BigDecimal.valueOf(1_000_000))
                        .plafondEncaisseFcfa(BigDecimal.valueOf(3_000_000))
                        .plafondDepenseUnitaireFcfa(BigDecimal.valueOf(100_000))
                        .soldeActuelFcfa(BigDecimal.valueOf(920_000))
                        .caissierTitulaireNom("Mme Ewane Mireille")
                        .caissierTitulaireMatricule("SOD-2023-019")
                        .caissierSuppleantNom("M. Moukouri Samuel")
                        .caissierSuppleantMatricule("SOD-2018-054")
                        .actif(true)
                        .build(),
                CaisseEntity.builder()
                        .id(UUID.randomUUID())
                        .code("CAI-AING-A")
                        .libelle("Caisse A Recettes — Abattoir de Ngaoundéré")
                        .typeCaisse(TypeCaisse.CAISSE_A_RECETTES)
                        .uniteOrganisationnelleCode("AING")
                        .uniteOrganisationnelleNom("Abattoir Industriel de Ngaoundéré")
                        .compteComptableCode("5714")
                        .devise("XAF")
                        .fondsDeCaisseFcfa(BigDecimal.ZERO)
                        .plafondEncaisseFcfa(BigDecimal.valueOf(5_000_000))
                        .plafondDepenseUnitaireFcfa(BigDecimal.ZERO)
                        .soldeActuelFcfa(BigDecimal.valueOf(1_850_000))
                        .caissierTitulaireNom("M. Hamadou Bello")
                        .caissierTitulaireMatricule("SOD-2020-112")
                        .caissierSuppleantNom("Mme Aïssatou Bouba")
                        .caissierSuppleantMatricule("SOD-2022-144")
                        .actif(true)
                        .build(),
                CaisseEntity.builder()
                        .id(UUID.randomUUID())
                        .code("CAI-RFD-B")
                        .libelle("Caisse B Menues Dépenses — Ranch de Dumbo")
                        .typeCaisse(TypeCaisse.CAISSE_B_MENUES_DEPENSES)
                        .uniteOrganisationnelleCode("RFD")
                        .uniteOrganisationnelleNom("Ranch de Dumbo")
                        .compteComptableCode("5715")
                        .devise("XAF")
                        .fondsDeCaisseFcfa(BigDecimal.valueOf(750_000))
                        .plafondEncaisseFcfa(BigDecimal.valueOf(2_500_000))
                        .plafondDepenseUnitaireFcfa(BigDecimal.valueOf(100_000))
                        .soldeActuelFcfa(BigDecimal.valueOf(610_000))
                        .caissierTitulaireNom("M. Ndi Joseph")
                        .caissierTitulaireMatricule("SOD-2019-077")
                        .caissierSuppleantNom("M. Tanyi Roland")
                        .caissierSuppleantMatricule("SOD-2021-131")
                        .actif(true)
                        .build()
        );

        int creees = 0;
        for (CaisseEntity caisse : caissesRef) {
            if (!caisseRepository.existsByCodeIgnoreCase(caisse.getCode())) {
                caisseRepository.save(caisse);
                creees++;
            }
        }
        if (creees > 0) {
            log.info("M37 — {} fiches de caisse SODEPA initialisées (Types A, B et Centrale).", creees);
        }
    }
}

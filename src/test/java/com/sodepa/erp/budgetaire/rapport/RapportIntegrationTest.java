package com.sodepa.erp.budgetaire.rapport;

import com.sodepa.erp.budgetaire.alerte.infrastructure.entities.AlerteEntity;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.ecart.application.inputs.ExpliquerEcartInput;
import com.sodepa.erp.budgetaire.ecart.infrastructure.adapter.EcartAdapter;
import com.sodepa.erp.budgetaire.rapport.application.ContenuRapport;
import com.sodepa.erp.budgetaire.rapport.application.inputs.ExporterRapportInput;
import com.sodepa.erp.budgetaire.rapport.application.inputs.GenererRapportsInput;
import com.sodepa.erp.budgetaire.rapport.application.inputs.ListerRapportsInput;
import com.sodepa.erp.budgetaire.rapport.application.outputs.RapportDetailOutput;
import com.sodepa.erp.budgetaire.rapport.application.outputs.RapportOutput;
import com.sodepa.erp.budgetaire.rapport.infrastructure.adapter.GenerationRapports;
import com.sodepa.erp.budgetaire.rapport.infrastructure.adapter.RapportAdapter;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.EtatRapport;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.TypeRapport;
import com.sodepa.erp.budgetaire.rapport.infrastructure.repo.RapportRepository;
import com.sodepa.erp.budgetaire.reallocation.application.DegreUrgence;
import com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.NiveauReallocation;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.ReallocationEntity;
import com.sodepa.erp.budgetaire.recette.AvecBudgetEnCours;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/** Rapports mensuels d'octobre 2026, vus du 30 novembre : leurs échéances sont passées. */
@DisplayName("US-BUD-404 et 405 — Rapports mensuels des unités et de la SODEPA")
class RapportIntegrationTest extends AvecBudgetEnCours {

    @Autowired private GenerationRapports generation;
    @Autowired private RapportAdapter rapports;
    @Autowired private RapportRepository rapportRepository;
    @Autowired private EcartAdapter ecarts;

    private UUID vaccinsFaro;

    @BeforeEach
    void consommer() {
        vaccinsFaro = ligne(structureFaro, jeu.achatVaccins, jeu.produitsVeterinaires, 6_000_000L);
        engager("BE-V", vaccins2026, 4_000_000L, LocalDate.of(2026, 9, 10));
        liquider("LIQ-V", "BE-V", vaccins2026, 1_500_000L, OCTOBRE);
        payer("PAI-V", "BE-V", vaccins2026, 1_000_000L, OCTOBRE);
        engager("BE-S", suivi2026, 2_000_000L, OCTOBRE);
        engager("BE-F", vaccinsFaro, 5_000_000L, OCTOBRE);
        encaisser("Q-1", 4_500_000L, OCTOBRE);
        connecte(CHEF_BUDGET);
        pouvoir(Permissions.ETABLIR_BUDGET_RAPPORT, () -> connecte());
    }

    private UUID rapport(TypeRapport type, UUID structure) {
        return rapportRepository.trouver(type, exercice2026, 10, structure).orElseThrow().getId();
    }

    private static List<RapportOutput> contenu(PageRecord<RapportOutput> page) {
        return List.copyOf(page.content());
    }

    private PageRecord<RapportOutput> lister() {
        return rapports.listerRapports(new ListerRapportsInput(null, 2026, null, null, PageRequest.of(0, 20)));
    }

    @Test
    @DisplayName("Génération : un rapport par unité et celui de la SODEPA, une seule fois ; chacun est prévenu")
    void generation() {
        assertThat(generation.genererLaPeriodeEcoulee()).as("Ndokayo, Faro, SODEPA").isEqualTo(3);
        assertThat(generation.genererLaPeriodeEcoulee()).isZero();

        assertThat(contenu(lister())).extracting(RapportOutput::type, RapportOutput::echeance, RapportOutput::enRetard)
                .containsExactlyInAnyOrder(
                        tuple(TypeRapport.MENSUEL_UNITE, LocalDate.of(2026, 11, 5), true),
                        tuple(TypeRapport.MENSUEL_UNITE, LocalDate.of(2026, 11, 5), true),
                        tuple(TypeRapport.MENSUEL_SODEPA, LocalDate.of(2026, 11, 10), true));
        for (String compte : List.of(directeur, csafc)) {
            assertThat(messagesPour(compte)).singleElement().satisfies(m -> assertThat(m.message())
                    .contains("Ranch de Ndokayo", "05/11/2026"));
        }
        assertThat(messagesPour(chefBudget)).as("un pour les unités, un pour la SODEPA").hasSize(2);
    }

    @Test
    @DisplayName("Contenu d'une unité : montants et nombres du mois, cumul, taux, recettes, écart sans explication")
    void contenuUnite() {
        generation.genererLaPeriodeEcoulee();
        ContenuRapport c = rapports.consulterRapport(rapport(TypeRapport.MENSUEL_UNITE, jeu.structureNdokayo)).contenu();

        assertThat(c.depenses()).satisfies(d -> {
            assertThat(d.credit()).isEqualTo(14_400_000L);
            assertThat(d.engagePeriode()).isEqualTo(2_000_000L);
            assertThat(d.engage()).isEqualTo(6_000_000L);
            assertThat(d.liquidePeriode()).isEqualTo(1_500_000L);
            assertThat(d.paye()).isEqualTo(1_000_000L);
            assertThat(d.disponible()).isEqualTo(8_400_000L);
            assertThat(d.tauxEngagement()).isEqualByComparingTo("41.67");
            assertThat(d.tauxExecution()).isEqualByComparingTo("10.42");
        });
        assertThat(c.nombres()).isEqualTo(new ContenuRapport.NombresExecution(1, 2, 1, 1, 1, 1));
        assertThat(c.recettes().cumul()).isEqualTo(4_500_000L);
        assertThat(c.recettes().taux()).isEqualByComparingTo("3.75");
        assertThat(c.lignes()).hasSize(3);
        assertThat(c.ecarts()).singleElement().satisfies(e -> {
            assertThat(e.ligneId()).isEqualTo(vaccins2026);
            assertThat(e.cause()).isNull();
        });
        assertThat(c.ecartsSansExplication()).isEqualTo(1);
        assertThat(c.structures()).as("réservé au rapport de la SODEPA").isEmpty();
    }

    @Test
    @DisplayName("Rappel : au CSAFC tant qu'un écart n'est pas expliqué, sinon au directeur ; jamais deux fois")
    void rappel() {
        generation.genererLaPeriodeEcoulee();
        assertThat(generation.rappeler()).isEqualTo(3);

        assertThat(messagesPour(csafc)).hasSize(2).last()
                .satisfies(m -> assertThat(m.message()).contains("1 écart(s)", "05/11/2026"));
        assertThat(messagesPour(directeur)).hasSize(1);
        assertThat(messagesPour(chefBudget)).as("celui de la SODEPA").hasSize(3);
        assertThat(generation.rappeler()).isZero();
    }

    @Test
    @DisplayName("Écarts expliqués : le rappel va à l'ordonnateur, qui n'a plus qu'à remettre")
    void rappelALOrdonnateur() {
        ecarts.expliquer(new ExpliquerEcartInput(2026, 10, vaccins2026, "Marché en cours d'attribution.", List.of()));
        generation.genererLaPeriodeEcoulee();
        generation.rappeler();

        assertThat(messagesPour(csafc)).hasSize(1);
        assertThat(messagesPour(directeur)).hasSize(2).last()
                .satisfies(m -> assertThat(m.message()).contains("n'est pas remis"));
    }

    @Test
    @DisplayName("Remis : la Direction Générale est prévenue et le contenu est figé")
    void remise() {
        String dg = jeu.titulaire(jeu.ajouterPoste("POSTE_DG", jeu.ndokayo), "Denis", "Dg");
        generation.genererLaPeriodeEcoulee();
        UUID id = rapport(TypeRapport.MENSUEL_UNITE, jeu.structureNdokayo);
        connecteEnUnite(directeur);

        RapportDetailOutput remis = rapports.remettreRapport(id);

        assertThat(remis.rapport().etat()).isEqualTo(EtatRapport.REMIS);
        assertThat(remis.rapport().remisLe()).isEqualTo(MAINTENANT);
        assertThat(remis.rapport().enRetard()).isFalse();
        assertThat(messagesPour(dg)).hasSize(1);
        engager("BE-TARDIF", vaccins2026, 3_000_000L, OCTOBRE);
        em.flush();
        em.clear();
        assertThat(rapports.consulterRapport(id).contenu()).usingRecursiveComparison()
                .withComparatorForType(BigDecimal::compareTo, BigDecimal.class).isEqualTo(remis.contenu());
        assertThatThrownBy(() -> rapports.remettreRapport(id)).satisfies(refus("RAPPORT_REMIS"));
    }

    @Test
    @DisplayName("SODEPA : la somme des unités, réallocations et alertes du mois, unité sans explication signalée")
    void consolide() {
        UUID operation = (UUID) em.getEntityManager().createQuery("select o.id from OperationBudgetaireEntity o"
                + " where o.cleIdempotence = 'BE-F'").getSingleResult();
        em.persist(ReallocationEntity.builder().id(UUID.randomUUID()).numero("REA-2026-1").exerciceId(exercice2026)
                .ligneSourceId(vaccins2026).ligneCibleId(vaccinsFaro).structureSourceId(jeu.structureNdokayo)
                .structureCibleId(structureFaro).montant(500_000L).objet("Vaccins de Faro").justification("Besoin")
                .urgence(DegreUrgence.NORMALE).impact("Vaccination").risques("Aucun").demandeur(CHEF_BUDGET)
                .demandeLe(MAINTENANT).niveau(NiveauReallocation.NIVEAU_1).seuil(new BigDecimal("5")).dejaRealloue(0L)
                .criteres("").etat(EtatReallocation.EXECUTEE).cycle(1).operationId(operation).executeePar(CHEF_BUDGET)
                .executeeLe(Instant.parse("2026-10-20T09:00:00Z")).build());
        em.persist(AlerteEntity.builder().id(UUID.randomUUID()).ligneId(vaccinsFaro).seuil(80).taux(83)
                .signaleeLe(Instant.parse("2026-10-15T09:00:00Z")).build());
        em.persist(AlerteEntity.builder().id(UUID.randomUUID()).ligneId(vaccins2026).seuil(80).taux(81)
                .signaleeLe(Instant.parse("2026-11-01T09:00:00Z")).build());
        generation.genererLaPeriodeEcoulee();

        ContenuRapport c = rapports.consulterRapport(rapport(TypeRapport.MENSUEL_SODEPA, null)).contenu();

        assertThat(c.structures()).hasSize(2);
        assertThat(c.depenses().engage()).isEqualTo(11_000_000L)
                .isEqualTo(c.structures().stream().mapToLong(s -> s.depenses().engage()).sum());
        assertThat(c.structures()).filteredOn(s -> s.structureId().equals(jeu.structureNdokayo)).singleElement()
                .satisfies(s -> {
                    assertThat(s.ecartsSansExplication()).isEqualTo(1);
                    assertThat(s.etatRapport()).isEqualTo(EtatRapport.GENERE);
                });
        assertThat(c.reallocations()).singleElement().satisfies(r -> assertThat(r.montant()).isEqualTo(500_000L));
        assertThat(c.alertes()).as("celle de novembre est du mois suivant").singleElement()
                .satisfies(a -> assertThat(a.taux()).isEqualTo(83));
    }

    @Test
    @DisplayName("Export Excel, une feuille par partie, et PDF")
    void exports() throws Exception {
        generation.genererLaPeriodeEcoulee();
        FichierExport excel = rapports.exporterRapport(new ExporterRapportInput(rapport(TypeRapport.MENSUEL_SODEPA, null),
                FormatExport.XLSX));

        try (XSSFWorkbook classeur = new XSSFWorkbook(new ByteArrayInputStream(excel.contenu()))) {
            assertThat(classeur.getNumberOfSheets()).isEqualTo(7);
            StringBuilder texte = new StringBuilder();
            classeur.getSheetAt(2).forEach(l -> l.forEach(c -> texte.append(c).append(' ')));
            assertThat(texte).contains("Explication non fournie");
        }
        assertThat(rapports.exporterRapport(new ExporterRapportInput(rapport(TypeRapport.MENSUEL_UNITE, structureFaro),
                FormatExport.PDF)).contenu()).startsWith("%PDF".getBytes());
    }

    @Test
    @DisplayName("L'unité ne voit que ses rapports, n'établit pas celui de la SODEPA et attend la fin du mois")
    void perimetreEtPeriode() {
        generation.genererLaPeriodeEcoulee();
        connecteEnUnite(csafc);

        assertThat(contenu(lister())).extracting(RapportOutput::structureId).containsExactly(jeu.structureNdokayo);
        assertThatThrownBy(() -> rapports.consulterRapport(rapport(TypeRapport.MENSUEL_SODEPA, null)))
                .isInstanceOf(AccesRefuseException.class);
        assertThatThrownBy(() -> rapports.genererRapports(new GenererRapportsInput(TypeRapport.MENSUEL_SODEPA, 2026, 9)))
                .isInstanceOf(AccesRefuseException.class);
        assertThat(rapports.genererRapports(new GenererRapportsInput(TypeRapport.MENSUEL_UNITE, 2026, 9)).crees())
                .as("la sienne seulement").isEqualTo(1);
        assertThatThrownBy(() -> rapports.genererRapports(new GenererRapportsInput(TypeRapport.MENSUEL_UNITE, 2026, 11)))
                .satisfies(refus("PERIODE_EN_COURS"));
        assertThatThrownBy(() -> rapports.genererRapports(new GenererRapportsInput(TypeRapport.TRIMESTRIEL, 2026, 5)))
                .satisfies(refus("PERIODE_OBLIGATOIRE"));
    }
}

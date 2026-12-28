package com.sodepa.erp.budgetaire.reallocation;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.depense.application.outputs.PieceOutput;
import com.sodepa.erp.budgetaire.etat.application.inputs.ExporterListeInput;
import com.sodepa.erp.budgetaire.etat.infrastructure.adapter.EtatsDepensesAdapter;
import com.sodepa.erp.budgetaire.execution.application.inputs.HistoriqueLigneInput;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.HistoriqueLigneAdapter;
import com.sodepa.erp.budgetaire.reallocation.application.DegreUrgence;
import com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ExporterEtatInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ExporterTableauInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ListerLignesVersionInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ListerReallocationsInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.PieceReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.EtatReallocationsOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.EtatReallocationsOutput.Synthese;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.LigneVersionOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationOutput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.TableauRectifieOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.VersionsBudgetAdapter;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("Exécution, versions rectifiées et suivi des réallocations (US-BUD-307, 308)")
class ExecutionReallocationIntegrationTest extends AvecReallocations {

    @Autowired private VersionsBudgetAdapter versions;
    @Autowired private EtatsDepensesAdapter etats;
    @Autowired private HistoriqueLigneAdapter historiques;

    @Nested
    @DisplayName("US-BUD-307 — exécuter")
    class Executer {

        @Test
        @DisplayName("−1 500 000 et +1 500 000 : une version rectifiée, l'initiale intacte")
        void deplaceLeCredit() {
            ReallocationDetailOutput d = realisee(carburant, vaccins, DEMANDE);

            assertThat(d.reallocation().etat()).isEqualTo(EtatReallocation.EXECUTEE);
            assertThat(situation(carburant).creditOuvert()).isEqualTo(38_500_000L);
            assertThat(situation(vaccins).creditOuvert()).isEqualTo(11_500_000L);
            assertThat(d.execution().versionRang()).isEqualTo(1);
            assertThat(d.recevabilite()).as("la question ne se pose plus").isNull();
            assertThat(messagesPour(directeur)).last()
                    .satisfies(m -> assertThat(m.titre()).isEqualTo("Réallocation exécutée"));

            assertThat(versions.listerVersions(2027)).satisfiesExactly(
                    v -> {
                        assertThat(v.rang()).isEqualTo(1);
                        assertThat(v.enVigueur()).isTrue();
                        assertThat(v.reallocationNumero()).isEqualTo(d.reallocation().numero());
                    },
                    v -> {
                        assertThat(v.rang()).isZero();
                        assertThat(v.enVigueur()).isFalse();
                    });
            assertThat(credits(0, false)).containsEntry(carburant, 40_000_000L).containsEntry(vaccins, 10_000_000L)
                    .containsEntry(suivi, 2_500_000L);
            assertThat(credits(1, true)).containsOnly(Map.entry(carburant, 38_500_000L), Map.entry(vaccins, 11_500_000L));
            assertThatThrownBy(() -> credits(2, false)).isInstanceOf(RessourceIntrouvableException.class);
        }

        private Map<UUID, Long> credits(int rang, boolean modifiees) {
            return versions.listerLignesVersion(new ListerLignesVersionInput(2027, rang, modifiees, PageRequest.of(0, 50)))
                    .content().stream().collect(Collectors.toMap(LigneVersionOutput::ligneId, LigneVersionOutput::credit));
        }

        @Test
        @DisplayName("Chaque réallocation fait sa version ; une ancienne garde ses montants")
        void versionsSuccessives() {
            realisee(carburant, vaccins, DEMANDE);
            realisee(carburant, suivi, 400_000L);

            assertThat(credits(1, true)).containsOnlyKeys(carburant, vaccins).containsEntry(carburant, 38_500_000L);
            assertThat(credits(2, true)).containsOnlyKeys(carburant, vaccins, suivi).containsEntry(carburant, 38_100_000L);
            List<String> rangs = rangs(versions.exporterLignesVersion(new ExporterListeInput<>(
                    new ListerLignesVersionInput(2027, 2, true, null), FormatExport.XLSX)));
            assertThat(rangs).anyMatch(r -> r.contains("Lignes modifiées"))
                    .anyMatch(r -> r.contains("38100000") && r.contains("-1900000"));
        }

        @Test
        @DisplayName("Le tableau type de la procédure porte ses neuf colonnes et les montants du jour de l'exécution")
        void tableauType() {
            ReallocationDetailOutput d = realisee(carburant, vaccins, DEMANDE);
            realisee(carburant, suivi, 400_000L);

            TableauRectifieOutput t = consultation.consulter(d.reallocation().id()).execution().tableau();
            assertThat(t.montantInitial()).isEqualTo(40_000_000L);
            assertThat(t.consomme()).isZero();
            assertThat(t.disponible()).isEqualTo(40_000_000L);
            assertThat(t.montantTransfere()).isEqualTo(DEMANDE);
            assertThat(t.creditInitial()).isEqualTo(10_000_000L);
            assertThat(t.nouveauCredit()).isEqualTo(11_500_000L);
            List<String> rangs = rangs(consultation.exporterTableau(
                    new ExporterTableauInput(d.reallocation().id(), FormatExport.XLSX)));
            assertThat(rangs).anyMatch(r -> r.contains("Ligne source | Libellé | Montant initial")
                    && r.contains("Montant consommé") && r.contains("Crédit disponible") && r.contains("Montant à transférer")
                    && r.contains("Ligne bénéficiaire") && r.contains("Crédit initial") && r.contains("Nouveau crédit"));
        }

        @Test
        @DisplayName("Avant l'exécution, il n'y a pas de tableau rectifié")
        void pasDeTableau() {
            UUID id = demandee(DEMANDE).reallocation().id();
            assertThatThrownBy(() -> consultation.exporterTableau(new ExporterTableauInput(id, FormatExport.PDF)))
                    .satisfies(refus("REALLOCATION_NON_EXECUTEE"));
        }

        @Test
        @DisplayName("Un crédit reçu peut être engagé ; l'historique de la ligne dit d'où il vient")
        void creditUtilisable() {
            ReallocationDetailOutput d = realisee(carburant, vaccins, DEMANDE);
            engager(vaccins, 11_200_000L);

            assertThat(situation(vaccins).disponible()).isEqualTo(300_000L);
            connecte(CHEF_BUDGET);
            assertThat(historiques.historique(new HistoriqueLigneInput(vaccins, PageRequest.of(0, 10))).content())
                    .anySatisfy(m -> assertThat(m.toString()).contains("REALLOCATION", d.reallocation().numero()));
        }
    }

    @Nested
    @DisplayName("US-BUD-308 — suivre")
    class Suivre {

        @Test
        @DisplayName("L'état consolidé donne nombre et montant par niveau et par état")
        void etatConsolide() {
            realisee(carburant, vaccins, 500_000L);
            demandee(carburant, vaccins, 600_000L, DegreUrgence.NORMALE);
            demandee(carburant, vaccins, 700_000L, DegreUrgence.NORMALE);
            demandee(carburant, vaccins, 9_000_000L, DegreUrgence.NORMALE);
            connecte(DG);

            EtatReallocationsOutput etat = consultation.etatConsolide(2027);

            assertThat(etat.nombre()).isEqualTo(4);
            assertThat(etat.montant()).isEqualTo(10_800_000L);
            assertThat(etat.parNiveauEtEtat())
                    .extracting(Synthese::niveau, Synthese::etat, Synthese::nombre, Synthese::montant)
                    .containsExactly(tuple(1, EtatReallocation.SOUMISE, 2L, 1_300_000L),
                            tuple(1, EtatReallocation.EXECUTEE, 1L, 500_000L),
                            tuple(2, EtatReallocation.SOUMISE, 1L, 9_000_000L));
            assertThat(rangs(consultation.exporterEtat(new ExporterEtatInput(2027, FormatExport.XLSX))))
                    .anyMatch(r -> r.contains("4 demande(s)")).anyMatch(r -> r.contains("9000000"));
        }

        @Test
        @DisplayName("Une ligne modifiée plus de trois fois est signalée")
        void repetitions() {
            for (int i = 0; i < 3; i++) {
                realisee(carburant, vaccins, 100_000L);
            }
            connecte(DG);
            assertThat(consultation.etatConsolide(2027).lignesModifiees()).as("trois fois, pas encore").isEmpty();

            realisee(carburant, suivi, 100_000L);

            connecte(DG);
            assertThat(consultation.etatConsolide(2027).lignesModifiees()).singleElement().satisfies(l -> {
                assertThat(l.ligneId()).isEqualTo(carburant);
                assertThat(l.nombre()).isEqualTo(4);
                assertThat(l.cede()).isEqualTo(400_000L);
                assertThat(l.recu()).isZero();
            });
        }

        @Test
        @DisplayName("Le dossier complet reste consultable : pièces, note, avis, décision, historique")
        void dossierComplet() {
            ReallocationDetailOutput d = realisee(carburant, vaccins, 3_000_000L);
            connecteEnUnite(directeur);

            ReallocationDetailOutput relu = consultation.consulter(d.reallocation().id());

            assertThat(relu.pieces()).extracting(PieceOutput::type)
                    .containsExactlyInAnyOrder("JUSTIFICATIF", "NOTE_TECHNIQUE", "AVIS_COMITE", "DECISION");
            assertThat(relu.note()).isNotNull();
            assertThat(relu.avis()).isNotNull();
            assertThat(relu.historique()).hasSize(6);
            assertThatThrownBy(() -> consultation.telechargerPiece(new PieceReallocationInput(d.reallocation().id(),
                    UUID.randomUUID()))).isInstanceOf(RessourceIntrouvableException.class);
        }

        @Test
        @DisplayName("Les filtres et le périmètre s'appliquent à la liste et à son export")
        void listeEtExport() {
            String deNdokayo = demandee(DEMANDE).reallocation().numero();
            UUID suiviFaro = jeu.ligne(structureFaro, jeu.suiviSanitaire, jeu.produitsVeterinaires, 1_000_000L);
            connecte(CHEF_BUDGET);
            String deFaro = demandes.demander(fiche(vaccinsFaro, suiviFaro, 900_000, DegreUrgence.NORMALE))
                    .reallocation().numero();

            assertThat(numeros(null, null, null)).containsExactlyInAnyOrder(deNdokayo, deFaro);
            assertThat(numeros(2, null, null)).containsExactly(deFaro);
            assertThat(numeros(null, structureFaro, null)).containsExactly(deFaro);
            assertThat(numeros(null, null, deNdokayo.toLowerCase(Locale.ROOT))).containsExactly(deNdokayo);
            assertThatThrownBy(() -> numeros(4, null, null)).satisfies(refus("NIVEAU_INVALIDE"));
            connecteEnUnite(directeur);
            assertThat(numeros(null, null, null)).containsExactly(deNdokayo);
            assertThat(consultation.etatConsolide(2027).nombre()).isEqualTo(1);
            assertThat(rangs(etats.exporterReallocations(new ExporterListeInput<>(new ListerReallocationsInput(
                    jeu.exercice2027, null, 1, EtatReallocation.SOUMISE, null, null), FormatExport.XLSX))))
                    .anyMatch(r -> r.contains(deNdokayo)).noneMatch(r -> r.contains(deFaro))
                    .anyMatch(r -> r.contains("Limité aux structures du périmètre"));
        }

        private List<String> numeros(Integer niveau, UUID structure, String texte) {
            return consultation.lister(new ListerReallocationsInput(jeu.exercice2027, structure, niveau, null, texte,
                    PageRequest.of(0, 20))).content().stream().map(ReallocationOutput::numero).toList();
        }

        @Test
        @DisplayName("Une demande hors de son périmètre ne se consulte pas")
        void horsPerimetre() {
            UUID id = demandee(DEMANDE).reallocation().id();
            UUID poste = jeu.ajouterPoste("IT_POSTE_FARO", jeu.ajouterUnite("IT-AILLEURS", "Abattoir", "IT-AILLEURS"));
            connecteEnUnite(jeu.titulaire(poste, "Ali", "Ailleurs"));
            assertThatThrownBy(() -> consultation.consulter(id)).isInstanceOf(AccesRefuseException.class);
            assertThat(boite()).isEmpty();
        }
    }
}

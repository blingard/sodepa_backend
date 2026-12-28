package com.sodepa.erp.budgetaire.recette;

import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.recette.application.inputs.AnnulerEncaissementInput;
import com.sodepa.erp.budgetaire.recette.application.inputs.ConstaterEncaissementInput;
import com.sodepa.erp.budgetaire.recette.application.inputs.ImputerEncaissementInput;
import com.sodepa.erp.budgetaire.recette.application.inputs.ListerEncaissementsInput;
import com.sodepa.erp.budgetaire.recette.application.outputs.EncaissementOutput;
import com.sodepa.erp.budgetaire.recette.infrastructure.entities.EtatEncaissement;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("US-BUD-401 — Imputer les encaissements sur les lignes de produits")
class EncaissementIntegrationTest extends AvecBudgetEnCours {

    @Autowired private LigneBudgetaireAdapter lignes;

    @Test
    @DisplayName("4 500 000 sur 120 000 000 prévus : réalisé mis à jour, taux de 3,75 %")
    void realisation() {
        EncaissementOutput e = encaisser("Q-1", 4_500_000L, OCTOBRE);

        assertThat(e.etat()).isEqualTo(EtatEncaissement.IMPUTE);
        assertThat(e.ligneId()).isEqualTo(ventes2026);
        assertThat(e.dateEncaissement()).isEqualTo(OCTOBRE);
        assertThat(realise(ventes2026)).isEqualTo(4_500_000L);
        assertThat(lignes.consulter(ventes2026)).satisfies(l -> {
            assertThat(l.realise()).isEqualTo(4_500_000L);
            assertThat(l.tauxRealisation()).isEqualByComparingTo("3.75");
            assertThat(l.auDelaDesPrevisions()).isFalse();
        });
    }

    @Test
    @DisplayName("Au-delà de la prévision : la recette passe, l'écart est signalé (RG-BUD-026)")
    void auDelaDesPrevisions() {
        encaisser("Q-1", 119_000_000L, OCTOBRE);
        assertThat(encaisser("Q-2", 3_000_000L, OCTOBRE)).satisfies(e -> {
            assertThat(e.etat()).isEqualTo(EtatEncaissement.IMPUTE);
            assertThat(e.auDelaDesPrevisions()).isTrue();
        });
        assertThat(realise(ventes2026)).isEqualTo(122_000_000L);
        assertThat(lignes.consulter(ventes2026).auDelaDesPrevisions()).isTrue();
    }

    @Test
    @DisplayName("Aucune ligne de produits : « à imputer », CSAFC et Service du Budget prévenus, puis imputé à la main")
    void aImputer() {
        ConstaterEncaissementInput sansLigne = recette("Q-7", structureFaro, jeu.ventesBovins, 800_000L, OCTOBRE);
        EncaissementOutput e = encaissements.constater(sansLigne);

        assertThat(e.etat()).isEqualTo(EtatEncaissement.A_IMPUTER);
        assertThat(e.motifAttente()).contains("pas de ligne de produits");
        assertThat(messagesPour(chefBudget)).singleElement()
                .satisfies(m -> assertThat(compact(m.message())).contains("Q-7:800000FCFA"));

        EncaissementOutput impute = encaissements.imputer(new ImputerEncaissementInput(e.id(), ventes2026));
        assertThat(impute.etat()).isEqualTo(EtatEncaissement.IMPUTE);
        assertThat(impute.motifAttente()).isNull();
        assertThat(realise(ventes2026)).isEqualTo(800_000L);
    }

    @Test
    @DisplayName("Deux lignes possibles dans l'unité : le choix revient au CSAFC, qui est prévenu")
    void plusieursLignes() {
        ligne(jeu.structureNdokayo, jeu.achatVaccins, jeu.ventesBovins, 10_000_000L);

        assertThat(encaisser("Q-8", 500_000L, OCTOBRE)).satisfies(e -> {
            assertThat(e.etat()).isEqualTo(EtatEncaissement.A_IMPUTER);
            assertThat(e.motifAttente()).contains("Plusieurs lignes");
        });
        assertThat(messagesPour(csafc)).hasSize(1);
        assertThat(messagesPour(chefBudget)).hasSize(1);
    }

    @Test
    @DisplayName("Même clé rejouée : une seule recette ; même clé, autre montant : refus")
    void cleRejouee() {
        UUID id = encaisser("Q-1", 4_500_000L, OCTOBRE).id();
        assertThat(encaisser("Q-1", 4_500_000L, OCTOBRE).id()).isEqualTo(id);
        assertThat(realise(ventes2026)).isEqualTo(4_500_000L);

        assertThatThrownBy(() -> encaisser("Q-1", 5_000_000L, OCTOBRE))
                .satisfies(refus("CLE_D_ENCAISSEMENT_REUTILISEE"));
    }

    @Test
    @DisplayName("Mal imputé puis changé de ligne : la première perd le réalisé, le mois reste celui de la caisse")
    void changementDeLigne() {
        UUID autre = ligne(structureFaro, jeu.suiviSanitaire, jeu.ventesBovins, 10_000_000L);
        UUID id = encaisser("Q-1", 4_500_000L, OCTOBRE).id();

        assertThatThrownBy(() -> encaissements.imputer(new ImputerEncaissementInput(id, ventes2026)))
                .satisfies(refus("DEJA_IMPUTE"));
        encaissements.imputer(new ImputerEncaissementInput(id, autre));
        assertThat(realise(ventes2026)).isZero();
        assertThat(realise(autre)).isEqualTo(4_500_000L);
        encaissements.imputer(new ImputerEncaissementInput(id, ventes2026));
        assertThat(realise(ventes2026)).as("retour sur la première ligne").isEqualTo(4_500_000L);
        assertThat(em.getEntityManager().createQuery("select distinct o.dateOperation from OperationBudgetaireEntity o"
                        + " where o.referencePiece = 'Q-1'").getResultList()).isEqualTo(List.of(OCTOBRE));
    }

    @Test
    @DisplayName("Une recette reste dans l'exercice de sa caisse ; elle ne passe au suivant qu'une fois l'exercice clos")
    void exerciceDeLaRecette() {
        UUID exercice2025 = jeu.ajouterExercice(2025, EtatExercice.EXECUTOIRE);
        UUID exercice2028 = jeu.ajouterExercice(2028, EtatExercice.EXECUTOIRE);
        UUID ventes2025 = jeu.ligneDe(exercice2025, jeu.structureNdokayo, jeu.suiviSanitaire, jeu.ventesBovins, 1_000_000L);
        UUID ventes2028 = jeu.ligneDe(exercice2028, jeu.structureNdokayo, jeu.suiviSanitaire, jeu.ventesBovins, 1_000_000L);
        UUID id = encaissements.constater(recette("Q-7", structureFaro, jeu.ventesBovins, 800_000L, OCTOBRE)).id();

        for (UUID ligne : List.of(ventes2025, ventes2028)) {
            assertThatThrownBy(() -> encaissements.imputer(new ImputerEncaissementInput(id, ligne)))
                    .satisfies(refus("EXERCICE_DE_LA_RECETTE")).hasMessageContaining("du budget 2026");
        }
        jeu.exerciceA(exercice2026, EtatExercice.CLOS);
        assertThatThrownBy(() -> encaissements.imputer(new ImputerEncaissementInput(id, ventes2025)))
                .satisfies(refus("EXERCICE_DE_LA_RECETTE")).hasMessageContaining("exercice suivant");
        assertThat(encaissements.imputer(new ImputerEncaissementInput(id, ventes2028)).etat())
                .isEqualTo(EtatEncaissement.IMPUTE);
    }

    @Test
    @DisplayName("Annulé avec un motif : le réalisé revient, l'encaissement ne se modifie plus")
    void annulation() {
        UUID id = encaisser("Q-1", 4_500_000L, OCTOBRE).id();
        assertThatThrownBy(() -> encaissements.annuler(new AnnulerEncaissementInput(id, " ")))
                .satisfies(refus("MOTIF_OBLIGATOIRE"));

        assertThat(encaissements.annuler(new AnnulerEncaissementInput(id, "Saisi deux fois")).etat())
                .isEqualTo(EtatEncaissement.ANNULE);
        assertThat(realise(ventes2026)).isZero();
        assertThatThrownBy(() -> encaissements.imputer(new ImputerEncaissementInput(id, ventes2026)))
                .satisfies(refus("ENCAISSEMENT_ANNULE"));
    }

    @Test
    @DisplayName("Montant nul, date à venir, nature de dépense, ligne de dépense : refus")
    void saisiesRefusees() {
        assertThatThrownBy(() -> encaisser("Q-1", 0L, OCTOBRE)).satisfies(refus("ENCAISSEMENT_INCOMPLET"));
        assertThatThrownBy(() -> encaisser("Q-1", 1_000L, LocalDate.of(2026, 12, 1))).satisfies(refus("DATE_FUTURE"));
        assertThatThrownBy(() -> encaissements.constater(recette("Q-1", jeu.structureNdokayo, jeu.produitsVeterinaires,
                1_000L, OCTOBRE))).satisfies(refus("NATURE_PAS_DE_RECETTE"));
        UUID id = encaisser("Q-2", 1_000L, OCTOBRE).id();
        assertThatThrownBy(() -> encaissements.imputer(new ImputerEncaissementInput(id, vaccins2026)))
                .isInstanceOf(ConflitMetierException.class);
    }

    @Test
    @DisplayName("Le CSAFC ne saisit, ne voit et n'impute que les recettes de son unité")
    void perimetre() {
        EncaissementOutput faro = encaissements.constater(recette("Q-9", structureFaro, jeu.ventesBovins, 1_000L, OCTOBRE));
        EncaissementOutput ndokayo = encaisser("Q-1", 4_500_000L, OCTOBRE);
        connecteEnUnite(csafc);

        assertThatThrownBy(() -> encaissements.constater(recette("Q-10", structureFaro, jeu.ventesBovins, 1_000L, OCTOBRE)))
                .isInstanceOf(AccesRefuseException.class);
        assertThatThrownBy(() -> encaissements.imputer(new ImputerEncaissementInput(faro.id(), ventes2026)))
                .isInstanceOf(AccesRefuseException.class);
        assertThat(encaissements.lister(new ListerEncaissementsInput(2026, 10, null, null, null, PageRequest.of(0, 10)))
                .content()).extracting(EncaissementOutput::id).containsExactly(ndokayo.id());
        assertThat(encaissements.lister(new ListerEncaissementsInput(2026, 9, null, null, null, PageRequest.of(0, 10)))
                .content()).isEmpty();
        assertThat(encaissements.lister(new ListerEncaissementsInput(null, null, null, EtatEncaissement.IMPUTE,
                "ngaoundéré", PageRequest.of(0, 10))).content()).hasSize(1);
    }
}

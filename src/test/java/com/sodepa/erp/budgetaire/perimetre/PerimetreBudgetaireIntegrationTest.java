package com.sodepa.erp.budgetaire.perimetre;

import com.sodepa.erp.budgetaire.BudgetaireIntegrationTest;
import com.sodepa.erp.budgetaire.JeuBudgetaire;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.execution.application.inputs.HistoriqueLigneInput;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.HistoriqueLigneAdapter;
import com.sodepa.erp.budgetaire.ligne.application.inputs.ListerLignesInput;
import com.sodepa.erp.budgetaire.ligne.application.inputs.ModifierLigneInput;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.structure.infrastructure.entities.StructureBudgetaireEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** US-BUD-115 : chacun ne voit et ne traite que ce que ses postes lui donnent. */
class PerimetreBudgetaireIntegrationTest extends BudgetaireIntegrationTest {

    @Autowired private TestEntityManager em;
    @Autowired private PerimetreBudgetaire perimetre;
    @Autowired private LigneBudgetaireAdapter lignes;
    @Autowired private HistoriqueLigneAdapter historique;

    private JeuBudgetaire jeu;
    private UUID structureYaounde;
    private UUID ligneNdokayo;
    private UUID ligneYaounde;

    @BeforeEach
    void deuxUnites() {
        jeu = JeuBudgetaire.enBase(em);
        structureYaounde = jeu.ajouterStructure("IT_YAOUNDE", "Abattoir de Yaoundé");
        ligneNdokayo = jeu.ligne(jeu.achatVaccins, jeu.produitsVeterinaires, 10_000_000L);
        ligneYaounde = jeu.ligne(structureYaounde, jeu.achatVaccins, jeu.produitsVeterinaires, 4_000_000L);
    }

    private ListerLignesInput toutes() {
        return new ListerLignesInput(PageRequest.of(0, 20), jeu.exercice2027, null, null, null, null, null);
    }

    @Test
    @DisplayName("Le DUO de Ndokayo ne voit que les lignes de son unité, totaux compris")
    void ordonnateur() {
        String duo = jeu.titulaire(jeu.duo, "Awa", "Bello");
        connecteEnUnite(duo);

        assertThat(perimetre.courant().structures()).containsExactly(jeu.structureNdokayo);
        assertThat(lignes.lister(toutes()).content()).extracting("id").containsExactly(ligneNdokayo);
        assertThat(lignes.totaliser(toutes())).singleElement()
                .satisfies(t -> assertThat(t.creditInitial()).isEqualTo(10_000_000L));
    }

    @Test
    @DisplayName("Le CSAFC de Ndokayo est refusé sur une ligne de Yaoundé, avec le motif")
    void serviceEngagement() {
        UUID chefCsafc = jeu.ajouterPoste("IT_CHEF_CSAFC", jeu.serviceEngagement);
        connecteEnUnite(jeu.titulaire(chefCsafc, "Paul", "Ndi"));

        assertThat(lignes.consulter(ligneNdokayo).id()).isEqualTo(ligneNdokayo);
        assertThatThrownBy(() -> lignes.consulter(ligneYaounde)).isInstanceOf(AccesRefuseException.class)
                .hasMessageContaining("hors de votre périmètre");
        assertThatThrownBy(() -> historique.historique(new HistoriqueLigneInput(ligneYaounde, PageRequest.of(0, 10))))
                .isInstanceOf(AccesRefuseException.class);
        assertThatThrownBy(() -> lignes.initModifier(new ModifierLigneInput(ligneYaounde, jeu.ressourcesPropres, 1L)))
                .isInstanceOf(AccesRefuseException.class);
    }

    @Test
    @DisplayName("Un agent du Service du Budget voit toutes les structures")
    void vueGlobale() {
        connecte(CHEF_BUDGET);
        assertThat(perimetre.courant().toutes()).isTrue();
        assertThat(lignes.lister(toutes()).content()).extracting("id")
                .containsExactlyInAnyOrder(ligneNdokayo, ligneYaounde);
    }

    @Test
    @DisplayName("Sans affectation, ou avec une affectation échue, aucune ligne n'est visible")
    void sansPoste() {
        connecteEnUnite(VALIDATEUR);
        assertThat(lignes.lister(toutes()).content()).isEmpty();

        String ancien = jeu.titulaire(jeu.duo, "Jean", "Fotso", LocalDate.of(2025, 1, 1), LocalDate.of(2026, 11, 29));
        connecteEnUnite(ancien);
        assertThat(perimetre.courant().structures()).isEmpty();
    }

    @Test
    @DisplayName("Une délégation en cours transmet le périmètre du délégant, une délégation échue non")
    void delegation() {
        String duo = jeu.titulaire(jeu.duo, "Awa", "Bello");
        String delegataire = jeu.compte("Rose", "Mbarga");
        String ancien = jeu.compte("Luc", "Essomba");
        jeu.delegation(duo, delegataire, MAINTENANT.minusSeconds(3600), MAINTENANT.plusSeconds(3600));
        jeu.delegation(duo, ancien, MAINTENANT.minusSeconds(7200), MAINTENANT.minusSeconds(3600));

        connecteEnUnite(delegataire);
        assertThat(perimetre.courant().structures()).containsExactly(jeu.structureNdokayo);
        connecteEnUnite(ancien);
        assertThat(perimetre.courant().structures()).isEmpty();
    }

    @Test
    @DisplayName("L'intérimaire d'un CSAFC exerce ses droits dans l'unité de l'intérim, pas dans celle de son poste habituel")
    void interim() {
        UUID chefCsafc = jeu.ajouterPoste("IT_CHEF_CSAFC", jeu.serviceEngagement);
        em.find(PosteEntity.class, chefCsafc).setPermissions(new HashSet<>(Set.of(Permissions.VISER_BUDGET)));
        UUID auditeur = jeu.ajouterPoste("IT_AUDITEUR", em.find(StructureBudgetaireEntity.class, structureYaounde).getUniteId());
        em.find(PosteEntity.class, auditeur).setPermissions(new HashSet<>(Set.of(Permissions.VIEW_ECRITURE,
                Permissions.CREATE_EXPRESSION, Permissions.LISTER_LIGNES_IMPUTABLES)));
        String interimaire = jeu.titulaire(auditeur, "Paul", "Ndi");
        connecteEnUnite(interimaire);
        assertThat(perimetre.courant().structures()).containsExactly(structureYaounde);

        jeu.affecter(interimaire, chefCsafc);

        assertThat(perimetre.courant().structures()).containsExactly(jeu.structureNdokayo);
        assertThatThrownBy(() -> lignes.consulter(ligneYaounde)).isInstanceOf(AccesRefuseException.class);
    }

    @Test
    @DisplayName("Un poste placé au-dessus des structures couvre celles de sa branche")
    void auDessus() {
        UUID region = jeu.ajouterUnite("IT_REGION", "Région Est", "/IT_REGION");
        UUID bertoua = jeu.ajouterStructure("IT_BERTOUA", "Ranch de Bertoua", "/IT_REGION/IT_BERTOUA");
        jeu.ajouterStructure("IT_REGION2", "Autre région", "/IT_REGION2");
        connecteEnUnite(jeu.titulaire(jeu.ajouterPoste("IT_CHEF_REGION", region), "Eva", "Tchoua"));

        assertThat(perimetre.courant().structures()).containsExactly(bertoua);
    }
}

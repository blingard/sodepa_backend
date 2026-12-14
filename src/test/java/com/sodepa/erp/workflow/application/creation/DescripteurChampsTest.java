package com.sodepa.erp.workflow.application.creation;

import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDomaine;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse.TypeChamp;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Transient;
import jakarta.persistence.Version;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Lecture des champs par réflexion, et choix du type d'un circuit. */
class DescripteurChampsTest {

    enum Nature { ACTIF, PASSIF }

    record Formulaire(
            @NotBlank @Size(max = 30) String code,
            @NotNull Nature nature,
            BigDecimal montant,
            LocalDate dateEffet,
            Boolean auxiliaire,
            @NotNull UUID uniteId,
            MultipartFile piece,
            List<String> lignes,
            String commentaireInterne) {
    }

    @MappedSuperclass
    static class Audite {
        @Column(name = "created_at", updatable = false)
        Instant createdAt;
        String libelleCommun;
    }

    @Entity
    static class Cible {
        @Id
        UUID id;
    }

    @Entity
    static class Exemple extends Audite {
        @Id
        UUID id;
        @Version
        Long version;
        @Column(length = 40)
        String intitule;
        @Column(updatable = false)
        String codeFige;
        Nature nature;
        BigDecimal plafond;
        String statut;
        @Transient
        String calcule;
        @NonModifiableParCircuit
        String reserve;
        @ManyToOne
        Cible cible;
        @OneToMany
        List<Cible> enfants;
        UUID uniteId;
        UUID workflowInstanceId;
    }

    @Test
    @DisplayName("Un formulaire donne ses champs dans l'ordre, avec obligation, longueur, liste, référence et fichier")
    void formulaire() {
        List<ChampModifiableResponse> champs = DescripteurChamps.pourFormulaire(Formulaire.class,
                Map.of("uniteId", ReferenceCible.parId("UNITE_ORGANISATIONNELLE")), Set.of("commentaireInterne"));

        assertThat(champs).extracting(ChampModifiableResponse::cle)
                .containsExactly("code", "nature", "montant", "dateEffet", "auxiliaire", "uniteId", "piece");
        assertThat(champs).extracting(ChampModifiableResponse::type).containsExactly(TypeChamp.TEXTE, TypeChamp.LISTE,
                TypeChamp.NOMBRE, TypeChamp.DATE, TypeChamp.BOOLEEN, TypeChamp.REFERENCE, TypeChamp.FICHIER);
        assertThat(champs).extracting(ChampModifiableResponse::obligatoire)
                .containsExactly(true, true, false, false, false, true, false);
        assertThat(champs.get(0).longueurMax()).isEqualTo(30);
        assertThat(champs.get(1).valeursPossibles()).containsExactly("ACTIF", "PASSIF");
        assertThat(champs.get(5).reference()).isEqualTo("UNITE_ORGANISATIONNELLE");
        assertThat(DescripteurChamps.libelleReference("compteComptableCode")).isEqualTo("Compte comptable");
        assertThat(DescripteurChamps.libelleReference("id")).isEqualTo("Id");
    }

    @Test
    @DisplayName("Une entité JPA ne propose que ses champs métier modifiables, héritage compris")
    void entite() {
        List<ChampModifiableResponse> champs = DescripteurChamps.pourEntite(Exemple.class,
                classe -> classe == Cible.class ? Optional.of("CIBLE") : Optional.empty(),
                Map.of("uniteId", ReferenceCible.parId("UNITE_ORGANISATIONNELLE")));

        assertThat(champs).extracting(ChampModifiableResponse::cle)
                .containsExactly("libelleCommun", "intitule", "nature", "plafond", "cible", "uniteId");
        assertThat(champs).filteredOn(c -> c.cle().equals("intitule")).singleElement()
                .satisfies(c -> assertThat(c.longueurMax()).isEqualTo(40));
        assertThat(champs).filteredOn(c -> c.cle().equals("cible")).singleElement()
                .satisfies(c -> {
                    assertThat(c.type()).isEqualTo(TypeChamp.REFERENCE);
                    assertThat(c.reference()).isEqualTo("CIBLE");
                });
        assertThat(DescripteurChamps.champModifiable(Exemple.class, "plafond")).isPresent();
        assertThat(DescripteurChamps.champModifiable(Exemple.class, "codeFige")).isEmpty();
        assertThat(DescripteurChamps.champModifiable(Exemple.class, "createdAt")).isEmpty();
    }

    @Test
    @DisplayName("Le type d'un circuit vient du catalogue ; son domaine suit le module, sauf pour les types spéciaux")
    void cibleDuCircuit() {
        ReglesEntiteCircuit regles = new ReglesEntiteCircuit(catalogueVide(), null);

        assertThat(regles.cible("tiers", WorkflowDomaine.RH, null, false))
                .isEqualTo(new ReglesEntiteCircuit.Cible("TIERS", WorkflowDomaine.COMPTABILITE));
        assertThat(regles.cible(null, WorkflowDomaine.FINANCE, null, false))
                .isEqualTo(new ReglesEntiteCircuit.Cible("OPERATION", WorkflowDomaine.FINANCE));
        assertThat(regles.cible(null, null, "TOUS_TYPES", true))
                .isEqualTo(new ReglesEntiteCircuit.Cible("TOUS_TYPES", WorkflowDomaine.GOUVERNANCE));
        // Un circuit figé garde son type, même sans le renvoyer.
        assertThat(regles.cible(null, null, "BANQUE", true).entite()).isEqualTo("BANQUE");

        assertThatThrownBy(() -> regles.cible("OPERATION", null, null, false))
                .isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", "DOMAINE_OBLIGATOIRE");
        assertThatThrownBy(() -> regles.cible("LICORNE", null, null, false))
                .hasFieldOrPropertyWithValue("code", "ENTITE_INCONNUE");
        assertThatThrownBy(() -> regles.cible("TOUS_TYPES", null, "OPERATION", false))
                .hasFieldOrPropertyWithValue("code", "ENTITE_RESERVEE");
        assertThatThrownBy(() -> regles.cible("TIERS", null, "BANQUE", true))
                .hasFieldOrPropertyWithValue("code", "ENTITE_FIGEE");
        assertThat(regles.cible("TIERS", null, "BANQUE", false).entite()).isEqualTo("TIERS");
    }

    @SuppressWarnings("unchecked")
    private static CatalogueEntitesCircuit catalogueVide() {
        ObjectProvider<CreateurEntite<?>> createurs = mock(ObjectProvider.class);
        ObjectProvider<FournisseurReferences> references = mock(ObjectProvider.class);
        when(createurs.orderedStream()).thenAnswer(i -> Stream.empty());
        when(references.orderedStream()).thenAnswer(i -> Stream.empty());
        return new CatalogueEntitesCircuit(createurs, references);
    }
}

package com.sodepa.erp.workflow.application;

import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.workflow.infrastructure.entities.ValidationStepActionMode;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse.TypeChamp;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

@DisplayName("Ce qu'une étape demande au valideur")
class ChampsModifiablesTest {

    private static Map<String, Object> dossier() {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("id", "7f1c2d4e");
        d.put("compteImmoCode", "240000");
        d.put("exercice", 2026);
        d.put("dateMiseEnService", "2026-03-01");
        d.put("urgent", false);
        d.put("lignes", List.of(Map.of("a", 1)));
        d.put("statut", "EN_COURS");
        return d;
    }

    @Test
    @DisplayName("sans liste sur le valideur : les champs métier simples du dossier, typés d'après leur valeur")
    void champsDuDossier() {
        List<ChampModifiableResponse> champs = ChampsModifiables.decrire(
                ValidationStepActionMode.SET_ATTRIBUTE, null, false, false, dossier());

        assertThat(champs).extracting(ChampModifiableResponse::cle)
                .containsExactly("compteImmoCode", "exercice", "dateMiseEnService", "urgent");
        assertThat(champs).extracting(ChampModifiableResponse::type)
                .containsExactly(TypeChamp.TEXTE, TypeChamp.NOMBRE, TypeChamp.DATE, TypeChamp.BOOLEEN);
        assertThat(champs).extracting(ChampModifiableResponse::libelle)
                .startsWith("Compte immo code", "Exercice", "Date mise en service");
        assertThat(champs).noneMatch(ChampModifiableResponse::obligatoire);
        assertThat(champs.get(1).valeurActuelle()).isEqualTo(2026);
    }

    @Test
    @DisplayName("liste du valideur et modification imposée : chaque champ listé est obligatoire, sauf mention contraire")
    void listeDuValideur() {
        Map<String, Object> liste = new LinkedHashMap<>();
        liste.put("montantAccorde", Map.of("type", "NOMBRE", "libelle", "Montant accordé"));
        liste.put("dateEffet", "DATE");
        liste.put("observationService", Map.of("obligatoire", false));

        List<ChampModifiableResponse> champs = ChampsModifiables.decrire(
                ValidationStepActionMode.FILE_AND_ATTRIBUTE, liste, false, false, dossier());

        assertThat(champs).extracting(ChampModifiableResponse::libelle)
                .containsExactly("Montant accordé", "Date effet", "Observation service");
        assertThat(champs).extracting(ChampModifiableResponse::type)
                .containsExactly(TypeChamp.NOMBRE, TypeChamp.DATE, TypeChamp.TEXTE);
        assertThat(champs).extracting(ChampModifiableResponse::obligatoire).containsExactly(true, true, false);
    }

    @Test
    @DisplayName("rien à modifier : aucune proposition ; ni pour une opération du catalogue sans liste")
    void rienAProposer() {
        assertThat(ChampsModifiables.decrire(ValidationStepActionMode.DO_NOTHING, null, false, false, dossier())).isEmpty();
        assertThat(ChampsModifiables.decrire(ValidationStepActionMode.ADD_FILE, null, false, false, dossier())).isEmpty();
        assertThat(ChampsModifiables.decrire(null, null, false, false, dossier())).isEmpty();
        assertThat(ChampsModifiables.decrire(ValidationStepActionMode.SET_ATTRIBUTE, null, false, true, dossier())).isEmpty();
    }

    @Test
    @DisplayName("révision : la liste du valideur ne s'applique pas, l'auteur corrige tout champ métier, sans obligation")
    void revision() {
        List<ChampModifiableResponse> champs = ChampsModifiables.decrire(ValidationStepActionMode.SET_ATTRIBUTE,
                Map.of("montantAccorde", "NOMBRE"), true, false, dossier());
        assertThat(champs).extracting(ChampModifiableResponse::cle).contains("compteImmoCode").doesNotContain("montantAccorde");
        assertThat(champs).noneMatch(ChampModifiableResponse::obligatoire);
    }

    @Test
    @DisplayName("contrôle : champ obligatoire manquant, puis valeur d'une autre nature, sont refusés")
    void controle() {
        List<ChampModifiableResponse> champs = List.of(
                new ChampModifiableResponse("montantAccorde", "Montant accordé", TypeChamp.NOMBRE, null, true),
                new ChampModifiableResponse("dateEffet", "Date d'effet", TypeChamp.DATE, null, false),
                new ChampModifiableResponse("urgent", "Urgent", TypeChamp.BOOLEEN, null, false));

        assertThatThrownBy(() -> ChampsModifiables.exigerConformes(champs, Map.of("dateEffet", "2026-05-01")))
                .isInstanceOf(RequeteInvalideException.class).hasMessageContaining("Montant accordé");
        assertThatThrownBy(() -> ChampsModifiables.exigerConformes(champs, Map.of("montantAccorde", " ")))
                .hasMessageContaining("Montant accordé");
        assertThatThrownBy(() -> ChampsModifiables.exigerConformes(champs, Map.of("montantAccorde", "beaucoup")))
                .hasMessageContaining("nombre attendu");
        assertThatThrownBy(() -> ChampsModifiables.exigerConformes(champs,
                Map.of("montantAccorde", 1500, "dateEffet", "01/05/2026")))
                .hasMessageContaining("date attendue");
        assertThatThrownBy(() -> ChampsModifiables.exigerConformes(champs, Map.of("montantAccorde", 1, "urgent", "peut-être")))
                .hasMessageContaining("oui ou non");

        assertDoesNotThrow(() -> ChampsModifiables.exigerConformes(champs,
                Map.of("montantAccorde", "1500,50", "dateEffet", "2026-05-01", "urgent", true)));
    }

    @Test
    @DisplayName("exigences de fichier et de modification selon le mode de l'étape")
    void exigences() {
        assertThat(ChampsModifiables.fichierObligatoire(ValidationStepActionMode.ADD_FILE)).isTrue();
        assertThat(ChampsModifiables.fichierObligatoire(ValidationStepActionMode.OPTIONAL_FILE_OR_ATTRIBUTE)).isFalse();
        assertThat(ChampsModifiables.fichierPermis(ValidationStepActionMode.OPTIONAL_FILE_OR_ATTRIBUTE)).isTrue();
        assertThat(ChampsModifiables.fichierPermis(ValidationStepActionMode.SET_ATTRIBUTE)).isFalse();
        assertThat(ChampsModifiables.modificationObligatoire(ValidationStepActionMode.FILE_AND_ATTRIBUTE)).isTrue();
        assertThat(ChampsModifiables.modificationObligatoire(ValidationStepActionMode.DO_NOTHING)).isFalse();
    }

    @Test
    @DisplayName("liste du valideur : un champ « …Id » déclaré REFERENCE avec son type est proposé ; un identifiant brut ne l'est pas")
    void referenceEnId() {
        Map<String, Object> liste = new LinkedHashMap<>();
        liste.put("uniteOrganisationnelleId", Map.of("type", "REFERENCE", "reference", "UNITE_ORGANISATIONNELLE",
                "libelle", "Unité organisationnelle"));
        liste.put("signataireDafId", Map.of("type", "TEXTE"));
        liste.put("autreId", Map.of("type", "REFERENCE"));
        liste.put("montant", "NOMBRE");
        Map<String, Object> dossier = Map.of("uniteOrganisationnelleId", "3f2b", "montant", 10);

        List<ChampModifiableResponse> champs = ChampsModifiables.decrire(
                ValidationStepActionMode.SET_ATTRIBUTE, liste, false, false, dossier);

        assertThat(champs).extracting(ChampModifiableResponse::cle, ChampModifiableResponse::type,
                        ChampModifiableResponse::reference)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("uniteOrganisationnelleId", TypeChamp.REFERENCE,
                                "UNITE_ORGANISATIONNELLE"),
                        org.assertj.core.groups.Tuple.tuple("montant", TypeChamp.NOMBRE, null));
        assertThat(ChampsModifiables.proposable("uniteOrganisationnelleId", liste.get("uniteOrganisationnelleId")))
                .isTrue();
        assertThat(ChampsModifiables.proposable("signataireDafId", liste.get("signataireDafId"))).isFalse();
        assertThat(ChampsModifiables.proposable("autreId", liste.get("autreId"))).isFalse();
        assertThat(ChampsModifiables.proposable("workflowInstanceId", null)).isFalse();
    }
}

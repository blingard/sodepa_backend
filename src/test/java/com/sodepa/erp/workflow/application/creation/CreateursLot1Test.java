package com.sodepa.erp.workflow.application.creation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.achats.infrastructure.circuit.FournisseurCreateurCircuit;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.circuit.BanqueCreateurCircuit;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.circuit.CompteCreateurCircuit;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.circuit.CreationBanqueCircuit;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.circuit.ImmobilisationCreateurCircuit;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.circuit.TiersCreateurCircuit;
import com.sodepa.erp.ged.adapters.sodepa.SodepaGedChampsDocumentCircuit;
import com.sodepa.erp.organigramme.infrastructure.adapter.circuit.PosteCreateurCircuit;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse.TypeChamp;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("Formulaires de création par circuit — lot 1 (tiers, compte, fournisseur, immobilisation, banque, poste)")
class CreateursLot1Test {

    private static List<ChampModifiableResponse> champs(CreateurEntite<?> createur) {
        return DescripteurChamps.pourFormulaire(createur.formulaire(), createur.references(), createur.champsIgnores());
    }

    private static Map<String, ChampModifiableResponse> parCle(List<ChampModifiableResponse> champs) {
        return champs.stream().collect(Collectors.toMap(ChampModifiableResponse::cle, Function.identity(),
                (a, b) -> a, LinkedHashMap::new));
    }

    @Test
    @DisplayName("tiers : compte collectif choisi par code dans le plan, type de tiers en liste")
    void tiers() {
        TiersCreateurCircuit createur = new TiersCreateurCircuit(null, null, null);
        assertThat(createur.type()).isEqualTo("TIERS");

        List<ChampModifiableResponse> champs = champs(createur);

        assertThat(champs).extracting(ChampModifiableResponse::cle, ChampModifiableResponse::type,
                        ChampModifiableResponse::obligatoire)
                .containsExactly(
                        tuple("code", TypeChamp.TEXTE, true),
                        tuple("raisonSociale", TypeChamp.TEXTE, true),
                        tuple("adresse", TypeChamp.TEXTE, false),
                        tuple("telephone", TypeChamp.TEXTE, false),
                        tuple("email", TypeChamp.TEXTE, false),
                        tuple("typeTiers", TypeChamp.LISTE, true),
                        tuple("compteCollectifCode", TypeChamp.REFERENCE, true));
        assertThat(parCle(champs).get("compteCollectifCode").reference()).isEqualTo("COMPTE");
        assertThat(createur.references().get("compteCollectifCode").cle()).isEqualTo(ReferenceCible.Cle.CODE);
        assertThat(parCle(champs).get("typeTiers").valeursPossibles()).isNotEmpty();
    }

    @Test
    @DisplayName("compte : compte parent choisi par code, niveau obligatoire")
    void compte() {
        CompteCreateurCircuit createur = new CompteCreateurCircuit(null, null);
        assertThat(createur.type()).isEqualTo("COMPTE");

        List<ChampModifiableResponse> champs = champs(createur);

        assertThat(champs).extracting(ChampModifiableResponse::cle, ChampModifiableResponse::type,
                        ChampModifiableResponse::obligatoire)
                .containsExactly(
                        tuple("code", TypeChamp.TEXTE, true),
                        tuple("intitule", TypeChamp.TEXTE, true),
                        tuple("parentCode", TypeChamp.REFERENCE, false),
                        tuple("niveau", TypeChamp.NOMBRE, true),
                        tuple("typeAnalytique", TypeChamp.TEXTE, false),
                        tuple("nature", TypeChamp.TEXTE, false),
                        tuple("isAuxiliaire", TypeChamp.BOOLEEN, false));
        assertThat(parCle(champs).get("parentCode").reference()).isEqualTo("COMPTE");
        assertThat(createur.references().get("parentCode").cle()).isEqualTo(ReferenceCible.Cle.CODE);
    }

    @Test
    @DisplayName("fournisseur : champs simples du formulaire, raison sociale seule obligatoire, longueurs reprises")
    void fournisseur() {
        FournisseurCreateurCircuit createur = new FournisseurCreateurCircuit(null);
        assertThat(createur.type()).isEqualTo("FOURNISSEUR");

        List<ChampModifiableResponse> champs = champs(createur);

        assertThat(champs).extracting(ChampModifiableResponse::cle, ChampModifiableResponse::type,
                        ChampModifiableResponse::obligatoire)
                .containsExactly(
                        tuple("raisonSociale", TypeChamp.TEXTE, true),
                        tuple("numeroContribuable", TypeChamp.TEXTE, false),
                        tuple("rccm", TypeChamp.TEXTE, false),
                        tuple("regimeFiscal", TypeChamp.TEXTE, false),
                        tuple("specialite", TypeChamp.TEXTE, false),
                        tuple("adresse", TypeChamp.TEXTE, false),
                        tuple("telephone", TypeChamp.TEXTE, false),
                        tuple("email", TypeChamp.TEXTE, false),
                        tuple("banqueNom", TypeChamp.TEXTE, false),
                        tuple("compteBancaireRib", TypeChamp.TEXTE, false));
        assertThat(parCle(champs).get("raisonSociale").longueurMax()).isEqualTo(100);
        assertThat(parCle(champs).get("telephone").longueurMax()).isEqualTo(25);
        assertThat(createur.references()).isEmpty();
    }

    @Test
    @DisplayName("immobilisation : montants, dates et mode d'amortissement")
    void immobilisation() {
        ImmobilisationCreateurCircuit createur = new ImmobilisationCreateurCircuit(null, null);
        assertThat(createur.type()).isEqualTo("IMMOBILISATION");

        assertThat(champs(createur)).extracting(ChampModifiableResponse::cle, ChampModifiableResponse::type,
                        ChampModifiableResponse::obligatoire)
                .containsExactly(
                        tuple("code", TypeChamp.TEXTE, true),
                        tuple("designation", TypeChamp.TEXTE, true),
                        tuple("valeurOrigine", TypeChamp.NOMBRE, true),
                        tuple("dateAcquisition", TypeChamp.DATE, true),
                        tuple("dateMiseEnService", TypeChamp.DATE, true),
                        tuple("modeAmortissement", TypeChamp.LISTE, true),
                        tuple("dureeUtile", TypeChamp.NOMBRE, true),
                        tuple("valeurResiduelle", TypeChamp.NOMBRE, false));
        assertThat(createur.references()).isEmpty();
    }

    @Test
    @DisplayName("banque : compte de trésorerie choisi par code, logo en fichier facultatif")
    void banque() {
        BanqueCreateurCircuit createur = new BanqueCreateurCircuit(null, null, null);
        assertThat(createur.type()).isEqualTo("BANQUE");

        List<ChampModifiableResponse> champs = champs(createur);

        assertThat(champs).extracting(ChampModifiableResponse::cle, ChampModifiableResponse::type,
                        ChampModifiableResponse::obligatoire)
                .containsExactly(
                        tuple("code", TypeChamp.TEXTE, true),
                        tuple("nom", TypeChamp.TEXTE, true),
                        tuple("compteComptableCode", TypeChamp.REFERENCE, true),
                        tuple(BanqueCreateurCircuit.CHAMP_LOGO, TypeChamp.FICHIER, false));
        assertThat(parCle(champs).get("compteComptableCode").reference()).isEqualTo("COMPTE");
        assertThat(parCle(champs).get("code").longueurMax()).isEqualTo(20);
    }

    @Test
    @DisplayName("banque : la saisie, sans le logo, se convertit en formulaire comme le fait le moteur")
    void banqueConversion() {
        Map<String, Object> saisie = Map.of("code", "BICEC", "nom", "Bicec", "compteComptableCode", "521100");

        CreationBanqueCircuit formulaire = new ObjectMapper().convertValue(saisie, CreationBanqueCircuit.class);

        assertThat(formulaire.code()).isEqualTo("BICEC");
        assertThat(formulaire.compteComptableCode()).isEqualTo("521100");
        assertThat(formulaire.logo()).isNull();
    }

    @Test
    @DisplayName("poste : unité et poste N+1 choisis par identifiant, habilitations écartées")
    void poste() {
        PosteCreateurCircuit createur = new PosteCreateurCircuit(null, null, null);
        assertThat(createur.type()).isEqualTo("POSTE");

        List<ChampModifiableResponse> champs = champs(createur);

        assertThat(champs).extracting(ChampModifiableResponse::cle, ChampModifiableResponse::type,
                        ChampModifiableResponse::obligatoire)
                .containsExactly(
                        tuple("codePoste", TypeChamp.TEXTE, true),
                        tuple("intitule", TypeChamp.TEXTE, true),
                        tuple("uniteOrganisationnelleId", TypeChamp.REFERENCE, true),
                        tuple("posteSuperieurId", TypeChamp.REFERENCE, false),
                        tuple("effectifAutorise", TypeChamp.NOMBRE, false),
                        tuple("categorieConvention", TypeChamp.LISTE, true),
                        tuple("descriptionMission", TypeChamp.TEXTE, false));
        Map<String, ChampModifiableResponse> parCle = parCle(champs);
        assertThat(parCle.get("uniteOrganisationnelleId").reference()).isEqualTo("UNITE_ORGANISATIONNELLE");
        assertThat(parCle.get("posteSuperieurId").reference()).isEqualTo("POSTE");
        assertThat(createur.references().values()).extracting(ReferenceCible::cle)
                .containsOnly(ReferenceCible.Cle.ID);
        assertThat(parCle.get("codePoste").longueurMax()).isEqualTo(50);
        assertThat(createur.champsIgnores()).containsExactly("permissions");
    }

    @Test
    @DisplayName("tout type référencé par ces formulaires figure au catalogue")
    void referencesConnuesDuCatalogue() {
        CatalogueEntitesCircuit catalogue = new CatalogueEntitesCircuit(null, null);
        List<CreateurEntite<?>> createurs = List.of(
                new TiersCreateurCircuit(null, null, null), new CompteCreateurCircuit(null, null),
                new FournisseurCreateurCircuit(null), new ImmobilisationCreateurCircuit(null, null),
                new BanqueCreateurCircuit(null, null, null), new PosteCreateurCircuit(null, null, null));

        for (CreateurEntite<?> createur : createurs) {
            assertThat(catalogue.trouver(createur.type())).as(createur.type()).isPresent();
            createur.references().values().forEach(r ->
                    assertThat(catalogue.trouver(r.type())).as(createur.type() + " → " + r.type()).isPresent());
        }
    }

    @Test
    @DisplayName("GED : propriétés du schéma de métadonnées en champs typés")
    void schemaGed() {
        Map<String, Object> proprietes = new LinkedHashMap<>();
        proprietes.put("objet", Map.of("type", "string", "maxLength", 200, "title", "Objet du document"));
        proprietes.put("dateCloture", Map.of("type", "string", "format", "date"));
        proprietes.put("recuLe", Map.of("type", "string", "format", "date-time"));
        proprietes.put("priorite", Map.of("type", "string", "enum", List.of("BASSE", "HAUTE")));
        proprietes.put("montant", Map.of("type", "number"));
        proprietes.put("pages", Map.of("type", List.of("integer", "null")));
        proprietes.put("urgent", Map.of("type", "boolean", "description", "Traitement urgent"));
        proprietes.put("lignes", Map.of("type", "array"));
        Map<String, Object> schema = Map.of("type", "object", "required", List.of("objet", "priorite"),
                "properties", proprietes);

        List<ChampModifiableResponse> champs = SodepaGedChampsDocumentCircuit.champsDuSchema(schema);

        assertThat(champs).extracting(ChampModifiableResponse::cle, ChampModifiableResponse::type,
                        ChampModifiableResponse::obligatoire)
                .containsExactly(
                        tuple("objet", TypeChamp.TEXTE, true),
                        tuple("dateCloture", TypeChamp.DATE, false),
                        tuple("recuLe", TypeChamp.DATE_HEURE, false),
                        tuple("priorite", TypeChamp.LISTE, true),
                        tuple("montant", TypeChamp.NOMBRE, false),
                        tuple("pages", TypeChamp.NOMBRE, false),
                        tuple("urgent", TypeChamp.BOOLEEN, false));
        Map<String, ChampModifiableResponse> parCle = parCle(champs);
        assertThat(parCle.get("objet").libelle()).isEqualTo("Objet du document");
        assertThat(parCle.get("objet").longueurMax()).isEqualTo(200);
        assertThat(parCle.get("dateCloture").libelle()).isEqualTo("Date cloture");
        assertThat(parCle.get("urgent").libelle()).isEqualTo("Traitement urgent");
        assertThat(parCle.get("priorite").valeursPossibles()).containsExactly("BASSE", "HAUTE");
    }
}

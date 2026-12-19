package com.sodepa.erp.workflow.application.creation;

import com.sodepa.erp.workflow.application.ChampsModifiables;
import com.sodepa.erp.workflow.application.MotsAccentues;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Libellés des champs de tous les formulaires d'étape : ceux de création
 * (formulaire de chaque créateur) et ceux de modification (entité JPA de
 * chaque type du catalogue). Ils se fabriquent depuis les noms Java ; un mot
 * resté sans ses accents fait échouer le test.
 *
 * <p>La liste complète est écrite dans
 * {@code target/libelles-formulaires-etape.txt} pour relecture.</p>
 */
class LibellesFormulairesEtapeTest {

    private static final Path RELECTURE = Path.of("target/libelles-formulaires-etape.txt");

    /**
     * Formes qui trahissent presque toujours un accent manquant : « e » initial
     * devant une consonne autre que f, m, n, r, s, x (« etat », « echeance »), finales « ee », « ite »,
     * « ere », « eme », « ege », « ete » (« duree », « quantite », « matiere »).
     */
    private static final Pattern SUSPECT = Pattern.compile(
            "e[bcdghjlpqtv].*|.{2,}(ee|ite|ere|eme|ege|ete)s?");

    /** Mots qui ont ces formes sans accent manquant. */
    private static final Set<String> SANS_ACCENT = Set.of(
            "site", "sites", "limite", "limites", "suite", "visite", "gite", "elite", "rite", "petite",
            "et", "etc", "elle", "elles", "email", "emails", "complete", "completes", "athlete");

    @Test
    @DisplayName("libellés de tous les formulaires d'étape : aucun mot sans ses accents ; liste écrite pour relecture")
    @SuppressWarnings("unchecked")
    void libellesAccentues() throws Exception {
        List<CreateurEntite<?>> createurs = (List<CreateurEntite<?>>) (List<?>)
                CatalogueEntitesCompletudeTest.instancierBeans(CreateurEntite.class);
        CatalogueEntitesCircuit catalogue = CatalogueEntitesCompletudeTest.construireCatalogue(createurs,
                CatalogueEntitesCompletudeTest.instancierBeans(FournisseurReferences.class));

        Map<String, List<ChampModifiableResponse>> formulaires = new TreeMap<>();
        for (CreateurEntite<?> c : createurs) {
            formulaires.put(c.type() + " · création", DescripteurChamps.pourFormulaire(c.formulaire(), c.references(),
                    c.champsIgnores(), catalogue.classeJpa(c.type()).orElse(null)));
        }
        for (CatalogueEntitesCircuit.EntiteCircuit e : catalogue.lister()) {
            catalogue.classeJpa(e.code()).ifPresent(classe -> formulaires.put(e.code() + " · modification",
                    DescripteurChamps.pourEntite(classe, catalogue::typePourClasse,
                            catalogue.createur(e.code()).map(CreateurEntite::references).orElse(Map.of()))));
        }

        List<String> lignes = new ArrayList<>();
        Map<String, Set<String>> suspects = new TreeMap<>();
        formulaires.forEach((formulaire, champs) -> champs.forEach(champ -> {
            lignes.add(formulaire + " · " + champ.cle() + " → " + champ.libelle());
            for (String mot : champ.libelle().toLowerCase(Locale.FRENCH).split("[^\\p{L}]+")) {
                if (suspect(mot)) {
                    suspects.computeIfAbsent(mot, m -> new TreeSet<>()).add(formulaire + " · " + champ.cle());
                }
            }
        }));
        Files.createDirectories(RELECTURE.getParent());
        Files.write(RELECTURE, lignes, StandardCharsets.UTF_8);

        assertThat(lignes).as("formulaires recensés").hasSizeGreaterThan(200);
        assertThat(suspects)
                .as("mots sans accent dans les libellés (ajouter le mot accentué à MotsAccentues, ou poser "
                        + "@LibelleChamp sur le champ ; liste complète : " + RELECTURE.toAbsolutePath() + ")")
                .isEmpty();
    }

    @Test
    @DisplayName("aucun champ « …Id » saisi en identifiant brut : chacun se choisit dans une liste (REFERENCE servie "
            + "par un fournisseur), son libellé sans « ID »")
    @SuppressWarnings("unchecked")
    void aucunIdentifiantBrut() throws Exception {
        List<CreateurEntite<?>> createurs = (List<CreateurEntite<?>>) (List<?>)
                CatalogueEntitesCompletudeTest.instancierBeans(CreateurEntite.class);
        List<FournisseurReferences> fournisseurs =
                CatalogueEntitesCompletudeTest.instancierBeans(FournisseurReferences.class);
        CatalogueEntitesCircuit catalogue = CatalogueEntitesCompletudeTest.construireCatalogue(createurs, fournisseurs);
        Set<String> servis = new TreeSet<>();
        fournisseurs.forEach(f -> servis.add(f.type()));

        List<String> bruts = new ArrayList<>();
        List<String> sansListe = new ArrayList<>();
        for (CreateurEntite<?> c : createurs) {
            DescripteurChamps.pourFormulaire(c.formulaire(), c.references(), c.champsIgnores(),
                            catalogue.classeJpa(c.type()).orElse(null))
                    .forEach(champ -> verifier(c.type() + " · création", champ, servis, bruts, sansListe));
        }
        for (CatalogueEntitesCircuit.EntiteCircuit e : catalogue.lister()) {
            catalogue.classeJpa(e.code()).ifPresent(classe -> {
                DescripteurChamps.pourEntite(classe, catalogue::typePourClasse,
                                catalogue.createur(e.code()).map(CreateurEntite::references).orElse(Map.of()))
                        .forEach(champ -> verifier(e.code() + " · modification", champ, servis, bruts, sansListe));
                DescripteurChamps.referencesAnnotees(classe).forEach((champ, cible) -> {
                    if (!servis.contains(cible.type())) {
                        sansListe.add(e.code() + " · @ReferenceCircuit " + champ + " → " + cible.type());
                    }
                });
            });
        }

        assertThat(bruts).as("champs « …Id » proposés en saisie libre (poser @ReferenceCircuit, déclarer la "
                + "référence dans le créateur, ou @NonModifiableParCircuit pour un identifiant technique)").isEmpty();
        assertThat(sansListe).as("références sans fournisseur de liste").isEmpty();
    }

    private static void verifier(String formulaire, ChampModifiableResponse champ, Set<String> servis,
                                 List<String> bruts, List<String> sansListe) {
        if ((champ.cle().endsWith("Id") || champ.libelle().endsWith(" ID"))
                && champ.type() != ChampModifiableResponse.TypeChamp.REFERENCE) {
            bruts.add(formulaire + " · " + champ.cle() + " (" + champ.type() + ", « " + champ.libelle() + " »)");
        }
        if (champ.type() == ChampModifiableResponse.TypeChamp.REFERENCE && champ.cle().endsWith("Id")
                && !servis.contains(champ.reference())) {
            sansListe.add(formulaire + " · " + champ.cle() + " → " + champ.reference());
        }
    }

    @Test
    @DisplayName("libellés métier posés : montant du procès-verbal de réception, unité de rattachement d'un compte")
    @SuppressWarnings("unchecked")
    void libellesMetier() throws Exception {
        List<CreateurEntite<?>> createurs = (List<CreateurEntite<?>>) (List<?>)
                CatalogueEntitesCompletudeTest.instancierBeans(CreateurEntite.class);
        CatalogueEntitesCircuit catalogue = CatalogueEntitesCompletudeTest.construireCatalogue(createurs,
                CatalogueEntitesCompletudeTest.instancierBeans(FournisseurReferences.class));
        CreateurEntite<?> pv = catalogue.createur("MARCHE_RECEPTION_PV").orElseThrow();

        assertThat(DescripteurChamps.pourFormulaire(pv.formulaire(), pv.references(), pv.champsIgnores()))
                .filteredOn(c -> c.cle().equals("montantFactureLiquide"))
                .extracting(ChampModifiableResponse::libelle).containsExactly("Montant à liquider (FCFA)");
        assertThat(DescripteurChamps.pourEntite(catalogue.classeJpa("MARCHE_RECEPTION_PV").orElseThrow(),
                        catalogue::typePourClasse, pv.references()))
                .filteredOn(c -> c.cle().equals("montantFactureLiquide"))
                .extracting(ChampModifiableResponse::libelle).containsExactly("Montant à liquider (FCFA)");
        assertThat(DescripteurChamps.pourEntite(catalogue.classeJpa("USER").orElseThrow(),
                        catalogue::typePourClasse, Map.of()))
                .filteredOn(c -> c.cle().equals("uniteOrganisationnelleId"))
                .extracting(ChampModifiableResponse::libelle, ChampModifiableResponse::type,
                        ChampModifiableResponse::reference)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Unité organisationnelle",
                        ChampModifiableResponse.TypeChamp.REFERENCE, "UNITE_ORGANISATIONNELLE"));
        assertThat(DescripteurChamps.pourEntite(catalogue.classeJpa("REGIE_APPROVISIONNEMENT").orElseThrow(),
                        catalogue::typePourClasse, Map.of()))
                .extracting(ChampModifiableResponse::cle)
                .doesNotContain("signataireDafId", "signataireDgId");
        assertThat(DescripteurChamps.pourEntite(catalogue.classeJpa("BUDGET_EXERCICE").orElseThrow(),
                        catalogue::typePourClasse, Map.of()))
                .extracting(ChampModifiableResponse::cle)
                .doesNotContain("resolutionCaDocumentId", "decisionExecutoireDocumentId", "operationOuvertureId");
    }

    @Test
    @DisplayName("libellé tiré du nom : accents rétablis, pluriels compris ; mots inconnus inchangés")
    void libelleDuNom() {
        assertThat(ChampsModifiables.libelle("dateEcheance")).isEqualTo("Date échéance");
        assertThat(ChampsModifiables.libelle("numeroPiece")).isEqualTo("Numéro pièce");
        assertThat(ChampsModifiables.libelle("quantite_prevue")).isEqualTo("Quantité prévue");
        assertThat(ChampsModifiables.libelle("nombrePieces")).isEqualTo("Nombre pièces");
        assertThat(ChampsModifiables.libelle("etatCivil")).isEqualTo("État civil");
        assertThat(ChampsModifiables.libelle("montantPrevisionnel")).isEqualTo("Montant prévisionnel");
        assertThat(ChampsModifiables.libelle("compteImmoCode")).isEqualTo("Compte immo code");
        assertThat(ChampsModifiables.libelle("montantTtc")).isEqualTo("Montant TTC");
        assertThat(ChampsModifiables.libelle("signataireDafId")).isEqualTo("Signataire DAF ID");
        assertThat(ChampsModifiables.libelle("isActifPrincipal")).isEqualTo("Actif principal");
        assertThat(ChampsModifiables.libelle("enfantsACharge")).isEqualTo("Enfants a charge");
        assertThat(ChampsModifiables.libelle("is")).isEqualTo("Is");
        assertThat(MotsAccentues.accentuer("a ou la")).isEqualTo("a ou la");
        assertThat(MotsAccentues.dictionnaire()).containsEntry("reference", "référence").containsEntry("recu", "reçu")
                .doesNotContainKeys("a", "ou", "valide", "liquide", "date");
    }

    /** Formulaire d'essai : un libellé explicite l'emporte sur celui du nom, clé inchangée. */
    record AvecLibelle(@LibelleChamp("N° de pièce justificative") String numeroPiece, String designation,
                       @LibelleChamp("Ligne choisie") String ligneId) {
    }

    @Test
    @DisplayName("@LibelleChamp : libellé explicite, sur un champ simple comme sur une référence ; clé technique inchangée")
    void libelleExplicite() {
        List<ChampModifiableResponse> champs = DescripteurChamps.pourFormulaire(AvecLibelle.class,
                Map.of("ligneId", ReferenceCible.parId("BUDGET_LIGNE_IMPUTABLE")), Set.of());

        assertThat(champs).extracting(ChampModifiableResponse::cle, ChampModifiableResponse::libelle)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("numeroPiece", "N° de pièce justificative"),
                        org.assertj.core.groups.Tuple.tuple("designation", "Désignation"),
                        org.assertj.core.groups.Tuple.tuple("ligneId", "Ligne choisie"));
    }

    private static boolean suspect(String mot) {
        if (mot.length() < 2 || SANS_ACCENT.contains(mot)) {
            return false;
        }
        if (MotsAccentues.dictionnaire().containsKey(mot)
                || (mot.endsWith("s") && MotsAccentues.dictionnaire().containsKey(mot.substring(0, mot.length() - 1)))) {
            return true;
        }
        return mot.chars().allMatch(c -> c < 128) && SUSPECT.matcher(mot).matches();
    }
}

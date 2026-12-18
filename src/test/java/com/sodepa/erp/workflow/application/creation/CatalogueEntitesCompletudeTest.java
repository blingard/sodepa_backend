package com.sodepa.erp.workflow.application.creation;

import com.sodepa.erp.achats.infrastructure.entities.FournisseurEntity;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AssignableTypeFilter;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Vérifie que les 33 entités métier du catalogue disposent d'un créateur et de
 * références complètes, sans champ auto-généré ni cycle vers {@link WorkflowService}.
 */
class CatalogueEntitesCompletudeTest {

    public record FormulaireAvecCodeAuto(@NonModifiableParCircuit String numeroAuto, String libelle) {
    }

    public record FormulaireAligneeEntiteFournisseur(String code, String raisonSociale) {
    }

    @Test
    @SuppressWarnings("unchecked")
    void toutesLesEntitesMetierSontCreablesAvecChampsEtReferencesCoherentes() throws Exception {
        List<CreateurEntite<?>> createurs = (List<CreateurEntite<?>>) (List<?>) instancierBeans(CreateurEntite.class);
        List<FournisseurReferences> references = instancierBeans(FournisseurReferences.class);

        Set<String> typesReferencesDisponibles = new HashSet<>();
        for (FournisseurReferences ref : references) {
            assertThat(typesReferencesDisponibles.add(ref.type()))
                    .as("FournisseurReferences unique pour %s", ref.type())
                    .isTrue();
        }

        CatalogueEntitesCircuit catalogue = construireCatalogue(createurs, references);

        List<CatalogueEntitesCircuit.EntiteCircuit> metiers = catalogue.lister().stream()
                .filter(e -> !e.speciale())
                .toList();

        assertThat(metiers).hasSize(33);
        assertThat(metiers)
                .allSatisfy(e -> assertThat(catalogue.estCreable(e.code()))
                        .as("L'entité %s (%s) doit être créable", e.code(), e.module())
                        .isTrue());

        for (CreateurEntite<?> c : createurs) {
            assertPasDeDependanceVersWorkflowService(c.getClass());

            Class<?> entiteJpa = catalogue.classeJpa(c.type()).orElse(null);
            List<ChampModifiableResponse> champs = DescripteurChamps.pourFormulaire(
                    c.formulaire(), c.references(), c.champsIgnores(), entiteJpa);

            assertThat(champs)
                    .as("Formulaire non vide pour %s", c.type())
                    .isNotEmpty();

            Set<String> nomsChampsFormulaire = new HashSet<>();
            for (Field f : c.formulaire().getDeclaredFields()) {
                nomsChampsFormulaire.add(f.getName());
            }

            c.references().forEach((champRef, cible) -> {
                assertThat(nomsChampsFormulaire)
                        .as("Champ référence %s déclaré sur %s", champRef, c.formulaire().getSimpleName())
                        .contains(champRef);
                assertThat(typesReferencesDisponibles)
                        .as("FournisseurReferences disponible pour cible %s (champ %s de %s)",
                                cible.type(), champRef, c.type())
                        .contains(cible.type());
            });
        }

        assertChampsExclus(catalogue, "FOURNISSEUR", "code", "motifDoublon");
        assertChampsExclus(catalogue, "PAIE_PERIODE", "code");
        assertChampsExclus(catalogue, "EXPRESSION_BESOIN", "numero");
        assertChampsExclus(catalogue, "MARCHE_DOSSIER", "numeroDossier");
        assertChampsExclus(catalogue, "MARCHE_RECEPTION_PV", "numeroPv");
        assertChampsExclus(catalogue, "EMPLOYE", "matricule");
        assertChampsExclus(catalogue, "BOVIN_NAISSANCE", "matriculeBoucle");
        assertChampsExclus(catalogue, "REGIE_APPROVISIONNEMENT", "numeroDemande");
        assertChampsExclus(catalogue, "REGIE_DEPENSE", "numeroPiece");
        assertChampsExclus(catalogue, "UNITE_ORGANISATIONNELLE", "materializedPath");

        assertChampsExclus(catalogue, "TIERS", "code");
        assertChampsExclus(catalogue, "BANQUE", "code");
        assertChampsPresents(catalogue, "COMPTE", "code");
        assertChampsPresents(catalogue, "JOURNAL", "code");
        assertChampsExclus(catalogue, "IMMOBILISATION", "code");
        assertChampsExclus(catalogue, "POSTE", "codePoste");
        assertChampsExclus(catalogue, "UNITE_ORGANISATIONNELLE", "code");
        assertChampsExclus(catalogue, "USER", "username");
        assertChampsExclus(catalogue, "PROFIL_FONCTIONNEL", "code");
        assertChampsExclus(catalogue, "REGLE_SOD", "codeRegle");

        assertChampsPresents(catalogue, "BUDGET_EXERCICE", "annee");
        assertChampsExclus(catalogue, "BUDGET_NATURE", "code");
        assertChampsExclus(catalogue, "BUDGET_SOURCE_FINANCEMENT", "code");
        assertChampsExclus(catalogue, "BUDGET_NOMENCLATURE", "code");
    }

    @Test
    void descripteurExclutChampsAutoGeneresSurFormulaireEtEntiteJpa() {
        List<ChampModifiableResponse> champsDirect = DescripteurChamps.pourFormulaire(
                FormulaireAvecCodeAuto.class, Map.of(), Set.of(), null);
        assertThat(champsDirect).extracting(ChampModifiableResponse::cle).containsExactly("libelle");

        List<ChampModifiableResponse> champsViaEntite = DescripteurChamps.pourFormulaire(
                FormulaireAligneeEntiteFournisseur.class, Map.of(), Set.of(), FournisseurEntity.class);
        assertThat(champsViaEntite).extracting(ChampModifiableResponse::cle).containsExactly("raisonSociale");
    }

    private static void assertChampsExclus(CatalogueEntitesCircuit catalogue, String type, String... champsInterdits) {
        CreateurEntite<?> c = catalogue.createur(type).orElseThrow();
        Class<?> jpa = catalogue.classeJpa(type).orElse(null);
        List<String> noms = DescripteurChamps.pourFormulaire(c.formulaire(), c.references(), c.champsIgnores(), jpa)
                .stream()
                .map(ChampModifiableResponse::cle)
                .toList();
        assertThat(noms).as("Champs exposés pour %s", type).doesNotContain(champsInterdits);
    }

    private static void assertChampsPresents(CatalogueEntitesCircuit catalogue, String type, String... champsAttendus) {
        CreateurEntite<?> c = catalogue.createur(type).orElseThrow();
        Class<?> jpa = catalogue.classeJpa(type).orElse(null);
        List<String> noms = DescripteurChamps.pourFormulaire(c.formulaire(), c.references(), c.champsIgnores(), jpa)
                .stream()
                .map(ChampModifiableResponse::cle)
                .toList();
        assertThat(noms).as("Champs attendus pour %s", type).contains(champsAttendus);
    }

    private static void assertPasDeDependanceVersWorkflowService(Class<?> classe) {
        for (Constructor<?> ctor : classe.getDeclaredConstructors()) {
            for (Class<?> param : ctor.getParameterTypes()) {
                assertThat(WorkflowService.class.isAssignableFrom(param))
                        .as("%s ne doit pas injecter WorkflowService (cycle Spring)", classe.getSimpleName())
                        .isFalse();
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> List<T> instancierBeans(Class<T> type) throws Exception {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AssignableTypeFilter(type));
        List<T> instances = new ArrayList<>();
        Map<String, Class<?>> seen = new HashMap<>();
        for (BeanDefinition bd : scanner.findCandidateComponents("com.sodepa.erp")) {
            Class<?> clazz = Class.forName(bd.getBeanClassName());
            String sourcePath = clazz.getProtectionDomain().getCodeSource().getLocation().getPath();
            if (sourcePath.contains("test-classes") || seen.put(clazz.getName(), clazz) != null) {
                continue;
            }
            Constructor<?> ctor = clazz.getDeclaredConstructors()[0];
            ctor.setAccessible(true);
            Object[] args = new Object[ctor.getParameterCount()];
            Class<?>[] paramTypes = ctor.getParameterTypes();
            for (int i = 0; i < paramTypes.length; i++) {
                args[i] = mock(paramTypes[i], Mockito.RETURNS_DEFAULTS);
            }
            instances.add((T) ctor.newInstance(args));
        }
        return instances;
    }

    @SuppressWarnings("unchecked")
    private static CatalogueEntitesCircuit construireCatalogue(
            List<CreateurEntite<?>> createurs,
            List<FournisseurReferences> references) {
        ObjectProvider<CreateurEntite<?>> createursProvider = mock(ObjectProvider.class);
        ObjectProvider<FournisseurReferences> refsProvider = mock(ObjectProvider.class);
        when(createursProvider.orderedStream()).thenAnswer(inv -> createurs.stream());
        when(refsProvider.orderedStream()).thenAnswer(inv -> references.stream());
        return new CatalogueEntitesCircuit(createursProvider, refsProvider);
    }
}

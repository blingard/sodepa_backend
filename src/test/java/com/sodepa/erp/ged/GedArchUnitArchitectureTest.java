package com.sodepa.erp.ged;

import com.sodepa.erp.ged.core.presentation.rest.GedPublicPortalController;
import com.sodepa.erp.ged.core.presentation.rest.GedPublicSearchController;
import com.sodepa.erp.ged.core.presentation.rest.GedPublicVerifyController;
import com.sodepa.erp.ged.core.presentation.rest.GedWopiHostController;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.Set;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@DisplayName("GED Lot 6 — Garde-fous ArchUnit d'isolation hexagonale et sécurité REST")
class GedArchUnitArchitectureTest {

    private static final JavaClasses GED_MAIN_CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.sodepa.erp.ged");

    private static final Set<String> NON_PREAUTHORIZED_REST_CONTROLLERS = Set.of(
            GedPublicPortalController.class.getName(),
            GedPublicSearchController.class.getName(),
            GedPublicVerifyController.class.getName(),
            GedWopiHostController.class.getName()
    );

    @Test
    @DisplayName("ArchUnit : com.sodepa.erp.ged.core.. n'importe ni ne dépend d'aucune classe com.sodepa.erp.* externe au noyau")
    void gedCoreMustBeStrictlyIsolatedFromHostDomain() {
        noClasses()
                .that().resideInAPackage("com.sodepa.erp.ged.core..")
                .should().dependOnClassesThat(
                        DescribedPredicate.describe("dans com.sodepa.erp.* hors com.sodepa.erp.ged.core..",
                                jc -> jc.getPackageName().startsWith("com.sodepa.erp.")
                                        && !jc.getPackageName().startsWith("com.sodepa.erp.ged.core")))
                .because("Le socle ged.core doit rester extractible sous forme de ged-spring-boot-starter autonome via ses Ports SPI.")
                .check(GED_MAIN_CLASSES);
    }

    @Test
    @DisplayName("ArchUnit : le domaine pur ged.core.domain ne dépend ni de l'application, ni de l'infrastructure JPA/Web")
    void domainLayerRemainsFreeOfApplicationInfrastructureAndWeb() {
        noClasses()
                .that().resideInAPackage("com.sodepa.erp.ged.core.domain..")
                .should().dependOnClassesThat(
                        resideInAPackage("com.sodepa.erp.ged.core.application..")
                                .or(resideInAPackage("com.sodepa.erp.ged.core.infrastructure.."))
                                .or(resideInAPackage("com.sodepa.erp.ged.core.presentation.."))
                                .or(resideInAPackage("jakarta.persistence.."))
                                .or(resideInAPackage("org.springframework.web..")))
                .check(GED_MAIN_CLASSES);
    }

    @Test
    @DisplayName("ArchUnit : les ports SPI ne dépendent jamais des implémentations infrastructure ou présentation")
    void spiPortsDoNotDependOnInfrastructureOrPresentation() {
        noClasses()
                .that().resideInAPackage("com.sodepa.erp.ged.core.spi..")
                .should().dependOnClassesThat(
                        resideInAPackage("com.sodepa.erp.ged.core.infrastructure..")
                                .or(resideInAPackage("com.sodepa.erp.ged.core.presentation.."))
                                .or(resideInAPackage("com.sodepa.erp.ged.adapters..")))
                .check(GED_MAIN_CLASSES);
    }

    @Test
    @DisplayName("ArchUnit : chaque endpoint privé REST de ged.core déclare explicitement @PreAuthorize")
    void allPrivateGedRestEndpointsRequirePreAuthorize() {
        methods()
                .that().areDeclaredInClassesThat(
                        DescribedPredicate.describe("contrôleurs privés ged.core.presentation.rest",
                                jc -> jc.getPackageName().startsWith("com.sodepa.erp.ged.core.presentation.rest")
                                        && !NON_PREAUTHORIZED_REST_CONTROLLERS.contains(jc.getName())))
                .and(DescribedPredicate.describe("méthode annotée Mapping HTTP", GedArchUnitArchitectureTest::isHttpMappingMethod))
                .should().beAnnotatedWith(PreAuthorize.class)
                .because("Toute route privée GED/GEC/SAE doit porter sa permission dédiée conforme à CouvertureDesRoutesTest.")
                .check(GED_MAIN_CLASSES);
    }

    private static boolean isHttpMappingMethod(JavaMethod method) {
        return method.isAnnotatedWith(GetMapping.class)
                || method.isAnnotatedWith(PostMapping.class)
                || method.isAnnotatedWith(PutMapping.class)
                || method.isAnnotatedWith(DeleteMapping.class)
                || method.isAnnotatedWith(PatchMapping.class)
                || method.isAnnotatedWith(RequestMapping.class);
    }
}

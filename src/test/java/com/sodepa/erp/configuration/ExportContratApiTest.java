package com.sodepa.erp.configuration;

import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.core.util.Separators;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.DependencyDescriptor;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.ContextAnnotationAutowireCandidateResolver;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.type.classreading.MetadataReader;
import org.springframework.core.type.classreading.MetadataReaderFactory;
import org.springframework.core.type.filter.TypeFilter;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.WebApplicationContext;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Exporte le contrat OpenAPI de l'API, tel que le sert {@code GET /v3/api-docs},
 * dans le fichier nommé par la propriété système {@code sodepa.export.api} :
 * c'est le {@code api.json} dont le frontend tire ses types. Sans la
 * propriété, le test est ignoré.
 *
 * <pre>./mvnw test -Dtest=ExportContratApiTest -Dsodepa.export.api=C:/chemin/api.json</pre>
 *
 * <p>L'application complète exige Keycloak, Redis, RabbitMQ, ClickHouse… (voir
 * {@link com.sodepa.erp.support.PostgresIntegrationTest}). Le contrat ne
 * dépend que des contrôleurs : le contexte ne contient que la couche web
 * (Spring MVC, Jackson, springdoc), les contrôleurs, leur gestionnaire
 * d'erreurs et {@link OpenApiConfig} ; les services dont les contrôleurs
 * dépendent sont des doublures, jamais appelées.</p>
 */
@EnabledIfSystemProperty(named = ExportContratApiTest.PROPRIETE, matches = ".+")
@SpringBootTest(classes = ExportContratApiTest.CoucheWeb.class, webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                "PROFILE=integration",
                "server.port=8082",
                "springdoc.api-docs.enabled=true",
                "springdoc.api-docs.path=/v3/api-docs",
                "springdoc.swagger-ui.enabled=false",
                "spring.main.allow-bean-definition-overriding=true",
        })
@ContextConfiguration(initializers = ExportContratApiTest.DoubluresDesServices.class)
class ExportContratApiTest {

    static final String PROPRIETE = "sodepa.export.api";

    /** Port du backend en développement : l'URL du serveur que le contrat annonce. */
    private static final int PORT = 8082;

    @ComponentScan(basePackages = "com.sodepa.erp", useDefaultFilters = false, includeFilters = {
            @ComponentScan.Filter(RestController.class),
            @ComponentScan.Filter(RestControllerAdvice.class),
            @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = OpenApiConfig.class)},
            excludeFilters = @ComponentScan.Filter(type = FilterType.CUSTOM, classes = ClassesDeTest.class))
    @ImportAutoConfiguration({
            org.springframework.boot.webmvc.autoconfigure.DispatcherServletAutoConfiguration.class,
            org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration.class,
            org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration.class,
            org.springframework.boot.http.converter.autoconfigure.HttpMessageConvertersAutoConfiguration.class,
            org.springdoc.core.configuration.SpringDocConfiguration.class,
            org.springdoc.core.properties.SpringDocConfigProperties.class,
            org.springdoc.core.configuration.SpringDocPageableConfiguration.class,
            org.springdoc.core.configuration.SpringDocSortConfiguration.class,
            org.springdoc.core.configuration.SpringDocSpecPropertiesConfiguration.class,
            org.springdoc.webmvc.core.configuration.SpringDocWebMvcConfiguration.class,
    })
    static class CoucheWeb {
    }

    /**
     * Écarte les contrôleurs déclarés dans les tests (ceux qui éprouvent la
     * lecture d'un corps JSON, par exemple) : le balayage les voit comme les
     * autres, et leurs routes partaient dans le contrat du frontend.
     */
    static class ClassesDeTest implements TypeFilter {
        @Override
        public boolean match(MetadataReader lecteur, MetadataReaderFactory fabrique) throws IOException {
            return lecteur.getResource().getURL().getPath().contains("/test-classes/");
        }
    }

    /**
     * Les dépendances des contrôleurs que le contexte ne fournit pas (services,
     * dépôts, clients) sont remplacées par des doublures Mockito.
     */
    static class DoubluresDesServices implements ApplicationContextInitializer<GenericApplicationContext> {
        @Override
        public void initialize(GenericApplicationContext contexte) {
            DefaultListableBeanFactory fabrique = contexte.getDefaultListableBeanFactory();
            fabrique.setAutowireCandidateResolver(new ContextAnnotationAutowireCandidateResolver() {
                @Override
                public Object getLazyResolutionProxyIfNecessary(DependencyDescriptor descripteur, String demandeur) {
                    Object paresseux = super.getLazyResolutionProxyIfNecessary(descripteur, demandeur);
                    if (paresseux != null || !aDoubler(fabrique, descripteur, demandeur)) {
                        return paresseux;
                    }
                    return Mockito.mock(descripteur.getDependencyType());
                }
            });
        }

        private static boolean aDoubler(DefaultListableBeanFactory fabrique, DependencyDescriptor d, String demandeur) {
            if (demandeur == null || !fabrique.containsBeanDefinition(demandeur)) {
                return false;
            }
            Class<?> classeDemandeur = fabrique.getType(demandeur);
            Class<?> type = d.getDependencyType();
            if (classeDemandeur == null || !classeDemandeur.getName().startsWith("com.sodepa.erp.")
                    || d.getAnnotation(Value.class) != null || type.isPrimitive() || type.isArray()
                    || type == String.class || java.util.Collection.class.isAssignableFrom(type)
                    || java.util.Map.class.isAssignableFrom(type)) {
                return false;
            }
            return type.getName().startsWith("com.sodepa.erp.")
                    || fabrique.getBeanNamesForType(type, true, false).length == 0;
        }
    }

    @Autowired
    private WebApplicationContext contexte;

    @Test
    @DisplayName("GET /v3/api-docs est écrit, indenté, dans le fichier désigné par sodepa.export.api")
    void exporter() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(contexte).build();
        String brut = mvc.perform(get("/v3/api-docs").with(requete -> {
                    requete.setServerPort(PORT);
                    return requete;
                }))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        ObjectMapper json = new ObjectMapper();
        JsonNode contrat = json.readTree(brut);
        assertThat(contrat.path("openapi").asText()).as(brut.length() > 500 ? brut.substring(0, 500) : brut).startsWith("3.");
        assertThat(contrat.path("paths").size()).as("routes du contrat").isGreaterThan(300);
        assertThat(contrat.path("paths").properties()).as("routes des contrôleurs de test")
                .noneMatch(route -> route.getKey().startsWith("/essai/"));

        DefaultIndenter indentation = new DefaultIndenter("  ", "\n");
        DefaultPrettyPrinter mise = new DefaultPrettyPrinter()
                .withSeparators(Separators.createDefaultInstance()
                        .withObjectFieldValueSpacing(Separators.Spacing.AFTER));
        mise.indentObjectsWith(indentation);
        mise.indentArraysWith(indentation);
        Path fichier = Path.of(System.getProperty(PROPRIETE));
        if (fichier.getParent() != null) {
            Files.createDirectories(fichier.getParent());
        }
        Files.writeString(fichier, json.writer(mise).writeValueAsString(contrat) + "\n", StandardCharsets.UTF_8);
    }
}

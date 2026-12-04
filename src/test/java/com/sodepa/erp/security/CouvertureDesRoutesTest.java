package com.sodepa.erp.security;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Couverture des routes (lot 4 du plan de contrôle d'accès) : chaque route
 * exige <strong>une</strong> permission, nommée par
 * {@code @PreAuthorize("hasAuthority('X')")} sur la méthode ou sa classe.
 * <p>
 * Les écarts d'aujourd'hui sont inscrits dans trois listes, sous
 * {@code src/test/resources/controle-acces/} :
 * </p>
 * <ul>
 *   <li>{@code routes-publiques.txt} : routes ouvertes à dessein (connexion,
 *   données de la personne connectée), chacune avec sa raison ;</li>
 *   <li>{@code routes-plusieurs-permissions.txt} : routes qui acceptent
 *   plusieurs permissions (« A ou B ») ;</li>
 *   <li>{@code routes-sans-annotation.txt} : routes sans {@code @PreAuthorize},
 *   dont le contrôle, s'il existe, est dans le service ou l'adaptateur et
 *   reste à vérifier.</li>
 * </ul>
 * <p>
 * Les deux dernières ne peuvent que <strong>diminuer</strong> : une route
 * nouvelle qui n'exige pas une seule permission fait échouer le test, et une
 * ligne devenue inutile (route corrigée ou disparue) aussi, pour que la liste
 * mesure toujours l'avancement réel. Chaque PR du lot 3 retire les lignes de
 * son domaine.
 * </p>
 * <p>
 * Une route se note « VERBE /chemin », suivi des types acceptés entre
 * crochets quand la méthode les restreint ; le reste de la ligne, après
 * « # », est un commentaire.
 * </p>
 * <p>
 * L'état complet est écrit à chaque passage dans
 * {@code target/controle-acces/}, sous la même forme que les listes, pour les
 * mettre à jour sans le recopier à la main.
 * </p>
 */
class CouvertureDesRoutesTest {

    private static final Pattern UNE_PERMISSION = Pattern.compile("hasAuthority\\('[A-Z0-9_]+'\\)");
    private static final Path ETAT = Path.of("target/controle-acces");

    /** Une route : verbe et chemin, puis la méthode Java et l'expression qui la protège. */
    record Route(String cle, String methode, String expression) {
        String ligne() {
            return cle + "  # " + methode + (expression == null ? "" : " — " + expression);
        }
    }

    private static List<Route> routes;

    @BeforeAll
    static void recenser() throws Exception {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        routes = new ArrayList<>();
        for (BeanDefinition definition : scanner.findCandidateComponents("com.sodepa.erp")) {
            Class<?> controleur = Class.forName(definition.getBeanClassName());
            RequestMapping racine = AnnotatedElementUtils.findMergedAnnotation(controleur, RequestMapping.class);
            String[] prefixes = racine == null || chemins(racine).length == 0 ? new String[]{""} : chemins(racine);
            PreAuthorize surClasse = AnnotatedElementUtils.findMergedAnnotation(controleur, PreAuthorize.class);
            for (Method methode : controleur.getDeclaredMethods()) {
                RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(methode, RequestMapping.class);
                if (mapping == null || !Modifier.isPublic(methode.getModifiers()) || methode.isSynthetic()) {
                    continue;
                }
                PreAuthorize surMethode = AnnotatedElementUtils.findMergedAnnotation(methode, PreAuthorize.class);
                PreAuthorize effective = surMethode != null ? surMethode : surClasse;
                String verbes = mapping.method().length == 0 ? "ANY"
                        : Arrays.stream(mapping.method()).map(RequestMethod::name).sorted().collect(Collectors.joining(","));
                String[] suffixes = chemins(mapping).length == 0 ? new String[]{""} : chemins(mapping);
                // Deux méthodes peuvent servir le même chemin selon le type du corps (JSON, multipart).
                String types = mapping.consumes().length == 0 ? ""
                        : " [" + String.join(",", new TreeSet<>(Arrays.asList(mapping.consumes()))) + "]";
                for (String prefixe : prefixes) {
                    for (String suffixe : suffixes) {
                        routes.add(new Route(verbes + " " + joindre(prefixe, suffixe) + types,
                                controleur.getSimpleName() + "." + methode.getName(),
                                effective == null ? null : effective.value()));
                    }
                }
            }
        }
        assertTrue(routes.size() > 300, "recensement incomplet : " + routes.size() + " routes");
        ecrireEtat();
    }

    @Test
    @DisplayName("toute route exige une seule permission, est publique à dessein, ou figure dans une liste d'écarts")
    void chaqueRouteEstCouverte() throws IOException {
        Set<String> publiques = lire("routes-publiques.txt");
        Set<String> plusieurs = lire("routes-plusieurs-permissions.txt");
        Set<String> sansAnnotation = lire("routes-sans-annotation.txt");

        List<String> nonCouvertes = new ArrayList<>();
        for (Route route : routes) {
            boolean couverte = switch (categorie(route)) {
                case "une" -> true;
                case "plusieurs" -> plusieurs.contains(route.cle());
                default -> publiques.contains(route.cle()) || sansAnnotation.contains(route.cle());
            };
            if (!couverte) {
                nonCouvertes.add(route.ligne());
            }
        }
        assertEquals(List.of(), nonCouvertes,
                "routes qui n'exigent pas une seule permission : poser @PreAuthorize(\"hasAuthority('X')\"), "
                        + "ou, pour une route ouverte à dessein, l'inscrire avec sa raison dans routes-publiques.txt");
    }

    @Test
    @DisplayName("les listes d'écarts ne gardent aucune ligne périmée : elles mesurent l'avancement réel")
    void aucuneLignePerimee() throws IOException {
        Map<String, Set<String>> parCategorie = new TreeMap<>();
        for (Route route : routes) {
            parCategorie.computeIfAbsent(categorie(route), c -> new TreeSet<>()).add(route.cle());
        }
        assertEquals(List.of(), perimees(lire("routes-plusieurs-permissions.txt"), parCategorie.get("plusieurs")),
                "routes-plusieurs-permissions.txt : routes corrigées ou disparues, à retirer de la liste");
        Set<String> sans = parCategorie.getOrDefault("sans", Set.of());
        assertEquals(List.of(), perimees(lire("routes-sans-annotation.txt"), sans),
                "routes-sans-annotation.txt : routes annotées ou disparues, à retirer de la liste");
        assertEquals(List.of(), perimees(lire("routes-publiques.txt"), sans),
                "routes-publiques.txt : routes annotées ou disparues, à retirer de la liste");
    }

    @Test
    @DisplayName("une route ne figure que dans une liste à la fois")
    void listesDisjointes() throws IOException {
        Set<String> publiques = lire("routes-publiques.txt");
        Set<String> doublons = lire("routes-sans-annotation.txt").stream().filter(publiques::contains)
                .collect(Collectors.toCollection(TreeSet::new));
        assertEquals(Set.of(), doublons);
    }

    private static String categorie(Route route) {
        if (route.expression() == null) {
            return "sans";
        }
        return UNE_PERMISSION.matcher(route.expression().trim()).matches() ? "une" : "plusieurs";
    }

    private static List<String> perimees(Set<String> liste, Set<String> actuelles) {
        return liste.stream().filter(cle -> actuelles == null || !actuelles.contains(cle)).sorted().toList();
    }

    /** Clés d'une liste : une route par ligne, commentaires après « # » ignorés. */
    private static Set<String> lire(String fichier) throws IOException {
        try (InputStream in = CouvertureDesRoutesTest.class.getResourceAsStream("/controle-acces/" + fichier)) {
            if (in == null) {
                throw new IllegalStateException("liste absente : " + fichier);
            }
            Set<String> cles = new TreeSet<>();
            for (String ligne : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                String cle = ligne.replaceFirst("#.*$", "").trim();
                if (!cle.isEmpty() && !cles.add(cle)) {
                    throw new IllegalStateException(fichier + " : ligne en double " + cle);
                }
            }
            return cles;
        }
    }

    private static void ecrireEtat() throws IOException {
        Files.createDirectories(ETAT);
        for (String categorie : List.of("une", "plusieurs", "sans")) {
            List<String> lignes = routes.stream().filter(r -> categorie.equals(categorie(r)))
                    .sorted((a, b) -> a.methode().compareTo(b.methode())).map(Route::ligne).toList();
            Files.write(ETAT.resolve("routes-" + categorie + ".txt"), lignes, StandardCharsets.UTF_8);
        }
    }

    private static String[] chemins(RequestMapping mapping) {
        return mapping.path().length > 0 ? mapping.path() : mapping.value();
    }

    private static String joindre(String prefixe, String suffixe) {
        String chemin = ("/" + prefixe + "/" + suffixe).replaceAll("/+", "/");
        return chemin.length() > 1 && chemin.endsWith("/") ? chemin.substring(0, chemin.length() - 1) : chemin;
    }
}

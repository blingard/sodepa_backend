package com.sodepa.erp.budgetaire.plan.application.controle;

import com.sodepa.erp.budgetaire.commun.CodeReferentiel;
import com.sodepa.erp.budgetaire.nomenclature.application.IndicateurCible;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.budgetaire.plan.application.comparaison.ComparateurPlans;
import com.sodepa.erp.budgetaire.plan.application.controle.ContexteControlePlan.ResponsablePlan;
import com.sodepa.erp.budgetaire.plan.application.lecture.ContenuPlanBrut;
import com.sodepa.erp.budgetaire.plan.application.lecture.LigneIndicateurBrute;
import com.sodepa.erp.budgetaire.plan.application.lecture.LignePlanBrute;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SortedSet;
import java.util.stream.Collectors;

/**
 * Contrôles d'un plan de codification lu dans un fichier (US-BUD-106,
 * conception § 6), puis calcul de ses écarts contre l'arbre en vigueur.
 *
 * <p>
 * Tous les contrôles s'exécutent jusqu'au bout : le rapport donne toutes les
 * erreurs d'un coup, pas la première, pour que le chef du budget corrige son
 * fichier en une fois. Les écarts ne se calculent que sur un fichier sans
 * erreur : ils décrivent ce que la validation appliquerait.
 * </p>
 *
 * <p>
 * Le fichier décrit l'état complet voulu du plan : un élément actif absent du
 * fichier sera retiré. C'est pourquoi un parent se cherche dans le fichier, et
 * non dans la base : un parent absent du fichier est un parent retiré, sous
 * lequel aucun enfant ne peut rester actif.
 * </p>
 *
 * <p>
 * Sans base ni Spring : ce qui vient d'ailleurs passe par {@link ContexteControlePlan}.
 * </p>
 */
public final class ControlesPlan {

    public static final String ONGLET_PLAN = "Plan";
    public static final String ONGLET_INDICATEURS = "Indicateurs";

    /** Même plafond que la saisie à l'écran ({@code NomenclatureAdapter}). */
    public static final int INDICATEURS_MAX = 10;

    /** En deçà, un retrait massif est un vrai remaniement, pas un fichier tronqué. */
    static final int SEUIL_ALERTE_RETRAITS = 8;

    private static final int LIBELLE_MAX = 255;
    private static final int DESCRIPTION_MAX = 1000;
    private static final int UNITE_MAX = 30;

    private final ContexteControlePlan contexte;
    private final Map<String, ElementPlan> arbreParCode;
    private final List<ElementPlan> arbre;
    private final List<ErreurPlan> erreurs = new ArrayList<>();
    private final List<ErreurPlan> avertissements = new ArrayList<>();

    private ControlesPlan(List<ElementPlan> arbre, ContexteControlePlan contexte) {
        this.arbre = arbre;
        this.contexte = contexte;
        this.arbreParCode = arbre.stream().collect(Collectors.toMap(ElementPlan::code, e -> e, (a, b) -> a));
    }

    /**
     * @param brut     ce que le lecteur a tiré du fichier
     * @param arbre    arbre en vigueur, éléments désactivés compris
     * @param contexte utilisateurs et usage des éléments par les lignes
     */
    public static RapportPlan controler(ContenuPlanBrut brut, List<ElementPlan> arbre, ContexteControlePlan contexte) {
        if (!brut.erreurs().isEmpty()) {
            return new RapportPlan(brut.erreurs(), List.of(), List.of(), 0, List.of());
        }
        return new ControlesPlan(arbre, contexte).executer(brut);
    }

    /** Une ligne de l'onglet Plan dont les cellules sont valides une à une. */
    private record Candidat(int ligne, NiveauProgrammatique niveau, String code, String codeParent, String libelle,
                            String description, ResponsablePlan responsable) {
    }

    private RapportPlan executer(ContenuPlanBrut brut) {
        if (brut.plan().isEmpty()) {
            erreurs.add(new ErreurPlan(ONGLET_PLAN, null, null, "PLAN_VIDE",
                    "L'onglet Plan ne contient aucun élément."));
            return rapportEnErreur();
        }

        // Codes et niveaux lisibles de tout le fichier, lignes en erreur
        // comprises : un parent dont le libellé manque n'est pas « inconnu »,
        // et un code présent sur une ligne fautive n'est pas « retiré ».
        Map<String, Integer> premiereLigne = new HashMap<>();
        Map<String, NiveauProgrammatique> niveauxDuFichier = new HashMap<>();
        List<Candidat> candidats = new ArrayList<>();
        for (LignePlanBrute ligne : brut.plan()) {
            Candidat candidat = lire(ligne, premiereLigne, niveauxDuFichier);
            if (candidat != null) {
                candidats.add(candidat);
            }
        }
        candidats.forEach(c -> controlerRattachement(c, niveauxDuFichier));

        Map<String, List<IndicateurCible>> indicateurs = indicateurs(brut.indicateurs(), premiereLigne.keySet());
        List<ElementPlan> plan = candidats.stream()
                .map(c -> new ElementPlan(c.code(), c.niveau(), c.codeParent(), c.libelle(), c.description(),
                        c.responsable() == null ? null : c.responsable().id(),
                        c.responsable() == null ? null : c.responsable().login(),
                        indicateurs.getOrDefault(c.code(), List.of()), true, c.ligne()))
                .toList();

        controlerRetraits(premiereLigne.keySet());

        if (!erreurs.isEmpty()) {
            return rapportEnErreur();
        }
        ComparateurPlans.Resultat comparaison = ComparateurPlans.comparer(arbre, plan);
        avertirElementsBudgetesQuiDeviennentParents(comparaison.ecarts(), plan);
        avertirRetraitsNombreux(comparaison.ecarts());
        return new RapportPlan(List.of(), avertissements, comparaison.ecarts(), comparaison.inchanges(), plan);
    }

    // ─── Onglet Plan ────────────────────────────────────────────────────────

    /**
     * Contrôle les cellules d'une ligne une à une.
     *
     * @return la ligne contrôlée, ou {@code null} si une cellule est en erreur
     */
    private Candidat lire(LignePlanBrute l, Map<String, Integer> premiereLigne,
                          Map<String, NiveauProgrammatique> niveauxDuFichier) {
        boolean valide = true;

        NiveauProgrammatique niveau = niveau(l.niveau());
        if (niveau == null) {
            valide = false;
            erreur(ONGLET_PLAN, l.ligne(), "Niveau", "NIVEAU_INVALIDE",
                    l.niveau() == null ? "Indiquez le niveau : programme, action, activité ou tâche."
                            : "« " + l.niveau() + " » n'est pas un niveau : programme, action, activité ou tâche.");
        }

        String code = null;
        try {
            code = CodeReferentiel.valide(l.code());
        } catch (RequeteInvalideException e) {
            valide = false;
            erreur(ONGLET_PLAN, l.ligne(), "Code", "CODE_INVALIDE",
                    l.code() == null ? "Indiquez le code de l'élément." : "« " + l.code() + " » : " + e.getMessage());
        }
        if (code != null) {
            Integer deja = premiereLigne.putIfAbsent(code, l.ligne());
            if (deja != null) {
                valide = false;
                erreur(ONGLET_PLAN, l.ligne(), "Code", "CODE_EN_DOUBLE",
                        "Le code " + code + " figure déjà ligne " + deja + ".");
            } else if (niveau != null) {
                niveauxDuFichier.put(code, niveau);
            }
        }

        String libelle = l.libelle();
        if (libelle == null) {
            valide = false;
            erreur(ONGLET_PLAN, l.ligne(), "Libellé", "LIBELLE_OBLIGATOIRE", "Indiquez le libellé de l'élément.");
        } else if (libelle.length() > LIBELLE_MAX) {
            valide = false;
            erreur(ONGLET_PLAN, l.ligne(), "Libellé", "TEXTE_TROP_LONG",
                    "Le libellé dépasse " + LIBELLE_MAX + " caractères.");
        }
        if (l.description() != null && l.description().length() > DESCRIPTION_MAX) {
            valide = false;
            erreur(ONGLET_PLAN, l.ligne(), "Description", "TEXTE_TROP_LONG",
                    "La description dépasse " + DESCRIPTION_MAX + " caractères.");
        }

        ResponsablePlan responsable = null;
        if (l.responsable() == null) {
            if (niveau == NiveauProgrammatique.PROGRAMME) {
                valide = false;
                erreur(ONGLET_PLAN, l.ligne(), "Responsable", "RESPONSABLE_OBLIGATOIRE",
                        "Désignez le responsable du programme, par son identifiant de connexion.");
            }
        } else {
            Optional<ResponsablePlan> trouve = contexte.responsableActif(l.responsable());
            if (trouve.isEmpty()) {
                valide = false;
                erreur(ONGLET_PLAN, l.ligne(), "Responsable", "RESPONSABLE_INCONNU",
                        "« " + l.responsable() + " » ne désigne pas un utilisateur actif de l'ERP.");
            } else {
                responsable = trouve.get();
            }
        }

        String codeParent = l.codeParent() == null ? null : l.codeParent().toUpperCase(Locale.ROOT);
        return valide ? new Candidat(l.ligne(), niveau, code, codeParent, libelle, l.description(), responsable) : null;
    }

    /**
     * Le parent doit figurer dans le fichier, au niveau juste au-dessus ; un
     * élément existant ne change ni de niveau ni de parent.
     */
    private void controlerRattachement(Candidat c, Map<String, NiveauProgrammatique> niveauxDuFichier) {
        NiveauProgrammatique attendu = c.niveau().niveauParent();
        String phrase = majuscule(c.niveau().avecArticle()) + " se rattache à "
                + (attendu == null ? "" : attendu.avecArticle());
        if (attendu == null) {
            if (c.codeParent() != null) {
                erreur(ONGLET_PLAN, c.ligne(), "Code parent", "PARENT_NIVEAU",
                        "Un programme ne se rattache à aucun parent : videz la colonne Code parent.");
            }
        } else if (c.codeParent() == null) {
            erreur(ONGLET_PLAN, c.ligne(), "Code parent", "PARENT_OBLIGATOIRE", phrase + " : indiquez son code.");
        } else if (!niveauxDuFichier.containsKey(c.codeParent())) {
            erreur(ONGLET_PLAN, c.ligne(), "Code parent", "PARENT_INCONNU",
                    "Le code parent " + c.codeParent() + " ne figure pas dans l'onglet Plan.");
        } else if (niveauxDuFichier.get(c.codeParent()) != attendu) {
            erreur(ONGLET_PLAN, c.ligne(), "Code parent", "PARENT_NIVEAU",
                    phrase + ", pas à " + niveauxDuFichier.get(c.codeParent()).avecArticle()
                            + " (" + c.codeParent() + ").");
        } else if (!c.code().startsWith(c.codeParent())) {
            avertissements.add(new ErreurPlan(ONGLET_PLAN, c.ligne(), "Code", "CODE_HORS_FORME",
                    "Le code " + c.code() + " ne commence pas par celui de son parent, " + c.codeParent()
                            + " : la forme recommandée est " + c.codeParent() + "-…"));
        }

        ElementPlan existant = arbreParCode.get(c.code());
        if (existant != null && (existant.niveau() != c.niveau()
                || !Objects.equals(existant.codeParent(), c.codeParent()))) {
            String place = existant.codeParent() == null ? existant.niveau().avecArticle()
                    : existant.niveau().avecArticle() + " sous " + existant.codeParent();
            erreur(ONGLET_PLAN, c.ligne(), "Code parent", "ELEMENT_DEPLACE",
                    "Dans le plan en vigueur, " + c.code() + " est " + place
                            + " : un élément ne change ni de niveau ni de parent. Pour le déplacer, "
                            + "retirez ce code du fichier et créez l'élément sous un nouveau code.");
        }
    }

    // ─── Onglet Indicateurs ─────────────────────────────────────────────────

    private Map<String, List<IndicateurCible>> indicateurs(List<LigneIndicateurBrute> lignes, Set<String> codes) {
        Map<String, List<IndicateurCible>> parElement = new LinkedHashMap<>();
        Map<String, Map<String, Integer>> libellesVus = new HashMap<>();
        for (LigneIndicateurBrute l : lignes) {
            String code = l.codeElement() == null ? null : l.codeElement().toUpperCase(Locale.ROOT);
            boolean valide = true;
            if (code == null) {
                valide = false;
                erreur(ONGLET_INDICATEURS, l.ligne(), "Code élément", "INDICATEUR_ELEMENT_INCONNU",
                        "Indiquez le code de l'élément suivi.");
            } else if (!codes.contains(code)) {
                valide = false;
                erreur(ONGLET_INDICATEURS, l.ligne(), "Code élément", "INDICATEUR_ELEMENT_INCONNU",
                        "Le code " + code + " ne figure pas dans l'onglet Plan.");
            }
            if (l.libelle() == null || l.libelle().length() > LIBELLE_MAX) {
                valide = false;
                erreur(ONGLET_INDICATEURS, l.ligne(), "Libellé", "INDICATEUR_INVALIDE",
                        "Indiquez ce que l'on mesure, en " + LIBELLE_MAX + " caractères au plus.");
            }
            if (l.unite() == null || l.unite().length() > UNITE_MAX) {
                valide = false;
                erreur(ONGLET_INDICATEURS, l.ligne(), "Unité", "INDICATEUR_INVALIDE",
                        "Indiquez l'unité de la cible (%, têtes, doses…), en " + UNITE_MAX + " caractères au plus.");
            }
            BigDecimal cible = cible(l.cible());
            if (cible == null) {
                valide = false;
                erreur(ONGLET_INDICATEURS, l.ligne(), "Cible", "INDICATEUR_INVALIDE",
                        "La cible doit être un nombre positif ou nul, avec quatre décimales au plus.");
            }
            if (!valide) {
                continue;
            }
            Integer deja = libellesVus.computeIfAbsent(code, k -> new HashMap<>())
                    .putIfAbsent(l.libelle().toLowerCase(Locale.ROOT), l.ligne());
            if (deja != null) {
                erreur(ONGLET_INDICATEURS, l.ligne(), "Libellé", "INDICATEUR_INVALIDE",
                        "« " + l.libelle() + " » est déjà suivi par l'élément " + code + " (ligne " + deja + ").");
                continue;
            }
            List<IndicateurCible> liste = parElement.computeIfAbsent(code, k -> new ArrayList<>());
            if (liste.size() == INDICATEURS_MAX) {
                erreur(ONGLET_INDICATEURS, l.ligne(), "Code élément", "INDICATEUR_INVALIDE",
                        "L'élément " + code + " porte déjà " + INDICATEURS_MAX + " indicateurs : c'est le maximum.");
                continue;
            }
            liste.add(new IndicateurCible(l.libelle(), l.unite(), cible));
        }
        return parElement;
    }

    /**
     * Cible écrite avec une virgule ou un point décimal, espaces de milliers
     * tolérés ; {@code null} si ce n'est pas un nombre positif ou nul à quatre
     * décimales au plus (règle de la saisie à l'écran).
     */
    static BigDecimal cible(String texte) {
        if (texte == null) {
            return null;
        }
        String nombre = texte.replaceAll("[\\s\\u00A0\\u202F]", "").replace(',', '.');
        BigDecimal cible;
        try {
            cible = new BigDecimal(nombre);
        } catch (NumberFormatException e) {
            return null;
        }
        if (cible.signum() < 0 || cible.stripTrailingZeros().scale() > 4 || cible.precision() - cible.scale() > 14) {
            return null;
        }
        return ElementPlan.sansZeros(cible);
    }

    // ─── Retraits et avertissements ─────────────────────────────────────────

    /**
     * Un élément actif absent du fichier sera retiré à la date d'effet : il ne
     * doit porter aucune ligne d'un exercice que le plan gouverne. Les lignes
     * des exercices antérieurs, elles, continuent de s'exécuter (conception, D6).
     */
    private void controlerRetraits(Set<String> codesDuFichier) {
        List<String> retires = arbre.stream()
                .filter(ElementPlan::actif)
                .map(ElementPlan::code)
                .filter(code -> !codesDuFichier.contains(code))
                .toList();
        if (retires.isEmpty()) {
            return;
        }
        Map<String, SortedSet<Integer>> cites = contexte.exercicesGouvernesCitant(retires);
        retires.stream().filter(cites::containsKey).sorted().forEach(code -> erreur(ONGLET_PLAN, null, null,
                "ELEMENT_RETIRE_UTILISE",
                "L'élément " + code + " n'est plus dans le fichier, mais porte des lignes du budget "
                        + annees(cites.get(code)) + " : gardez-le dans le plan, ou retirez d'abord ces lignes."));
    }

    /**
     * Un élément budgété qui reçoit son premier enfant cesse d'être au niveau le
     * plus fin : ses lignes restent, mais il n'en recevra plus.
     */
    private void avertirElementsBudgetesQuiDeviennentParents(List<EcartPlan> ecarts, List<ElementPlan> plan) {
        Set<String> parentsActuels = arbre.stream()
                .filter(ElementPlan::actif)
                .map(ElementPlan::codeParent)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<String, String> parentDuNouveau = plan.stream()
                .filter(e -> e.codeParent() != null)
                .collect(Collectors.toMap(ElementPlan::code, ElementPlan::codeParent));
        Map<String, String> premierEnfant = new LinkedHashMap<>();
        ecarts.stream()
                .filter(e -> e.type() == TypeEcart.CREATION)
                .forEach(e -> {
                    String parent = parentDuNouveau.get(e.code());
                    ElementPlan existant = parent == null ? null : arbreParCode.get(parent);
                    if (existant != null && existant.actif() && !parentsActuels.contains(parent)) {
                        premierEnfant.putIfAbsent(parent, e.code());
                    }
                });
        if (premierEnfant.isEmpty()) {
            return;
        }
        Set<String> budgetes = contexte.budgetesSurExerciceOuvert(premierEnfant.keySet());
        premierEnfant.forEach((parent, enfant) -> {
            if (budgetes.contains(parent)) {
                avertissements.add(new ErreurPlan(ONGLET_PLAN, null, null, "ELEMENT_BUDGETE_DEVIENT_PARENT",
                        "L'élément " + parent + " porte des lignes budgétaires et reçoit son premier élément, "
                                + enfant + " : ses lignes restent, mais il ne pourra plus en recevoir."));
            }
        });
    }

    /** Plus du quart du plan retiré d'un coup : un onglet tronqué se voit tout de suite. */
    private void avertirRetraitsNombreux(List<EcartPlan> ecarts) {
        long actifs = arbre.stream().filter(ElementPlan::actif).count();
        long retraits = ecarts.stream().filter(e -> e.type() == TypeEcart.RETRAIT).count();
        if (actifs >= SEUIL_ALERTE_RETRAITS && retraits * 4 > actifs) {
            avertissements.add(new ErreurPlan(ONGLET_PLAN, null, null, "RETRAITS_NOMBREUX",
                    retraits + " des " + actifs + " éléments actifs seraient retirés : vérifiez que le fichier "
                            + "contient bien tout le plan."));
        }
    }

    // ─── Outils ─────────────────────────────────────────────────────────────

    /** « Activité », « activite », « TÂCHE » : la casse et les accents ne comptent pas. */
    static NiveauProgrammatique niveau(String texte) {
        if (texte == null) {
            return null;
        }
        String normalise = Normalizer.normalize(texte, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT);
        for (NiveauProgrammatique n : NiveauProgrammatique.values()) {
            if (n.name().equals(normalise)) {
                return n;
            }
        }
        return null;
    }

    private RapportPlan rapportEnErreur() {
        List<ErreurPlan> triees = new ArrayList<>(erreurs);
        // Tri stable : par onglet, puis par ligne ; les erreurs sans ligne à la fin de leur onglet.
        triees.sort(Comparator.comparing((ErreurPlan e) -> ONGLET_INDICATEURS.equals(e.onglet()))
                .thenComparing(ErreurPlan::ligne, Comparator.nullsLast(Comparator.naturalOrder())));
        return new RapportPlan(triees, avertissements, List.of(), 0, List.of());
    }

    private void erreur(String onglet, Integer ligne, String colonne, String code, String message) {
        erreurs.add(new ErreurPlan(onglet, ligne, colonne, code, message));
    }

    private static String annees(SortedSet<Integer> annees) {
        List<String> liste = annees.stream().map(String::valueOf).toList();
        if (liste.size() == 1) {
            return liste.get(0);
        }
        return String.join(", ", liste.subList(0, liste.size() - 1)) + " et " + liste.get(liste.size() - 1);
    }

    private static String majuscule(String texte) {
        return Character.toUpperCase(texte.charAt(0)) + texte.substring(1);
    }
}

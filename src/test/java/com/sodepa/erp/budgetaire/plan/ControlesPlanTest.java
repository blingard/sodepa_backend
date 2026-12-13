package com.sodepa.erp.budgetaire.plan;

import com.sodepa.erp.budgetaire.nomenclature.application.IndicateurCible;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.budgetaire.plan.application.controle.ContexteControlePlan;
import com.sodepa.erp.budgetaire.plan.application.controle.ControlesPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.EcartPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.ElementPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.ErreurPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.RapportPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.TypeEcart;
import com.sodepa.erp.budgetaire.plan.application.lecture.ContenuPlanBrut;
import com.sodepa.erp.budgetaire.plan.application.lecture.LigneIndicateurBrute;
import com.sodepa.erp.budgetaire.plan.application.lecture.LignePlanBrute;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.UUID;

import static com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique.ACTION;
import static com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique.ACTIVITE;
import static com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique.PROGRAMME;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Contrôles d'un plan de codification importé (US-BUD-106, conception § 6).
 *
 * <p>
 * Le fichier décrit l'état complet voulu : chaque test part d'un arbre en
 * vigueur et d'un fichier, et regarde le rapport. Tous les contrôles courent
 * jusqu'au bout : un fichier fautif doit rendre toutes ses erreurs d'un coup.
 * </p>
 */
class ControlesPlanTest {

    private static final UUID ID_DIALLO = UUID.fromString("d1a11000-0000-4000-8000-000000000001");
    private static final UUID ID_MBARGA = UUID.fromString("d1a11000-0000-4000-8000-000000000002");

    /** Contexte en mémoire : utilisateurs actifs et lignes budgétaires simulés. */
    private static final class Contexte implements ContexteControlePlan {
        final Map<String, ResponsablePlan> utilisateurs = new HashMap<>(Map.of(
                "a.diallo", new ResponsablePlan(ID_DIALLO, "a.diallo"),
                "j.mbarga", new ResponsablePlan(ID_MBARGA, "j.mbarga")));
        final Map<String, SortedSet<Integer>> cites = new HashMap<>();
        final Set<String> budgetes = new HashSet<>();

        @Override
        public int anneeEffet() {
            return 2027;
        }

        @Override
        public Optional<ResponsablePlan> responsableActif(String login) {
            return Optional.ofNullable(utilisateurs.get(login));
        }

        @Override
        public Map<String, SortedSet<Integer>> exercicesGouvernesCitant(Collection<String> codes) {
            Map<String, SortedSet<Integer>> resultat = new HashMap<>();
            codes.stream().filter(cites::containsKey).forEach(c -> resultat.put(c, cites.get(c)));
            return resultat;
        }

        @Override
        public Set<String> budgetesSurExerciceOuvert(Collection<String> codes) {
            Set<String> resultat = new HashSet<>(codes);
            resultat.retainAll(budgetes);
            return resultat;
        }
    }

    private final Contexte contexte = new Contexte();

    // ─── Fabriques ──────────────────────────────────────────────────────────

    private static LignePlanBrute ligne(int n, String niveau, String code, String parent, String libelle,
                                        String responsable) {
        return new LignePlanBrute(n, niveau, code, parent, libelle, null, responsable);
    }

    private static ElementPlan enVigueur(String code, NiveauProgrammatique niveau, String parent, String libelle,
                                         UUID responsable, boolean actif) {
        return new ElementPlan(code, niveau, parent, libelle, null, responsable,
                responsable == null ? null : (responsable.equals(ID_DIALLO) ? "a.diallo" : "j.mbarga"),
                List.of(), actif, null);
    }

    /** Arbre en vigueur : P01 > P01-A01 > (P01-A01-01, P01-A01-02). */
    private static List<ElementPlan> arbreDeBase() {
        return List.of(
                enVigueur("P01", PROGRAMME, null, "Production animale", ID_DIALLO, true),
                enVigueur("P01-A01", ACTION, "P01", "Santé animale", null, true),
                enVigueur("P01-A01-01", ACTIVITE, "P01-A01", "Vaccination", null, true),
                enVigueur("P01-A01-02", ACTIVITE, "P01-A01", "Déparasitage", null, true));
    }

    /** Le fichier identique à l'arbre de base. */
    private static List<LignePlanBrute> fichierDeBase() {
        return new ArrayList<>(List.of(
                ligne(2, "Programme", "P01", null, "Production animale", "a.diallo"),
                ligne(3, "Action", "P01-A01", "P01", "Santé animale", null),
                ligne(4, "Activité", "P01-A01-01", "P01-A01", "Vaccination", null),
                ligne(5, "Activité", "P01-A01-02", "P01-A01", "Déparasitage", null)));
    }

    private RapportPlan controler(List<LignePlanBrute> plan, List<LigneIndicateurBrute> indicateurs,
                                  List<ElementPlan> arbre) {
        return ControlesPlan.controler(new ContenuPlanBrut(plan, indicateurs, List.of()), arbre, contexte);
    }

    private static List<String> codes(List<ErreurPlan> erreurs) {
        return erreurs.stream().map(ErreurPlan::code).toList();
    }

    // ─── Tests ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("un fichier identique au plan en vigueur : aucun écart, tout inchangé")
    void fichierIdentique() {
        RapportPlan rapport = controler(fichierDeBase(), List.of(), arbreDeBase());

        assertTrue(rapport.valide(), () -> rapport.erreurs().toString());
        assertEquals(List.of(), rapport.ecarts());
        assertEquals(4, rapport.inchanges());
        assertEquals(List.of(), rapport.avertissements());
    }

    @Test
    @DisplayName("les erreurs du lecteur passent telles quelles, sans autre contrôle")
    void erreursDuLecteur() {
        ErreurPlan illisible = ErreurPlan.fichier("FICHIER_ILLISIBLE", "illisible");

        RapportPlan rapport = ControlesPlan.controler(ContenuPlanBrut.illisible(List.of(illisible)),
                arbreDeBase(), contexte);

        assertEquals(List.of(illisible), rapport.erreurs());
        assertEquals(List.of(), rapport.ecarts());
    }

    @Test
    @DisplayName("un onglet Plan vide est refusé : il retirerait tout le plan")
    void planVide() {
        RapportPlan rapport = controler(List.of(), List.of(), arbreDeBase());

        assertEquals(List.of("PLAN_VIDE"), codes(rapport.erreurs()));
    }

    @Nested
    @DisplayName("cellules de l'onglet Plan")
    class Cellules {

        @Test
        @DisplayName("toutes les erreurs d'un fichier sortent d'un coup, triées par ligne")
        void toutesLesErreurs() {
            List<LignePlanBrute> plan = List.of(
                    ligne(2, "Programme", "P01", null, "Production animale", "a.diallo"),
                    ligne(3, "Sous-action", "P01-A01", "P01", "Santé animale", null),
                    ligne(4, "Activité", "P01 A01 01", "P01-A01", "Vaccination", null),
                    ligne(5, "Activité", "P01-A01-02", "P01-A01", null, null),
                    ligne(6, "Programme", "P02", null, "Élevage", null),
                    ligne(7, "Programme", "P03", null, "Pêche", "inconnu"),
                    ligne(8, "Programme", "P01", null, "Doublon", "a.diallo"));

            RapportPlan rapport = controler(plan, List.of(), List.of());

            assertFalse(rapport.valide());
            assertEquals(List.of("NIVEAU_INVALIDE", "CODE_INVALIDE", "LIBELLE_OBLIGATOIRE",
                    "RESPONSABLE_OBLIGATOIRE", "RESPONSABLE_INCONNU", "CODE_EN_DOUBLE"), codes(rapport.erreurs()));
            assertEquals(List.of(3, 4, 5, 6, 7, 8), rapport.erreurs().stream().map(ErreurPlan::ligne).toList());
            assertEquals(List.of(), rapport.ecarts(), "pas d'écarts sur un fichier en erreur");
        }

        @Test
        @DisplayName("le niveau s'écrit sans souci de casse ni d'accents, le code est mis en majuscules")
        void niveauEtCodeNormalises() {
            List<LignePlanBrute> plan = List.of(
                    ligne(2, "PROGRAMME", "p01", null, "Production animale", "a.diallo"),
                    ligne(3, "action", "p01-a01", "p01", "Santé animale", null),
                    ligne(4, "activite", "P01-A01-01", "P01-A01", "Vaccination", null),
                    ligne(5, "ACTIVITÉ", "P01-A01-02", "P01-A01", "Déparasitage", null));

            RapportPlan rapport = controler(plan, List.of(), arbreDeBase());

            assertTrue(rapport.valide(), () -> rapport.erreurs().toString());
            assertEquals(4, rapport.inchanges());
        }

        @Test
        @DisplayName("libellé et description trop longs")
        void textesTropLongs() {
            List<LignePlanBrute> plan = List.of(new LignePlanBrute(2, "Programme", "P01", null, "x".repeat(256),
                    "y".repeat(1001), "a.diallo"));

            RapportPlan rapport = controler(plan, List.of(), List.of());

            assertEquals(List.of("TEXTE_TROP_LONG", "TEXTE_TROP_LONG"), codes(rapport.erreurs()));
        }
    }

    @Nested
    @DisplayName("rattachement")
    class Rattachement {

        @Test
        @DisplayName("parent absent du fichier, parent manquant, parent d'un mauvais niveau, programme avec parent")
        void erreursDeRattachement() {
            List<LignePlanBrute> plan = List.of(
                    ligne(2, "Programme", "P01", null, "Production animale", "a.diallo"),
                    ligne(3, "Programme", "P02", "P01", "Élevage", "a.diallo"),
                    ligne(4, "Action", "P01-A01", null, "Santé animale", null),
                    ligne(5, "Action", "P01-A02", "P09", "Alimentation", null),
                    ligne(6, "Activité", "P01-A03", "P01", "Abreuvement", null));

            RapportPlan rapport = controler(plan, List.of(), List.of());

            assertEquals(List.of("PARENT_NIVEAU", "PARENT_OBLIGATOIRE", "PARENT_INCONNU", "PARENT_NIVEAU"),
                    codes(rapport.erreurs()));
        }

        @Test
        @DisplayName("un code qui ne commence pas par celui de son parent n'est qu'un avertissement")
        void codeHorsForme() {
            List<LignePlanBrute> plan = fichierDeBase();
            plan.add(ligne(6, "Activité", "VACC-03", "P01-A01", "Insémination", null));

            RapportPlan rapport = controler(plan, List.of(), arbreDeBase());

            assertTrue(rapport.valide());
            assertEquals(List.of("CODE_HORS_FORME"), codes(rapport.avertissements()));
            assertEquals(1, rapport.compte(TypeEcart.CREATION));
        }

        @Test
        @DisplayName("un élément existant ne change pas de parent : il faut un nouveau code")
        void elementDeplace() {
            List<ElementPlan> arbre = new ArrayList<>(arbreDeBase());
            arbre.add(enVigueur("P01-A02", ACTION, "P01", "Alimentation", null, true));
            List<LignePlanBrute> plan = fichierDeBase();
            plan.add(ligne(6, "Action", "P01-A02", "P01", "Alimentation", null));
            plan.set(3, ligne(5, "Activité", "P01-A01-02", "P01-A02", "Déparasitage", null));

            RapportPlan rapport = controler(plan, List.of(), arbre);

            assertEquals(List.of("ELEMENT_DEPLACE"), codes(rapport.erreurs()));
            assertEquals(5, rapport.erreurs().get(0).ligne());
        }
    }

    @Nested
    @DisplayName("onglet Indicateurs")
    class Indicateurs {

        @Test
        @DisplayName("les indicateurs valides s'attachent à leur élément, la cible accepte la virgule")
        void indicateursValides() {
            List<LigneIndicateurBrute> indicateurs = List.of(
                    new LigneIndicateurBrute(2, "p01-a01-01", "Taux de couverture", "%", "95,5"),
                    new LigneIndicateurBrute(3, "P01-A01-01", "Têtes vaccinées", "têtes", "12 000"));

            RapportPlan rapport = controler(fichierDeBase(), indicateurs, arbreDeBase());

            assertTrue(rapport.valide(), () -> rapport.erreurs().toString());
            ElementPlan vaccination = rapport.plan().stream().filter(e -> "P01-A01-01".equals(e.code()))
                    .findFirst().orElseThrow();
            assertEquals(List.of(new IndicateurCible("Taux de couverture", "%", new BigDecimal("95.5")),
                    new IndicateurCible("Têtes vaccinées", "têtes", new BigDecimal("12000"))),
                    vaccination.indicateurs());
            EcartPlan ecart = rapport.ecarts().get(0);
            assertEquals(TypeEcart.MODIFICATION, ecart.type());
            assertEquals("indicateurs", ecart.champs().get(0).champ());
        }

        @Test
        @DisplayName("élément inconnu, unité absente, cible négative, libellé en double")
        void indicateursFautifs() {
            List<LigneIndicateurBrute> indicateurs = List.of(
                    new LigneIndicateurBrute(2, "P09", "Taux", "%", "10"),
                    new LigneIndicateurBrute(3, "P01", "Taux", null, "10"),
                    new LigneIndicateurBrute(4, "P01", "Taux", "%", "-1"),
                    new LigneIndicateurBrute(5, "P01", "Taux", "%", "1,23456"),
                    new LigneIndicateurBrute(6, "P01", "Taux", "%", "10"),
                    new LigneIndicateurBrute(7, "P01", "taux", "%", "20"));

            RapportPlan rapport = controler(fichierDeBase(), indicateurs, arbreDeBase());

            assertEquals(List.of("INDICATEUR_ELEMENT_INCONNU", "INDICATEUR_INVALIDE", "INDICATEUR_INVALIDE",
                    "INDICATEUR_INVALIDE", "INDICATEUR_INVALIDE"), codes(rapport.erreurs()));
            assertEquals(List.of(2, 3, 4, 5, 7), rapport.erreurs().stream().map(ErreurPlan::ligne).toList());
        }

        @Test
        @DisplayName("au-delà de dix indicateurs par élément, le onzième est refusé")
        void plafond() {
            List<LigneIndicateurBrute> indicateurs = new ArrayList<>();
            for (int i = 1; i <= ControlesPlan.INDICATEURS_MAX + 1; i++) {
                indicateurs.add(new LigneIndicateurBrute(i + 1, "P01", "Indicateur " + i, "u", "1"));
            }

            RapportPlan rapport = controler(fichierDeBase(), indicateurs, arbreDeBase());

            assertEquals(List.of("INDICATEUR_INVALIDE"), codes(rapport.erreurs()));
            assertEquals(ControlesPlan.INDICATEURS_MAX + 2, rapport.erreurs().get(0).ligne());
        }
    }

    @Nested
    @DisplayName("retraits")
    class Retraits {

        @Test
        @DisplayName("un élément absent du fichier est retiré, un élément désactivé présent est réactivé")
        void retraitEtReactivation() {
            List<ElementPlan> arbre = new ArrayList<>(arbreDeBase());
            arbre.add(enVigueur("P02", PROGRAMME, null, "Pêche", ID_MBARGA, false));
            List<LignePlanBrute> plan = fichierDeBase();
            plan.remove(3);
            plan.add(ligne(6, "Programme", "P02", null, "Pêche", "j.mbarga"));

            RapportPlan rapport = controler(plan, List.of(), arbre);

            assertTrue(rapport.valide(), () -> rapport.erreurs().toString());
            assertEquals(List.of(TypeEcart.REACTIVATION, TypeEcart.RETRAIT),
                    rapport.ecarts().stream().map(EcartPlan::type).toList());
            assertEquals(List.of("P02", "P01-A01-02"), rapport.ecarts().stream().map(EcartPlan::code).toList());
        }

        @Test
        @DisplayName("un élément retiré qui porte des lignes d'un exercice gouverné est une erreur")
        void retraitUtilise() {
            contexte.cites.put("P01-A01-02", new TreeSet<>(List.of(2027, 2028)));
            List<LignePlanBrute> plan = fichierDeBase();
            plan.remove(3);

            RapportPlan rapport = controler(plan, List.of(), arbreDeBase());

            assertEquals(List.of("ELEMENT_RETIRE_UTILISE"), codes(rapport.erreurs()));
            assertTrue(rapport.erreurs().get(0).message().contains("2027 et 2028"),
                    rapport.erreurs().get(0).message());
        }

        @Test
        @DisplayName("un code présent sur une ligne fautive n'est pas compté comme retiré")
        void ligneFautiveNonRetiree() {
            contexte.cites.put("P01-A01-02", new TreeSet<>(List.of(2027)));
            List<LignePlanBrute> plan = fichierDeBase();
            plan.set(3, ligne(5, "Activité", "P01-A01-02", "P01-A01", null, null));

            RapportPlan rapport = controler(plan, List.of(), arbreDeBase());

            assertEquals(List.of("LIBELLE_OBLIGATOIRE"), codes(rapport.erreurs()));
        }

        @Test
        @DisplayName("plus du quart d'un plan d'au moins huit éléments retiré : avertissement")
        void retraitsNombreux() {
            List<ElementPlan> arbre = new ArrayList<>(arbreDeBase());
            for (int i = 3; i <= 6; i++) {
                arbre.add(enVigueur("P01-A01-0" + i, ACTIVITE, "P01-A01", "Activité " + i, null, true));
            }

            RapportPlan rapport = controler(fichierDeBase(), List.of(), arbre);

            assertTrue(rapport.valide());
            assertEquals(4, rapport.compte(TypeEcart.RETRAIT));
            assertEquals(List.of("RETRAITS_NOMBREUX"), codes(rapport.avertissements()));
        }

        @Test
        @DisplayName("un élément budgété qui reçoit son premier enfant : avertissement")
        void elementBudgeteDevientParent() {
            contexte.budgetes.add("P01-A01-01");
            List<LignePlanBrute> plan = fichierDeBase();
            plan.add(ligne(6, "Tâche", "P01-A01-01-T01", "P01-A01-01", "Rappel", null));

            RapportPlan rapport = controler(plan, List.of(), arbreDeBase());

            assertTrue(rapport.valide());
            assertEquals(List.of("ELEMENT_BUDGETE_DEVIENT_PARENT"), codes(rapport.avertissements()));
        }
    }
}

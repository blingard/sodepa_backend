package com.sodepa.erp.budgetaire.plan.application.comparaison;

import com.sodepa.erp.budgetaire.nomenclature.application.IndicateurCible;
import com.sodepa.erp.budgetaire.plan.application.controle.ChampModifie;
import com.sodepa.erp.budgetaire.plan.application.controle.EcartPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.ElementPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.TypeEcart;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Compare deux plans de codification, élément par élément, par leur code.
 *
 * <p>
 * Le code identifie l'élément (conception, D3) : un même code dans les deux
 * plans est le même élément. Sert à l'import (arbre en vigueur contre fichier),
 * au rejeu de la validation, et servira à l'historique (version contre
 * version). Le niveau et le parent ne sont pas comparés : ils ne changent
 * jamais, et l'import refuse un élément déplacé avant d'arriver ici.
 * </p>
 */
public final class ComparateurPlans {

    /** Champ d'un écart dont les valeurs sont des identifiants de connexion. */
    public static final String RESPONSABLE = "responsable";

    /** Ordre du rapport : par type d'écart, puis par code. */
    private static final Comparator<EcartPlan> ORDRE_DU_RAPPORT =
            Comparator.comparing(EcartPlan::type).thenComparing(EcartPlan::code);

    private ComparateurPlans() {
    }

    /**
     * Résultat d'une comparaison.
     *
     * @param ecarts    écarts, dans l'ordre du rapport
     * @param inchanges éléments du nouveau plan identiques au plan de départ
     */
    public record Resultat(List<EcartPlan> ecarts, int inchanges) {

        public Resultat {
            ecarts = List.copyOf(ecarts);
        }
    }

    /**
     * @param depart plan de départ, éléments désactivés compris
     * @param nouveau nouveau plan, complet : un élément actif du départ qui n'y figure pas est retiré
     */
    public static Resultat comparer(List<ElementPlan> depart, List<ElementPlan> nouveau) {
        Map<String, ElementPlan> avant = depart.stream()
                .collect(Collectors.toMap(ElementPlan::code, e -> e, (a, b) -> a, LinkedHashMap::new));
        Set<String> presents = new HashSet<>();
        List<EcartPlan> ecarts = new ArrayList<>();
        int inchanges = 0;

        for (ElementPlan apres : nouveau) {
            presents.add(apres.code());
            ElementPlan existant = avant.get(apres.code());
            if (existant == null) {
                ecarts.add(new EcartPlan(TypeEcart.CREATION, apres.code(), apres.niveau(), apres.libelle(), List.of()));
                continue;
            }
            List<ChampModifie> champs = differences(existant, apres);
            if (!existant.actif()) {
                ecarts.add(new EcartPlan(TypeEcart.REACTIVATION, apres.code(), apres.niveau(), apres.libelle(), champs));
            } else if (!champs.isEmpty()) {
                ecarts.add(new EcartPlan(TypeEcart.MODIFICATION, apres.code(), apres.niveau(), apres.libelle(), champs));
            } else {
                inchanges++;
            }
        }
        for (ElementPlan existant : depart) {
            if (existant.actif() && !presents.contains(existant.code())) {
                ecarts.add(new EcartPlan(TypeEcart.RETRAIT, existant.code(), existant.niveau(), existant.libelle(),
                        List.of()));
            }
        }
        ecarts.sort(ORDRE_DU_RAPPORT);
        return new Resultat(ecarts, inchanges);
    }

    /** Champs modifiables qui diffèrent, dans l'ordre de la fiche. */
    private static List<ChampModifie> differences(ElementPlan avant, ElementPlan apres) {
        List<ChampModifie> champs = new ArrayList<>();
        if (!Objects.equals(avant.libelle(), apres.libelle())) {
            champs.add(new ChampModifie("libelle", avant.libelle(), apres.libelle()));
        }
        if (!Objects.equals(avant.description(), apres.description())) {
            champs.add(new ChampModifie("description", avant.description(), apres.description()));
        }
        if (!Objects.equals(avant.responsableId(), apres.responsableId())) {
            champs.add(new ChampModifie(RESPONSABLE, avant.responsableLogin(), apres.responsableLogin()));
        }
        if (!memesIndicateurs(avant.indicateurs(), apres.indicateurs())) {
            champs.add(new ChampModifie("indicateurs", enTexte(avant.indicateurs()), enTexte(apres.indicateurs())));
        }
        return champs;
    }

    /** Mêmes indicateurs, dans le même ordre, cibles comparées en valeur (95 = 95,0000). */
    public static boolean memesIndicateurs(List<IndicateurCible> a, List<IndicateurCible> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            IndicateurCible x = a.get(i);
            IndicateurCible y = b.get(i);
            if (!x.libelle().equals(y.libelle()) || !x.unite().equals(y.unite())
                    || x.cible().compareTo(y.cible()) != 0) {
                return false;
            }
        }
        return true;
    }

    /** « Taux de couverture : 95 % ; Têtes vaccinées : 12000 têtes », ou {@code null} s'il n'y en a pas. */
    static String enTexte(List<IndicateurCible> indicateurs) {
        if (indicateurs.isEmpty()) {
            return null;
        }
        return indicateurs.stream()
                .map(i -> i.libelle() + " : " + ElementPlan.sansZeros(i.cible()).toPlainString() + " " + i.unite())
                .collect(Collectors.joining(" ; "));
    }
}

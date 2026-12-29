package com.sodepa.erp.budgetaire.plan.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.plan.application.comparaison.ComparateurPlans;
import com.sodepa.erp.budgetaire.plan.application.controle.EcartPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.ElementPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.TypeEcart;
import com.sodepa.erp.budgetaire.plan.application.inputs.ComparerPlansInput;
import com.sodepa.erp.budgetaire.plan.application.outputs.ComparaisonPlanOutput;
import com.sodepa.erp.budgetaire.plan.application.outputs.NoeudPlanOutput;
import com.sodepa.erp.budgetaire.plan.application.outputs.TotauxPlanOutput;
import com.sodepa.erp.budgetaire.plan.application.outputs.VersionPlanDetailOutput;
import com.sodepa.erp.budgetaire.plan.application.outputs.VersionPlanOutput;
import com.sodepa.erp.budgetaire.plan.infrastructure.entities.PlanVersionEntity;
import com.sodepa.erp.budgetaire.plan.infrastructure.repo.PlanVersionElementRepository;
import com.sodepa.erp.budgetaire.plan.infrastructure.repo.PlanVersionRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Lecture des versions du plan de codification (US-BUD-106) : la liste, le
 * contenu d'une version, les différences entre deux versions.
 *
 * <p>
 * Une version se relit depuis son instantané, jamais depuis l'arbre : elle dit
 * ce qui a été signé, même après des corrections à l'écran. L'écart entre la
 * version en vigueur et l'arbre du jour se lit en comparant sans version
 * d'arrivée ; il sera repris à la prochaine campagne.
 * </p>
 */
@Service
@RequiredArgsConstructor
public class HistoriquePlansAdapter {

    private final UtilsService utilsService;
    private final CircuitReferentielBudgetaire circuit;
    private final PlanCodificationAdapter plans;
    private final PlanVersionRepository versionRepository;
    private final PlanVersionElementRepository instantaneRepository;
    private final Clock horloge;

    /** Toutes les versions, rejetées comprises, de la plus lointaine date d'effet à la plus ancienne. */
    @Transactional(readOnly = true)
    public PageRecord<VersionPlanOutput> lister(Pageable pageable) {
        utilsService.hasPermission(Permissions.GET_BUDGET_NOMENCLATURE_INFO);

        Page<PlanVersionEntity> versions = versionRepository.findAll(CircuitReferentielBudgetaire.page(pageable,
                Sort.by(Sort.Order.desc("dateEffet"), Sort.Order.desc("numero"))));
        NomsActeurs noms = circuit.noms(versions.stream().flatMap(HistoriquePlansAdapter::acteurs));
        LocalDate aujourdhui = LocalDate.now(horloge);
        UUID enVigueur = plans.versionEnVigueur(aujourdhui);
        return CircuitReferentielBudgetaire.versPageRecord(versions.map(v -> VersionPlanOutput.depuis(v,
                PlanCodificationAdapter.statut(v, enVigueur, aujourdhui), noms)));
    }

    /** Une version et l'arbre qu'elle a signé, dans l'ordre des codes. */
    @Transactional(readOnly = true)
    public VersionPlanDetailOutput consulter(UUID versionId) {
        utilsService.hasPermission(Permissions.GET_BUDGET_NOMENCLATURE_INFO);

        VersionPlanOutput version = enTete(plans.trouver(versionId));
        List<ElementPlan> elements = contenu(versionId);
        NomsActeurs responsables = circuit.noms(elements.stream().map(HistoriquePlansAdapter::responsable));
        return new VersionPlanDetailOutput(version, arbre(elements, responsables));
    }

    /**
     * Différences entre deux versions, ou entre une version et la nomenclature
     * du jour. Une version rejetée se compare aussi : c'est ce qui explique
     * son rejet.
     */
    @Transactional(readOnly = true)
    public ComparaisonPlanOutput comparer(ComparerPlansInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_NOMENCLATURE_INFO);

        if (input.de() == null) {
            throw new RequeteInvalideException("VERSION_OBLIGATOIRE", "Indiquez la version de départ.");
        }
        if (input.de().equals(input.a())) {
            throw new RequeteInvalideException("VERSIONS_IDENTIQUES", "Choisissez deux versions différentes.");
        }
        VersionPlanOutput de = enTete(plans.trouver(input.de()));
        VersionPlanOutput a = input.a() == null ? null : enTete(plans.trouver(input.a()));
        List<ElementPlan> arrivee = input.a() != null ? contenu(input.a())
                : plans.arbreEnVigueur().stream().filter(ElementPlan::actif).toList();
        ComparateurPlans.Resultat resultat = ComparateurPlans.comparer(contenu(input.de()), arrivee);
        return new ComparaisonPlanOutput(de, a, totaux(resultat), plans.nommerResponsables(resultat.ecarts()));
    }

    private VersionPlanOutput enTete(PlanVersionEntity version) {
        LocalDate aujourdhui = LocalDate.now(horloge);
        return VersionPlanOutput.depuis(version, PlanCodificationAdapter.statut(version,
                plans.versionEnVigueur(aujourdhui), aujourdhui), circuit.noms(acteurs(version)));
    }

    private static Stream<String> acteurs(PlanVersionEntity v) {
        return Stream.of(v.getSoumisPar(), v.getValidePar()).filter(Objects::nonNull);
    }

    private List<ElementPlan> contenu(UUID versionId) {
        return instantaneRepository.findByVersionIdOrderByLigneFichierAsc(versionId).stream()
                .map(PlanCodificationAdapter::versElementPlan).toList();
    }

    private static TotauxPlanOutput totaux(ComparateurPlans.Resultat r) {
        Map<TypeEcart, Long> parType = r.ecarts().stream()
                .collect(Collectors.groupingBy(EcartPlan::type, Collectors.counting()));
        return new TotauxPlanOutput(nombre(parType, TypeEcart.CREATION), nombre(parType, TypeEcart.MODIFICATION),
                nombre(parType, TypeEcart.REACTIVATION), nombre(parType, TypeEcart.RETRAIT), r.inchanges());
    }

    private static int nombre(Map<TypeEcart, Long> parType, TypeEcart type) {
        return parType.getOrDefault(type, 0L).intValue();
    }

    private static String responsable(ElementPlan e) {
        return e.responsableId() == null ? null : e.responsableId().toString();
    }

    private static List<NoeudPlanOutput> arbre(List<ElementPlan> elements, NomsActeurs responsables) {
        Map<String, List<ElementPlan>> parParent = new HashMap<>();
        elements.stream().sorted(Comparator.comparing(ElementPlan::code)).forEach(e ->
                parParent.computeIfAbsent(e.codeParent() == null ? "" : e.codeParent(), k -> new ArrayList<>()).add(e));
        return enfants("", parParent, responsables);
    }

    private static List<NoeudPlanOutput> enfants(String parent, Map<String, List<ElementPlan>> parParent,
                                                 NomsActeurs responsables) {
        return parParent.getOrDefault(parent, List.of()).stream()
                .map(e -> new NoeudPlanOutput(e.code(), e.libelle(), e.description(), e.niveau(), e.responsableLogin(),
                        responsables.de(responsable(e)), e.indicateurs(),
                        enfants(e.code(), parParent, responsables)))
                .toList();
    }
}

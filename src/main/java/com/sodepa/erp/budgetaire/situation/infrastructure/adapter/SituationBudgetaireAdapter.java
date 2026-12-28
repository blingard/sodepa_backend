package com.sodepa.erp.budgetaire.situation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.BudgetaireConfiguration;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.export.ColonneExport;
import com.sodepa.erp.budgetaire.commun.export.ColonneExport.NatureColonne;
import com.sodepa.erp.budgetaire.commun.export.ExportTableaux;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.export.TableauExport;
import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.BrancheNomenclature;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.NatureBudgetaireEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.repo.NatureBudgetaireRepository;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo.ElementProgrammatiqueRepository;
import com.sodepa.erp.budgetaire.situation.application.AxeSituation;
import com.sodepa.erp.budgetaire.situation.application.inputs.ExporterSituationInput;
import com.sodepa.erp.budgetaire.situation.application.inputs.SituationInput;
import com.sodepa.erp.budgetaire.situation.application.outputs.GroupeSituationOutput;
import com.sodepa.erp.budgetaire.situation.application.outputs.MontantsSituation;
import com.sodepa.erp.budgetaire.situation.application.outputs.SituationOutput;
import com.sodepa.erp.budgetaire.source.infrastructure.entities.SourceFinancementEntity;
import com.sodepa.erp.budgetaire.source.infrastructure.repo.SourceFinancementRepository;
import com.sodepa.erp.budgetaire.structure.infrastructure.entities.StructureBudgetaireEntity;
import com.sodepa.erp.budgetaire.structure.infrastructure.repo.StructureBudgetaireRepository;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Budget par axe et situation d'exécution (US-BUD-110, US-BUD-224, F-BUD-019).
 *
 * <p>
 * Tout part des lignes : elles sont lues une fois, avec leurs compteurs, puis
 * regroupées en mémoire. Un total est donc toujours la somme exacte de ses
 * lignes, quel que soit l'axe, et rien n'est précalculé : un bon d'engagement
 * enregistré à l'instant figure dans la lecture suivante. Un exercice compte
 * quelques centaines de lignes.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SituationBudgetaireAdapter {

    private static final DateTimeFormatter EDITION = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm");
    private static final String SANS_SOURCE = "Sans source de financement";

    private final LigneBudgetaireRepository ligneRepository;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final ElementProgrammatiqueRepository elementRepository;
    private final NatureBudgetaireRepository natureRepository;
    private final SourceFinancementRepository sourceRepository;
    private final StructureBudgetaireRepository structureRepository;
    private final UniteOrganisationnelleRepository uniteRepository;
    private final BrancheNomenclature branche;
    private final PerimetreBudgetaire perimetre;
    private final CircuitReferentielBudgetaire circuit;
    private final ExportTableaux export;
    private final UtilsService utilsService;
    private final Clock horloge;

    /** Une ligne et ses compteurs, comme les rend la requête. */
    private record Rangee(UUID ligneId, UUID structureId, UUID elementId, UUID natureId, UUID sourceId,
                          SensBudgetaire sens, MontantsSituation montants) {

        static Rangee de(Object[] r) {
            return new Rangee((UUID) r[0], (UUID) r[1], (UUID) r[2], (UUID) r[3], (UUID) r[4], (SensBudgetaire) r[5],
                    MontantsSituation.de(1, nombre(r[6]), nombre(r[7]), nombre(r[8]), nombre(r[9]), nombre(r[10]),
                            nombre(r[11]), nombre(r[12])));
        }

        private static long nombre(Object valeur) {
            return valeur == null ? 0 : ((Number) valeur).longValue();
        }
    }

    /** Situation de l'exercice, regroupée selon l'axe, dans le périmètre de l'utilisateur. */
    public SituationOutput consulter(SituationInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_LIGNE_INFO);

        if (input.exerciceId() == null) {
            throw new RequeteInvalideException("EXERCICE_OBLIGATOIRE", "Indiquez l'exercice dont vous voulez la situation.");
        }
        ExerciceBudgetaireEntity exercice = exerciceRepository.findById(input.exerciceId())
                .orElseThrow(() -> new RessourceIntrouvableException("L'exercice demandé n'existe pas."));
        Perimetre visible = perimetre.courant();
        Set<UUID> elements = brancheDe(input.elementId());
        List<Rangee> rangees = ligneRepository.situations(input.exerciceId(), input.structureId(), input.natureId(),
                        input.sourceId(), input.section(), visible.toutes(), visible.pourRequete()).stream()
                .map(Rangee::de)
                .filter(r -> elements == null || elements.contains(r.elementId()))
                .toList();
        AxeSituation axe = input.axe() == null ? AxeSituation.PROGRAMME : input.axe();
        return new SituationOutput(exercice.getId(), exercice.getAnnee(), exercice.getEtat(), axe, horloge.instant(),
                visible.toutes(), total(rangees, SensBudgetaire.DEPENSE), total(rangees, SensBudgetaire.RECETTE),
                regrouper(rangees, axe));
    }

    /** La même situation en un fichier, avec ses filtres écrits en tête. */
    public FichierExport exporter(ExporterSituationInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_LIGNE_INFO);

        if (input.format() == null) {
            throw new RequeteInvalideException("FORMAT_OBLIGATOIRE", "Indiquez le format de l'export : XLSX ou PDF.");
        }
        SituationOutput situation = consulter(input.situation());
        List<List<Object>> lignes = new ArrayList<>();
        boolean detail = situation.axe() == AxeSituation.LIGNE;
        ajouter(lignes, situation.groupes(), 0, detail);
        lignes.add(rangee("TOTAL", "Total des dépenses", null, detail, "Dépense", situation.depenses()));
        lignes.add(rangee("TOTAL", "Total des recettes", null, detail, "Recette", situation.recettes()));
        TableauExport tableau = new TableauExport("Situation d'exécution " + situation.annee(),
                contexte(situation, input.situation()), colonnes(situation.axe()), lignes);
        return new FichierExport("situation-" + situation.annee() + "-" + situation.axe().name().toLowerCase(Locale.ROOT)
                + "." + input.format().extension(), input.format().typeMime(), export.produire(tableau, input.format()));
    }

    // ─── Regroupements ──────────────────────────────────────────────────────

    private List<GroupeSituationOutput> regrouper(List<Rangee> rangees, AxeSituation axe) {
        return switch (axe) {
            case PROGRAMME -> arbre(rangees);
            case ACTION -> parNiveau(rangees, NiveauProgrammatique.ACTION);
            case ACTIVITE -> parNiveau(rangees, NiveauProgrammatique.ACTIVITE);
            case TACHE -> parNiveau(rangees, NiveauProgrammatique.TACHE);
            case STRUCTURE -> {
                Map<UUID, UniteOrganisationnelleEntity> unites = unitesDesStructures(rangees);
                yield plat(rangees, Rangee::structureId, id -> unites.containsKey(id)
                        ? new String[]{unites.get(id).getCode(), unites.get(id).getIntitule()} : inconnu());
            }
            case NATURE -> {
                Map<UUID, NatureBudgetaireEntity> natures = natures(rangees);
                yield plat(rangees, Rangee::natureId, id -> natures.containsKey(id)
                        ? new String[]{natures.get(id).getCode(), natures.get(id).getLibelle()} : inconnu());
            }
            case SOURCE -> {
                Map<UUID, SourceFinancementEntity> sources = sourceRepository.findAllById(ids(rangees, Rangee::sourceId))
                        .stream().collect(Collectors.toMap(SourceFinancementEntity::getId, Function.identity()));
                yield plat(rangees, Rangee::sourceId, id -> id == null ? new String[]{"", SANS_SOURCE}
                        : sources.containsKey(id) ? new String[]{sources.get(id).getCode(), sources.get(id).getLibelle()}
                        : inconnu());
            }
            case LIGNE -> parLigne(rangees);
        };
    }

    private static String[] inconnu() {
        return new String[]{"?", "Objet supprimé"};
    }

    private static List<GroupeSituationOutput> plat(List<Rangee> rangees, Function<Rangee, UUID> cle,
                                                    Function<UUID, String[]> nom) {
        Map<UUID, List<Rangee>> groupes = new LinkedHashMap<>();
        rangees.forEach(r -> groupes.computeIfAbsent(cle.apply(r), k -> new ArrayList<>()).add(r));
        return groupes.entrySet().stream().map(g -> {
            String[] n = nom.apply(g.getKey());
            return groupe(g.getKey(), n[0], n[1], null, null, g.getValue(), List.of());
        }).sorted(Comparator.comparing(GroupeSituationOutput::code)).toList();
    }

    private List<GroupeSituationOutput> parLigne(List<Rangee> rangees) {
        Map<UUID, ElementProgrammatiqueEntity> elements = elements();
        Map<UUID, NatureBudgetaireEntity> natures = natures(rangees);
        Map<UUID, UniteOrganisationnelleEntity> unites = unitesDesStructures(rangees);
        return rangees.stream().map(r -> {
            ElementProgrammatiqueEntity e = elements.get(r.elementId());
            NatureBudgetaireEntity n = natures.get(r.natureId());
            UniteOrganisationnelleEntity u = unites.get(r.structureId());
            return groupe(r.ligneId(), e.getCode() + " × " + n.getCode(), e.getLibelle() + " / " + n.getLibelle(), null,
                    u == null ? null : u.getIntitule(), List.of(r), List.of());
        }).sorted(Comparator.comparing(GroupeSituationOutput::code)
                .thenComparing(g -> g.detail() == null ? "" : g.detail())).toList();
    }

    /** Une rangée par élément du niveau voulu, ou par l'élément lui-même si la ligne est portée au-dessus. */
    private List<GroupeSituationOutput> parNiveau(List<Rangee> rangees, NiveauProgrammatique niveau) {
        Map<UUID, ElementProgrammatiqueEntity> elements = elements();
        Map<UUID, List<Rangee>> groupes = new LinkedHashMap<>();
        for (Rangee r : rangees) {
            ElementProgrammatiqueEntity element = elements.get(r.elementId());
            while (element.getNiveau().ordinal() > niveau.ordinal() && element.getParentId() != null) {
                element = elements.get(element.getParentId());
            }
            groupes.computeIfAbsent(element.getId(), k -> new ArrayList<>()).add(r);
        }
        return groupes.entrySet().stream().map(g -> {
            ElementProgrammatiqueEntity e = elements.get(g.getKey());
            return groupe(e.getId(), e.getCode(), e.getLibelle(), e.getNiveau(), null, g.getValue(), List.of());
        }).sorted(Comparator.comparing(GroupeSituationOutput::code)).toList();
    }

    /** Arbre des éléments qui portent au moins une ligne, chaque nœud totalisant sa branche. */
    private List<GroupeSituationOutput> arbre(List<Rangee> rangees) {
        Map<UUID, ElementProgrammatiqueEntity> elements = elements();
        Map<UUID, List<Rangee>> parElement = new LinkedHashMap<>();
        for (Rangee r : rangees) {
            for (UUID id = r.elementId(); id != null; id = elements.get(id).getParentId()) {
                parElement.computeIfAbsent(id, k -> new ArrayList<>()).add(r);
            }
        }
        Map<UUID, List<ElementProgrammatiqueEntity>> enfants = parElement.keySet().stream().map(elements::get)
                .filter(e -> e.getParentId() != null)
                .collect(Collectors.groupingBy(ElementProgrammatiqueEntity::getParentId));
        return parElement.keySet().stream().map(elements::get).filter(e -> e.getParentId() == null)
                .sorted(Comparator.comparing(ElementProgrammatiqueEntity::getCode))
                .map(e -> noeud(e, parElement, enfants)).toList();
    }

    private static GroupeSituationOutput noeud(ElementProgrammatiqueEntity e, Map<UUID, List<Rangee>> parElement,
                                               Map<UUID, List<ElementProgrammatiqueEntity>> enfants) {
        List<GroupeSituationOutput> dessous = enfants.getOrDefault(e.getId(), List.of()).stream()
                .sorted(Comparator.comparing(ElementProgrammatiqueEntity::getCode))
                .map(enfant -> noeud(enfant, parElement, enfants)).toList();
        return groupe(e.getId(), e.getCode(), e.getLibelle(), e.getNiveau(), null, parElement.get(e.getId()), dessous);
    }

    private static GroupeSituationOutput groupe(UUID id, String code, String libelle, NiveauProgrammatique niveau,
                                                String detail, List<Rangee> rangees, List<GroupeSituationOutput> enfants) {
        return new GroupeSituationOutput(id, code, libelle, niveau, detail, total(rangees, SensBudgetaire.DEPENSE),
                total(rangees, SensBudgetaire.RECETTE), enfants);
    }

    private static MontantsSituation total(List<Rangee> rangees, SensBudgetaire sens) {
        return rangees.stream().filter(r -> r.sens() == sens).map(Rangee::montants)
                .reduce(MontantsSituation.AUCUN, MontantsSituation::plus);
    }

    // ─── Référentiels ───────────────────────────────────────────────────────

    /** L'élément et tous ses descendants ; {@code null} sans filtre. */
    private Set<UUID> brancheDe(UUID elementId) {
        if (elementId == null) {
            return null;
        }
        Set<UUID> ids = new HashSet<>(branche.descendants(elementId));
        ids.add(elementId);
        return ids;
    }

    private Map<UUID, ElementProgrammatiqueEntity> elements() {
        return elementRepository.findAll().stream()
                .collect(Collectors.toMap(ElementProgrammatiqueEntity::getId, Function.identity()));
    }

    private Map<UUID, NatureBudgetaireEntity> natures(List<Rangee> rangees) {
        return natureRepository.findAllById(ids(rangees, Rangee::natureId)).stream()
                .collect(Collectors.toMap(NatureBudgetaireEntity::getId, Function.identity()));
    }

    /** L'unité de chaque structure, par identifiant de structure. */
    private Map<UUID, UniteOrganisationnelleEntity> unitesDesStructures(List<Rangee> rangees) {
        Map<UUID, UUID> uniteDe = structureRepository.findAllById(ids(rangees, Rangee::structureId)).stream()
                .collect(Collectors.toMap(StructureBudgetaireEntity::getId, StructureBudgetaireEntity::getUniteId));
        Map<UUID, UniteOrganisationnelleEntity> unites = uniteRepository.findAllById(uniteDe.values()).stream()
                .collect(Collectors.toMap(UniteOrganisationnelleEntity::getId, Function.identity()));
        Map<UUID, UniteOrganisationnelleEntity> parStructure = new HashMap<>();
        uniteDe.forEach((structure, unite) -> {
            if (unites.containsKey(unite)) {
                parStructure.put(structure, unites.get(unite));
            }
        });
        return parStructure;
    }

    private static Set<UUID> ids(List<Rangee> rangees, Function<Rangee, UUID> champ) {
        return rangees.stream().map(champ).filter(Objects::nonNull).collect(Collectors.toSet());
    }

    // ─── Export ─────────────────────────────────────────────────────────────

    private static List<ColonneExport> colonnes(AxeSituation axe) {
        List<ColonneExport> colonnes = new ArrayList<>(List.of(
                new ColonneExport("Code", NatureColonne.TEXTE, 18),
                new ColonneExport("Libellé", NatureColonne.TEXTE, 30)));
        if (axe == AxeSituation.LIGNE) {
            colonnes.add(new ColonneExport("Structure", NatureColonne.TEXTE, 20));
        }
        colonnes.addAll(List.of(
                new ColonneExport("Sens", NatureColonne.TEXTE, 9),
                new ColonneExport("Crédit initial", NatureColonne.MONTANT, 14),
                new ColonneExport("Crédit ouvert", NatureColonne.MONTANT, 14),
                new ColonneExport("Mis de côté", NatureColonne.MONTANT, 13),
                new ColonneExport("Engagé", NatureColonne.MONTANT, 13),
                new ColonneExport("Liquidé", NatureColonne.MONTANT, 13),
                new ColonneExport("Payé", NatureColonne.MONTANT, 13),
                new ColonneExport("Réalisé (recettes)", NatureColonne.MONTANT, 13),
                new ColonneExport("Disponible", NatureColonne.MONTANT, 14),
                new ColonneExport("Taux d'engagement", NatureColonne.TAUX, 10),
                new ColonneExport("Taux d'exécution", NatureColonne.TAUX, 10)));
        return colonnes;
    }

    /** Les subdivisions suivent leur regroupement, décalées : la feuille se lit comme l'arbre de l'écran. */
    private static void ajouter(List<List<Object>> lignes, List<GroupeSituationOutput> groupes, int profondeur,
                                boolean detail) {
        for (GroupeSituationOutput g : groupes) {
            String libelle = "   ".repeat(profondeur) + g.libelle();
            if (g.depenses().nbLignes() > 0) {
                lignes.add(rangee(g.code(), libelle, g.detail(), detail, "Dépense", g.depenses()));
            }
            if (g.recettes().nbLignes() > 0) {
                lignes.add(rangee(g.code(), libelle, g.detail(), detail, "Recette", g.recettes()));
            }
            ajouter(lignes, g.enfants(), profondeur + 1, detail);
        }
    }

    private static List<Object> rangee(String code, String libelle, String structure, boolean detail, String sens,
                                       MontantsSituation m) {
        List<Object> rangee = new ArrayList<>(Arrays.asList(code, libelle));
        if (detail) {
            rangee.add(structure);
        }
        rangee.addAll(Arrays.asList(sens, m.creditInitial(), m.creditOuvert(), m.misDeCote(), m.engage(), m.liquide(),
                m.paye(), m.realise(), m.disponible(), m.tauxEngagement(), m.tauxExecution()));
        return rangee;
    }

    /** Les filtres appliqués, écrits en clair : un export se lit loin de l'écran qui l'a produit. */
    private List<String> contexte(SituationOutput s, SituationInput filtres) {
        List<String> contexte = new ArrayList<>();
        contexte.add("Exercice " + s.annee() + " · par " + s.axe().libelle());
        List<String> choix = new ArrayList<>();
        if (filtres.structureId() != null) {
            choix.add("structure " + structureRepository.findById(filtres.structureId())
                    .flatMap(x -> uniteRepository.findById(x.getUniteId()))
                    .map(UniteOrganisationnelleEntity::getIntitule).orElse("inconnue"));
        }
        if (filtres.elementId() != null) {
            choix.add("élément " + elementRepository.findById(filtres.elementId())
                    .map(e -> e.getCode() + " — " + e.getLibelle()).orElse("inconnu"));
        }
        if (filtres.natureId() != null) {
            choix.add("nature " + natureRepository.findById(filtres.natureId())
                    .map(n -> n.getCode() + " — " + n.getLibelle()).orElse("inconnue"));
        }
        if (filtres.sourceId() != null) {
            choix.add("source " + sourceRepository.findById(filtres.sourceId())
                    .map(SourceFinancementEntity::getLibelle).orElse("inconnue"));
        }
        if (filtres.section() != null) {
            choix.add("section " + filtres.section().name().toLowerCase(Locale.ROOT));
        }
        contexte.add(choix.isEmpty() ? "Aucun filtre" : "Filtres : " + String.join(" · ", choix));
        if (!s.perimetreGlobal()) {
            contexte.add("Limité aux structures du périmètre de l'éditeur");
        }
        contexte.add("Édité le " + EDITION.format(LocalDateTime.ofInstant(horloge.instant(),
                BudgetaireConfiguration.FUSEAU_SODEPA)) + " par " + circuit.nomDeLEditeur());
        return contexte;
    }
}

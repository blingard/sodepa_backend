package com.sodepa.erp.budgetaire.importation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.importation.application.controle.ErreurBudget;
import com.sodepa.erp.budgetaire.importation.application.controle.LigneBudget;
import com.sodepa.erp.budgetaire.importation.application.controle.LigneBudgetBrute;
import com.sodepa.erp.budgetaire.importation.application.controle.RapportBudget;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.NatureBudgetaireEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.repo.NatureBudgetaireRepository;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo.ElementProgrammatiqueRepository;
import com.sodepa.erp.budgetaire.source.infrastructure.entities.SourceFinancementEntity;
import com.sodepa.erp.budgetaire.source.infrastructure.repo.SourceFinancementRepository;
import com.sodepa.erp.budgetaire.structure.infrastructure.entities.StructureBudgetaireEntity;
import com.sodepa.erp.budgetaire.structure.infrastructure.repo.StructureBudgetaireRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.CompteEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.CompteRepository;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Contrôles d'un fichier de budget (US-BUD-111, RG-BUD-033) : ceux d'une ligne
 * saisie à l'écran, appliqués à tout le fichier d'un coup.
 *
 * <p>
 * Les référentiels sont lus une fois. Toutes les erreurs sont rendues, ligne
 * par ligne : le chef du budget corrige son fichier en une passe. Une seule
 * erreur bloque l'import entier.
 * </p>
 */
@Component
@RequiredArgsConstructor
public class ControlesImportBudget {

    private static final int COMMENTAIRE_MAX = 1000;

    private final StructureBudgetaireRepository structureRepository;
    private final UniteOrganisationnelleRepository uniteRepository;
    private final ElementProgrammatiqueRepository elementRepository;
    private final NatureBudgetaireRepository natureRepository;
    private final CompteRepository compteRepository;
    private final SourceFinancementRepository sourceRepository;
    private final LigneBudgetaireRepository ligneRepository;

    private record Combinaison(UUID structureId, UUID elementId, UUID natureId) {
    }

    /** Référentiels et lignes de l'exercice, lus une fois pour tout le fichier. */
    private final class Contexte {
        final Map<String, StructureBudgetaireEntity> structures = new HashMap<>();
        final Map<String, ElementProgrammatiqueEntity> elements = new HashMap<>();
        final Map<UUID, ElementProgrammatiqueEntity> elementsParId = new HashMap<>();
        final Set<UUID> elementsDetailles = new HashSet<>();
        final Map<String, List<NatureBudgetaireEntity>> natures = new HashMap<>();
        final Map<String, SourceFinancementEntity> sources = new HashMap<>();
        final Map<Combinaison, LigneBudgetaireEntity> existantes = new HashMap<>();
        /** Par structure, les éléments déjà budgétés et leurs ascendants. */
        final Map<UUID, Set<UUID>> budgetes = new HashMap<>();
        final Map<UUID, Set<UUID>> auDessusDesBudgetes = new HashMap<>();

        Contexte(UUID exerciceId) {
            Map<UUID, String> codesUnites = uniteRepository.findAll().stream()
                    .collect(Collectors.toMap(UniteOrganisationnelleEntity::getId, UniteOrganisationnelleEntity::getCode));
            structureRepository.findAll().forEach(s -> {
                if (codesUnites.containsKey(s.getUniteId())) {
                    structures.put(cle(codesUnites.get(s.getUniteId())), s);
                }
            });
            for (ElementProgrammatiqueEntity e : elementRepository.findAll()) {
                elements.put(cle(e.getCode()), e);
                elementsParId.put(e.getId(), e);
                if (e.isActif() && e.getParentId() != null) {
                    elementsDetailles.add(e.getParentId());
                }
            }
            List<NatureBudgetaireEntity> toutes = natureRepository.findAll();
            Map<UUID, String> comptes = compteRepository.findAllById(toutes.stream()
                            .map(NatureBudgetaireEntity::getCompteId).filter(Objects::nonNull).collect(Collectors.toSet()))
                    .stream().collect(Collectors.toMap(CompteEntity::getId, CompteEntity::getCode));
            // Le code de la nature d'abord ; à défaut, son compte comptable, que les budgets préparés hors ERP utilisent.
            toutes.forEach(n -> natures.put(cle(n.getCode()), List.of(n)));
            Map<String, List<NatureBudgetaireEntity>> parCompte = toutes.stream()
                    .filter(n -> n.isActif() && comptes.containsKey(n.getCompteId()))
                    .collect(Collectors.groupingBy(n -> cle(comptes.get(n.getCompteId()))));
            parCompte.forEach(natures::putIfAbsent);
            sourceRepository.findAll().forEach(s -> sources.put(cle(s.getCode()), s));
            ligneRepository.findByExerciceId(exerciceId).forEach(l -> {
                existantes.put(new Combinaison(l.getStructureId(), l.getElementId(), l.getNatureId()), l);
                budgetes.computeIfAbsent(l.getStructureId(), k -> new HashSet<>()).add(l.getElementId());
                auDessusDesBudgetes.computeIfAbsent(l.getStructureId(), k -> new HashSet<>())
                        .addAll(ascendants(l.getElementId()));
            });
        }

        /** Même combinaison, même crédit, même source. */
        boolean porteDeja(LigneBudget l) {
            LigneBudgetaireEntity e = existantes.get(new Combinaison(l.structureId(), l.elementId(), l.natureId()));
            return e != null && e.getCreditInitial() == l.credit() && Objects.equals(e.getSourceId(), l.sourceId());
        }

        Set<UUID> ascendants(UUID elementId) {
            Set<UUID> ids = new LinkedHashSet<>();
            ElementProgrammatiqueEntity e = elementsParId.get(elementId);
            while (e != null && e.getParentId() != null && ids.add(e.getParentId())) {
                e = elementsParId.get(e.getParentId());
            }
            return ids;
        }
    }

    /** Contrôle toutes les lignes contre l'exercice ; {@code perimetre} limite les structures de l'auteur. */
    public RapportBudget controler(ExerciceBudgetaireEntity exercice, List<LigneBudgetBrute> brutes, Perimetre perimetre) {
        Contexte contexte = new Contexte(exercice.getId());
        List<ErreurBudget> erreurs = new ArrayList<>();
        List<LigneBudget> lignes = new ArrayList<>();
        for (LigneBudgetBrute brute : brutes) {
            LigneBudget ligne = controler(brute, exercice.getAnnee(), contexte, perimetre, erreurs);
            if (ligne != null) {
                lignes.add(ligne);
            }
        }
        signalerDoublons(lignes, erreurs);
        // Un fichier complété puis réimporté : ce qui est déjà au budget, à l'identique, n'est pas une erreur (#278).
        List<LigneBudget> nouvelles = lignes.stream().filter(l -> !contexte.porteDeja(l)).toList();
        nouvelles.forEach(l -> controlerExistant(l, exercice.getAnnee(), contexte, erreurs));
        int deja = lignes.size() - nouvelles.size();
        if (erreurs.isEmpty() && nouvelles.isEmpty() && deja > 0) {
            erreurs.add(ErreurBudget.fichier("BUDGET_DEJA_IMPORTE", "Les " + deja + " ligne(s) du fichier sont déjà dans "
                    + "le budget " + exercice.getAnnee() + " : il n'y a rien à importer."));
        }
        erreurs.sort(Comparator.comparing(ErreurBudget::ligne, Comparator.nullsFirst(Comparator.naturalOrder())));
        return new RapportBudget(nouvelles, erreurs, deja);
    }

    private static LigneBudget controler(LigneBudgetBrute b, int annee, Contexte c, Perimetre perimetre,
                                         List<ErreurBudget> erreurs) {
        int avant = erreurs.size();
        StructureBudgetaireEntity structure = structure(b, c, perimetre, erreurs);
        ElementProgrammatiqueEntity element = element(b, annee, c, erreurs);
        NatureBudgetaireEntity nature = nature(b, c, erreurs);
        SourceFinancementEntity source = source(b, nature, c, erreurs);
        long credit = credit(b, erreurs);
        if (b.commentaire() != null && b.commentaire().length() > COMMENTAIRE_MAX) {
            erreurs.add(ErreurBudget.ligne(b.ligne(), "Commentaire", "COMMENTAIRE_TROP_LONG",
                    "le commentaire dépasse " + COMMENTAIRE_MAX + " caractères"));
        }
        return erreurs.size() > avant ? null : new LigneBudget(b.ligne(), structure.getId(), b.structure(),
                element.getId(), element.getCode(), nature.getId(), nature.getCode(),
                source == null ? null : source.getId(), source == null ? null : source.getCode(),
                nature.getSection(), nature.getSens(), credit, b.commentaire());
    }

    private static StructureBudgetaireEntity structure(LigneBudgetBrute b, Contexte c, Perimetre perimetre,
                                                       List<ErreurBudget> erreurs) {
        StructureBudgetaireEntity s = b.structure() == null ? null : c.structures.get(cle(b.structure()));
        String refus = b.structure() == null ? "code structure absent"
                : s == null ? "structure " + b.structure() + " inconnue"
                : !s.isActif() ? "structure " + b.structure() + " désactivée"
                : !perimetre.couvre(s.getId()) ? "structure " + b.structure() + " hors de votre périmètre" : null;
        if (refus != null) {
            erreurs.add(ErreurBudget.ligne(b.ligne(), "Code structure", "STRUCTURE_REFUSEE", refus));
        }
        return s;
    }

    private static ElementProgrammatiqueEntity element(LigneBudgetBrute b, int annee, Contexte c,
                                                       List<ErreurBudget> erreurs) {
        ElementProgrammatiqueEntity e = b.element() == null ? null : c.elements.get(cle(b.element()));
        String refus = null;
        if (b.element() == null) {
            refus = "code élément absent";
        } else if (e == null) {
            refus = designation(b.element()) + " " + b.element() + " " + (designation(b.element()).equals("tâche")
                    ? "inconnue" : "inconnu");
        } else if (!e.isActif()) {
            refus = e.getNiveau().libelle() + " " + e.getCode() + " hors du plan de codification en vigueur";
        } else if (c.elementsDetailles.contains(e.getId())) {
            refus = e.getCode() + " se détaille en éléments plus fins : rattachez la ligne à l'un d'eux";
        } else if (e.getRetraitPrevuLe() != null && e.getRetraitPrevuLe().getYear() <= annee) {
            refus = e.getCode() + " sera retiré du plan de codification avant la fin de " + annee;
        }
        if (refus != null) {
            erreurs.add(ErreurBudget.ligne(b.ligne(), "Code élément", "ELEMENT_REFUSE", refus));
        }
        return e;
    }

    /** « tâche » pour un code de la forme P09-A01-01-T07, « élément » sinon. */
    private static String designation(String code) {
        return code.toUpperCase(Locale.ROOT).matches(".*-T\\d+") ? "tâche" : "élément";
    }

    private static NatureBudgetaireEntity nature(LigneBudgetBrute b, Contexte c, List<ErreurBudget> erreurs) {
        List<NatureBudgetaireEntity> trouvees = b.nature() == null ? List.of()
                : c.natures.getOrDefault(cle(b.nature()), List.of());
        String refus = b.nature() == null ? "code nature absent"
                : trouvees.isEmpty() ? "nature " + b.nature() + " inconnue"
                : trouvees.size() > 1 ? "le compte " + b.nature() + " porte plusieurs natures ("
                + trouvees.stream().map(NatureBudgetaireEntity::getCode).sorted().collect(Collectors.joining(", "))
                + ") : indiquez le code de l'une d'elles"
                : !trouvees.getFirst().isActif() ? "nature " + b.nature() + " désactivée" : null;
        if (refus != null) {
            erreurs.add(ErreurBudget.ligne(b.ligne(), "Code nature", "NATURE_REFUSEE", refus));
            return null;
        }
        return trouvees.getFirst();
    }

    private static SourceFinancementEntity source(LigneBudgetBrute b, NatureBudgetaireEntity nature, Contexte c,
                                                  List<ErreurBudget> erreurs) {
        SourceFinancementEntity s = b.source() == null ? null : c.sources.get(cle(b.source()));
        String refus = b.source() == null
                ? (nature != null && nature.getSens() == SensBudgetaire.DEPENSE
                ? "source de financement obligatoire pour une dépense" : null)
                : s == null ? "source " + b.source() + " inconnue"
                : !s.isActif() ? "source " + b.source() + " désactivée" : null;
        if (refus != null) {
            erreurs.add(ErreurBudget.ligne(b.ligne(), "Code source", "SOURCE_REFUSEE", refus));
        }
        return s;
    }

    private static long credit(LigneBudgetBrute b, List<ErreurBudget> erreurs) {
        String saisi = b.credit() == null ? null : b.credit().replaceAll("[\\s\\u00A0\\u202F]", "");
        String refus = null;
        long credit = 0;
        if (saisi == null) {
            refus = "crédit absent";
        } else if (!saisi.matches("\\d{1,15}")) {
            refus = "crédit " + b.credit() + " refusé, les crédits sont des entiers positifs en FCFA";
        } else {
            credit = Long.parseLong(saisi);
            if (credit > LigneBudgetaireAdapter.CREDIT_MAX) {
                refus = "crédit " + b.credit() + " trop élevé, vérifiez le nombre de zéros";
            }
        }
        if (refus != null) {
            erreurs.add(ErreurBudget.ligne(b.ligne(), "Crédit (FCFA)", "MONTANT_REFUSE", refus));
        }
        return credit;
    }

    /** Chaque ligne d'un doublon est signalée, avec le numéro des autres. */
    private static void signalerDoublons(List<LigneBudget> lignes, List<ErreurBudget> erreurs) {
        Map<Combinaison, List<LigneBudget>> groupes = lignes.stream().collect(Collectors.groupingBy(
                l -> new Combinaison(l.structureId(), l.elementId(), l.natureId())));
        groupes.values().stream().filter(g -> g.size() > 1).forEach(g -> g.forEach(l -> erreurs.add(
                ErreurBudget.ligne(l.ligne(), null, "DOUBLON", "même structure, même élément et même nature que la ligne "
                        + g.stream().filter(autre -> autre != l).map(autre -> String.valueOf(autre.ligne()))
                        .collect(Collectors.joining(", "))))));
    }

    /** La combinaison ne doit pas exister, ni la structure budgéter l'élément au-dessus ou au-dessous. */
    private static void controlerExistant(LigneBudget l, int annee, Contexte c, List<ErreurBudget> erreurs) {
        if (c.existantes.containsKey(new Combinaison(l.structureId(), l.elementId(), l.natureId()))) {
            erreurs.add(ErreurBudget.ligne(l.ligne(), null, "LIGNE_EXISTANTE",
                    "cette combinaison a déjà une ligne dans le budget " + annee
                            + ", avec un autre crédit ou une autre source : modifiez cette ligne"));
            return;
        }
        Set<UUID> budgetes = c.budgetes.getOrDefault(l.structureId(), Set.of());
        boolean dessus = c.ascendants(l.elementId()).stream().anyMatch(budgetes::contains);
        boolean dessous = c.auDessusDesBudgetes.getOrDefault(l.structureId(), Set.of()).contains(l.elementId());
        if (dessus || dessous) {
            erreurs.add(ErreurBudget.ligne(l.ligne(), "Code élément", "BRANCHE_DEJA_BUDGETEE",
                    "la structure a déjà une ligne " + annee + " sur un élément au-dessus ou au-dessous de " + l.elementCode()));
        }
    }

    private static String cle(String code) {
        return code.strip().toUpperCase(Locale.ROOT);
    }
}

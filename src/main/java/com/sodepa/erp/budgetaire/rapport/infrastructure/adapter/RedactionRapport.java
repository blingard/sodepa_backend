package com.sodepa.erp.budgetaire.rapport.infrastructure.adapter;

import com.sodepa.erp.budgetaire.BudgetaireConfiguration;
import com.sodepa.erp.budgetaire.alerte.infrastructure.entities.AlerteEntity;
import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.ecart.application.outputs.EcartOutput;
import com.sodepa.erp.budgetaire.ecart.infrastructure.adapter.EcartsDuMois;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.CompteursAuJour;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.CompteursAuJour.Periode;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.Compteur;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeOperation;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.indicateur.application.outputs.IndicateurSuiviOutput;
import com.sodepa.erp.budgetaire.indicateur.infrastructure.adapter.IndicateurAdapter;
import com.sodepa.erp.budgetaire.ligne.application.LigneSuivie;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo.ElementProgrammatiqueRepository;
import com.sodepa.erp.budgetaire.rapport.application.ContenuRapport;
import com.sodepa.erp.budgetaire.rapport.application.ContenuRapport.AlerteRapport;
import com.sodepa.erp.budgetaire.rapport.application.ContenuRapport.ElementRapport;
import com.sodepa.erp.budgetaire.rapport.application.ContenuRapport.ExecutionDepenses;
import com.sodepa.erp.budgetaire.rapport.application.ContenuRapport.LigneRapport;
import com.sodepa.erp.budgetaire.rapport.application.ContenuRapport.NombresExecution;
import com.sodepa.erp.budgetaire.rapport.application.ContenuRapport.ReallocationRapport;
import com.sodepa.erp.budgetaire.rapport.application.ContenuRapport.StructureRapport;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.EtatRapport;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.RapportEntity;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.TypeRapport;
import com.sodepa.erp.budgetaire.rapport.infrastructure.repo.RapportRepository;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.ReallocationEntity;
import com.sodepa.erp.budgetaire.recette.application.outputs.FicheRecettesOutput.MontantsRecettes;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Calcule le contenu d'un rapport à partir du journal des mouvements
 * (US-BUD-404 à US-BUD-406).
 *
 * <p>
 * Les lignes et leurs compteurs sont lus une fois, puis regroupés : le
 * consolidé est la somme exacte des unités. Aucune habilitation n'est
 * contrôlée ici : la tâche du matin rédige sans utilisateur.
 * </p>
 */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RedactionRapport {

    private final RapportRepository rapportRepository;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final LigneBudgetaireRepository ligneRepository;
    private final ElementProgrammatiqueRepository elementRepository;
    private final CompteursAuJour compteurs;
    private final EcartsDuMois ecartsDuMois;
    private final IndicateurAdapter indicateurs;

    /** Lignes d'un rapport et leurs compteurs. */
    private record Lecture(List<LigneSuivie> lignes, Map<UUID, Periode> periodes) {

        Periode de(LigneSuivie l) {
            return periodes.getOrDefault(l.id(), Periode.VIDE);
        }

        Lecture filtree(Predicate<LigneSuivie> garder) {
            return new Lecture(lignes.stream().filter(garder).toList(), periodes);
        }

        ExecutionDepenses depenses() {
            return ExecutionDepenses.de(lignes.stream().filter(l -> l.sens() == SensBudgetaire.DEPENSE).map(this::de)
                    .toList());
        }

        MontantsRecettes recettes() {
            List<LigneSuivie> produits = lignes.stream().filter(l -> l.sens() == SensBudgetaire.RECETTE).toList();
            return MontantsRecettes.de(produits.stream().mapToLong(LigneSuivie::creditInitial).sum(),
                    produits.stream().mapToLong(l -> de(l).variation(Compteur.REALISE)).sum(),
                    produits.stream().mapToLong(l -> de(l).solde(Compteur.REALISE)).sum());
        }
    }

    public ContenuRapport rediger(RapportEntity r) {
        int annee = exerciceRepository.findById(r.getExerciceId()).orElseThrow().getAnnee();
        YearMonth dernier = dernierMois(r.getType(), annee, r.getPeriode());
        YearMonth premier = r.getType().trimestriel() ? dernier.minusMonths(2) : dernier;
        Lecture lecture = new Lecture(ligneRepository.suivies(r.getExerciceId(), r.getStructureId(), null, true,
                Perimetre.GLOBAL.pourRequete()),
                compteurs.lire(r.getExerciceId(), premier.atDay(1), dernier.atEndOfMonth()));
        Map<UUID, NombresExecution> nombres = nombres(r.getExerciceId(), premier.atDay(1), dernier.atEndOfMonth());
        NombresExecution total = lecture.lignes().stream().map(LigneSuivie::structureId).distinct()
                .map(s -> nombres.getOrDefault(s, NombresExecution.AUCUN))
                .reduce(NombresExecution.AUCUN, NombresExecution::plus);
        if (r.getType() == TypeRapport.TRIMESTRIEL) {
            return new ContenuRapport(lecture.depenses(), total, lecture.recettes(), List.of(), List.of(), 0, List.of(),
                    List.of(), List.of(), elements(r, lecture));
        }
        List<EcartOutput> ecarts = ecartsDuMois.lire(dernier, lecture.lignes(), lecture.periodes());
        boolean consolide = r.getType() == TypeRapport.MENSUEL_SODEPA;
        Instant debut = premier.atDay(1).atStartOfDay(BudgetaireConfiguration.FUSEAU_SODEPA).toInstant();
        Instant fin = dernier.plusMonths(1).atDay(1).atStartOfDay(BudgetaireConfiguration.FUSEAU_SODEPA).toInstant();
        return new ContenuRapport(lecture.depenses(), total, lecture.recettes(),
                lecture.lignes().stream().map(l -> ligne(l, lecture.de(l))).toList(), ecarts,
                EcartsDuMois.sansExplication(ecarts), consolide ? structures(r, lecture, nombres, ecarts) : List.of(),
                consolide ? reallocations(r.getExerciceId(), debut, fin) : List.of(),
                consolide ? alertes(r.getExerciceId(), debut, fin) : List.of(), List.of());
    }

    /** Dernier mois couvert : mars pour le premier trimestre. */
    public static YearMonth dernierMois(TypeRapport type, int annee, int periode) {
        return YearMonth.of(annee, type.trimestriel() ? periode * 3 : periode);
    }

    private static LigneRapport ligne(LigneSuivie l, Periode p) {
        boolean depense = l.sens() == SensBudgetaire.DEPENSE;
        return new LigneRapport(l.id(), l.reference(), l.libelle(), l.structure(), l.sens(),
                depense ? ExecutionDepenses.de(List.of(p)) : null, depense ? null
                : MontantsRecettes.de(l.creditInitial(), p.variation(Compteur.REALISE), p.solde(Compteur.REALISE)));
    }

    private Map<UUID, NombresExecution> nombres(UUID exerciceId, LocalDate debut, LocalDate fin) {
        Map<UUID, NombresExecution> parStructure = new HashMap<>();
        for (Object[] n : rapportRepository.nombres(exerciceId, debut, fin)) {
            long periode = (Long) n[2];
            long cumul = (Long) n[3];
            parStructure.merge((UUID) n[0], switch ((TypeOperation) n[1]) {
                case ENGAGEMENT -> new NombresExecution(periode, cumul, 0, 0, 0, 0);
                case LIQUIDATION -> new NombresExecution(0, 0, periode, cumul, 0, 0);
                default -> new NombresExecution(0, 0, 0, 0, periode, cumul);
            }, NombresExecution::plus);
        }
        return parStructure;
    }

    /** Une unité dont les écarts n'ont pas d'explication se voit ici (US-BUD-405). */
    private List<StructureRapport> structures(RapportEntity r, Lecture lecture, Map<UUID, NombresExecution> nombres,
                                              List<EcartOutput> ecarts) {
        Map<UUID, EtatRapport> etats = rapportRepository.findByTypeAndExerciceIdAndPeriode(TypeRapport.MENSUEL_UNITE,
                r.getExerciceId(), r.getPeriode()).stream()
                .collect(Collectors.toMap(RapportEntity::getStructureId, RapportEntity::getEtat));
        Map<UUID, String> noms = new LinkedHashMap<>();
        lecture.lignes().forEach(l -> noms.putIfAbsent(l.structureId(), l.structure()));
        return noms.entrySet().stream().map(s -> {
            Lecture sienne = lecture.filtree(l -> l.structureId().equals(s.getKey()));
            List<EcartOutput> siens = ecarts.stream().filter(e -> e.structureId().equals(s.getKey())).toList();
            return new StructureRapport(s.getKey(), s.getValue(), sienne.depenses(),
                    nombres.getOrDefault(s.getKey(), NombresExecution.AUCUN), sienne.recettes(), siens.size(),
                    EcartsDuMois.sansExplication(siens), etats.get(s.getKey()));
        }).toList();
    }

    private List<ReallocationRapport> reallocations(UUID exerciceId, Instant debut, Instant fin) {
        List<ReallocationEntity> executees = rapportRepository.reallocations(exerciceId, debut, fin);
        Map<UUID, LigneSuivie> lignes = lignes(executees.stream()
                .flatMap(x -> Stream.of(x.getLigneSourceId(), x.getLigneCibleId())));
        return executees.stream().map(x -> new ReallocationRapport(x.getId(), x.getNumero(), x.getObjet(),
                nom(lignes.get(x.getLigneSourceId())), nom(lignes.get(x.getLigneCibleId())), x.getMontant(),
                x.getExecuteeLe())).toList();
    }

    private static String nom(LigneSuivie l) {
        return l.reference() + " — " + l.structure();
    }

    private List<AlerteRapport> alertes(UUID exerciceId, Instant debut, Instant fin) {
        List<AlerteEntity> parties = rapportRepository.alertes(exerciceId, debut, fin);
        Map<UUID, LigneSuivie> lignes = lignes(parties.stream().map(AlerteEntity::getLigneId));
        return parties.stream().map(a -> {
            LigneSuivie l = lignes.get(a.getLigneId());
            return new AlerteRapport(l.reference(), l.libelle(), l.structure(), a.getSeuil(), a.getTaux(),
                    a.getSignaleeLe());
        }).toList();
    }

    private Map<UUID, LigneSuivie> lignes(Stream<UUID> ids) {
        Set<UUID> distincts = ids.collect(Collectors.toSet());
        return distincts.isEmpty() ? Map.of() : ligneRepository.suivies(distincts).stream()
                .collect(Collectors.toMap(LigneSuivie::id, Function.identity()));
    }

    /** Programmes, actions et activités qui portent un crédit ou un indicateur, dans l'ordre du plan. */
    private List<ElementRapport> elements(RapportEntity r, Lecture lecture) {
        Map<UUID, ElementProgrammatiqueEntity> elements = elementRepository.findAll().stream()
                .collect(Collectors.toMap(ElementProgrammatiqueEntity::getId, Function.identity()));
        Map<UUID, List<Periode>> parElement = new HashMap<>();
        lecture.lignes().stream().filter(l -> l.sens() == SensBudgetaire.DEPENSE).forEach(l -> {
            for (UUID id = l.elementId(); id != null; id = elements.get(id).getParentId()) {
                parElement.computeIfAbsent(id, k -> new ArrayList<>()).add(lecture.de(l));
            }
        });
        Map<UUID, List<IndicateurSuiviOutput>> parIndicateur = indicateurs.lirePourLeRapport(r.getExerciceId(),
                r.getPeriode()).stream().collect(Collectors.groupingBy(IndicateurSuiviOutput::elementId));
        return elements.values().stream().filter(e -> parIndicateur.containsKey(e.getId())
                        || (parElement.containsKey(e.getId()) && e.getNiveau() != NiveauProgrammatique.TACHE))
                .sorted(Comparator.comparing(ElementProgrammatiqueEntity::getCode))
                .map(e -> new ElementRapport(e.getId(), e.getCode(), e.getLibelle(), e.getNiveau(),
                        ExecutionDepenses.de(parElement.getOrDefault(e.getId(), List.of())),
                        parIndicateur.getOrDefault(e.getId(), List.of()))).toList();
    }
}

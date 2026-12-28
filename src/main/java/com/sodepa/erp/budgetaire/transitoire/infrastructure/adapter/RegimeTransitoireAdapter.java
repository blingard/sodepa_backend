package com.sodepa.erp.budgetaire.transitoire.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.execution.application.RegimeTransitoire;
import com.sodepa.erp.budgetaire.execution.application.RegimeTransitoire.PlafondLigne;
import com.sodepa.erp.budgetaire.execution.infrastructure.repo.SituationLigneRepository;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.NatureBudgetaireEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.repo.NatureBudgetaireRepository;
import com.sodepa.erp.budgetaire.transitoire.application.inputs.AutoriserRegimeTransitoireInput;
import com.sodepa.erp.budgetaire.transitoire.application.outputs.RegimeTransitoireOutput;
import com.sodepa.erp.budgetaire.transitoire.application.outputs.RegimeTransitoireOutput.LigneTransitoire;
import com.sodepa.erp.budgetaire.transitoire.application.outputs.RegimeTransitoireOutput.NatureAutorisee;
import com.sodepa.erp.budgetaire.transitoire.infrastructure.entities.RegimeTransitoireEntity;
import com.sodepa.erp.budgetaire.transitoire.infrastructure.repo.RegimeTransitoireRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Régime transitoire avant la décision exécutoire (US-BUD-223, H-06).
 *
 * <p>
 * Action directe du chef du budget, sans maker-checker : elle applique une
 * règle (un douzième par mois, dépenses obligatoires seulement) au lieu de
 * créer un crédit, et chaque engagement garde ensuite son circuit de signature.
 * </p>
 *
 * <p>
 * Le plafond d'une ligne se calcule sur la même combinaison structure ×
 * élément × nature de l'exercice précédent : l'identifiant d'une ligne se déduit
 * de sa combinaison, il n'y a pas de correspondance à saisir. Une ligne nouvelle,
 * sans crédit l'année d'avant, ne peut donc rien engager.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RegimeTransitoireAdapter implements RegimeTransitoire {

    private static final int MOIS_PAR_AN = 12;

    private final RegimeTransitoireRepository regimeRepository;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final LigneBudgetaireRepository ligneRepository;
    private final SituationLigneRepository situationRepository;
    private final NatureBudgetaireRepository natureRepository;
    private final CircuitReferentielBudgetaire circuit;
    private final ObjectProvider<LigneBudgetaireAdapter> lignes;
    private final UtilsService utilsService;
    private final Clock horloge;

    /** Autorise le régime transitoire, ou remplace la liste de ses natures. */
    @Transactional
    public RegimeTransitoireOutput autoriser(AutoriserRegimeTransitoireInput input) {
        utilsService.hasPermission(Permissions.AUTORISER_BUDGET_REGIME_TRANSITOIRE);

        ExerciceBudgetaireEntity exercice = exercice(input.annee());
        exigerPasExecutoire(exercice);
        if (input.referenceActe() == null || input.referenceActe().isBlank()) {
            throw new RequeteInvalideException("REFERENCE_OBLIGATOIRE",
                    "Indiquez la référence de l'acte qui autorise le régime transitoire.");
        }
        if (exerciceRepository.findByAnnee(input.annee() - 1).isEmpty()) {
            throw new ConflitMetierException("EXERCICE_PRECEDENT_ABSENT", "L'exercice " + (input.annee() - 1)
                    + " n'est pas dans l'outil : le douzième par mois se calcule sur ses crédits.");
        }
        Set<UUID> natures = input.natures() == null ? Set.of() : input.natures();
        controlerNatures(natures);

        String acteur = utilsService.getCurrentUserData().userId();
        RegimeTransitoireEntity regime = regimeRepository.findByExerciceId(exercice.getId())
                .orElseGet(() -> RegimeTransitoireEntity.builder().id(UUID.randomUUID())
                        .exerciceId(exercice.getId()).build());
        regime.setReferenceActe(input.referenceActe().strip());
        regime.setMotif(input.motif() == null || input.motif().isBlank() ? null : input.motif().strip());
        regime.setNatures(new HashSet<>(natures));
        regime.setAutorisePar(acteur);
        regime.setAutoriseLe(horloge.instant());
        regime.setLevePar(null);
        regime.setLeveLe(null);
        regimeRepository.saveAndFlush(regime);
        log.info("Budget {} : régime transitoire autorisé pour {} nature(s).", exercice.getAnnee(), natures.size());
        return sortie(exercice, regime);
    }

    /** Lève le régime transitoire : plus rien ne s'engage avant la décision exécutoire. */
    @Transactional
    public RegimeTransitoireOutput lever(int annee) {
        utilsService.hasPermission(Permissions.AUTORISER_BUDGET_REGIME_TRANSITOIRE);

        ExerciceBudgetaireEntity exercice = exercice(annee);
        RegimeTransitoireEntity regime = regimeRepository.findByExerciceId(exercice.getId())
                .filter(RegimeTransitoireEntity::enVigueur)
                .orElseThrow(() -> new ConflitMetierException("REGIME_TRANSITOIRE_ABSENT",
                        "Aucun régime transitoire n'est en vigueur pour " + annee + "."));
        regime.setLevePar(utilsService.getCurrentUserData().userId());
        regime.setLeveLe(horloge.instant());
        regimeRepository.saveAndFlush(regime);
        log.info("Budget {} : régime transitoire levé.", annee);
        return sortie(exercice, regime);
    }

    @Transactional(readOnly = true)
    public RegimeTransitoireOutput consulter(int annee) {
        utilsService.hasPermission(Permissions.GET_BUDGET_EXERCICE_INFO);

        ExerciceBudgetaireEntity exercice = exercice(annee);
        return regimeRepository.findByExerciceId(exercice.getId()).map(r -> sortie(exercice, r))
                .orElseGet(() -> new RegimeTransitoireOutput(annee, false, false, null, null, List.of(), null, null,
                        null, null, List.of()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Map<UUID, PlafondLigne>> plafonds(ExerciceBudgetaireEntity exercice,
                                                      Collection<LigneBudgetaireEntity> lignesTouchees,
                                                      LocalDate date) {
        return regimeRepository.findByExerciceId(exercice.getId()).filter(RegimeTransitoireEntity::enVigueur)
                .map(regime -> plafonds(exercice, regime, lignesTouchees, date));
    }

    private Map<UUID, PlafondLigne> plafonds(ExerciceBudgetaireEntity exercice, RegimeTransitoireEntity regime,
                                             Collection<LigneBudgetaireEntity> lignesTouchees, LocalDate date) {
        Map<UUID, Long> precedents = creditsPrecedents(exercice, lignesTouchees);
        int mois = date.getYear() < exercice.getAnnee() ? 0
                : date.getYear() > exercice.getAnnee() ? MOIS_PAR_AN : date.getMonthValue();
        Map<UUID, PlafondLigne> plafonds = new HashMap<>();
        lignesTouchees.forEach(l -> plafonds.put(l.getId(), new PlafondLigne(
                regime.getNatures().contains(l.getNatureId()), precedents.get(l.getId()) * mois / MOIS_PAR_AN)));
        return plafonds;
    }

    /** Crédit de la même combinaison l'exercice précédent : ouvert s'il l'a été, voté sinon, 0 si la ligne est nouvelle. */
    private Map<UUID, Long> creditsPrecedents(ExerciceBudgetaireEntity exercice,
                                              Collection<LigneBudgetaireEntity> lignesTouchees) {
        Map<UUID, Long> credits = new HashMap<>();
        lignesTouchees.forEach(l -> credits.put(l.getId(), 0L));
        exerciceRepository.findByAnnee(exercice.getAnnee() - 1).ifPresent(precedent -> {
            Map<UUID, UUID> anciennes = new HashMap<>();
            lignesTouchees.forEach(l -> anciennes.put(LigneBudgetaireAdapter.identifiantPour(precedent.getId(),
                    l.getStructureId(), l.getElementId(), l.getNatureId()), l.getId()));
            ligneRepository.findAllById(anciennes.keySet())
                    .forEach(a -> credits.put(anciennes.get(a.getId()), a.getCreditInitial()));
            if (precedent.getEtat() == EtatExercice.EXECUTOIRE || precedent.getEtat() == EtatExercice.CLOS) {
                situationRepository.findAllById(anciennes.keySet())
                        .forEach(s -> credits.put(anciennes.get(s.getLigneId()), s.getCreditOuvert()));
            }
        });
        return credits;
    }

    private void controlerNatures(Set<UUID> natures) {
        if (natures.isEmpty()) {
            throw new RequeteInvalideException("NATURES_OBLIGATOIRES",
                    "Choisissez au moins une nature de dépense obligatoire (salaires, cotisations, loyers…).");
        }
        List<NatureBudgetaireEntity> trouvees = natureRepository.findAllById(natures);
        if (trouvees.size() != natures.size()) {
            throw new RequeteInvalideException("NATURE_INTROUVABLE", "Une des natures choisies n'existe pas.");
        }
        trouvees.stream().filter(n -> n.getSens() != SensBudgetaire.DEPENSE).findFirst().ifPresent(n -> {
            throw new RequeteInvalideException("NATURE_DE_RECETTE", "« " + n.getLibelle()
                    + " » est une nature de recette : le régime transitoire n'autorise que des dépenses.");
        });
    }

    private static void exigerPasExecutoire(ExerciceBudgetaireEntity exercice) {
        if (exercice.getEtat() == EtatExercice.EXECUTOIRE || exercice.getEtat() == EtatExercice.CLOS) {
            throw new ConflitMetierException("BUDGET_DEJA_EXECUTOIRE", "Le budget " + exercice.getAnnee()
                    + " a déjà été rendu exécutoire : le régime transitoire n'a plus d'objet.");
        }
    }

    private ExerciceBudgetaireEntity exercice(int annee) {
        return exerciceRepository.findByAnnee(annee)
                .orElseThrow(() -> new RessourceIntrouvableException("L'exercice " + annee + " n'existe pas."));
    }

    private RegimeTransitoireOutput sortie(ExerciceBudgetaireEntity exercice, RegimeTransitoireEntity regime) {
        boolean avantDecision = exercice.getEtat() != EtatExercice.EXECUTOIRE && exercice.getEtat() != EtatExercice.CLOS;
        List<LigneTransitoire> ouvertes = List.of();
        if (avantDecision && regime.enVigueur()) {
            List<LigneBudgetaireEntity> concernees = ligneRepository.findByExerciceId(exercice.getId()).stream()
                    .filter(l -> regime.getNatures().contains(l.getNatureId())).toList();
            Map<UUID, Long> precedents = creditsPrecedents(exercice, concernees);
            Map<UUID, PlafondLigne> plafonds = plafonds(exercice, regime, concernees, LocalDate.now(horloge));
            Map<UUID, Long> consommes = new HashMap<>();
            situationRepository.findAllById(plafonds.keySet())
                    .forEach(s -> consommes.put(s.getLigneId(), s.getMisDeCote() + s.getEngage()));
            ouvertes = concernees.stream().map(l -> new LigneTransitoire(l.getId(),
                            lignes.getObject().libelle(l.getId()), precedents.get(l.getId()),
                            plafonds.get(l.getId()).montant(), consommes.getOrDefault(l.getId(), 0L)))
                    .sorted(Comparator.comparing(LigneTransitoire::libelle)).toList();
        }
        List<NatureAutorisee> natures = natureRepository.findAllById(regime.getNatures()).stream()
                .map(n -> new NatureAutorisee(n.getId(), n.getCode(), n.getLibelle()))
                .sorted(Comparator.comparing(NatureAutorisee::code)).toList();
        NomsActeurs noms = circuit.noms(Stream.of(regime.getAutorisePar(), regime.getLevePar()));
        return new RegimeTransitoireOutput(exercice.getAnnee(), true, avantDecision && regime.enVigueur(),
                regime.getReferenceActe(), regime.getMotif(), natures, noms.de(regime.getAutorisePar()),
                regime.getAutoriseLe(), noms.de(regime.getLevePar()),
                regime.getLeveLe(), ouvertes);
    }
}

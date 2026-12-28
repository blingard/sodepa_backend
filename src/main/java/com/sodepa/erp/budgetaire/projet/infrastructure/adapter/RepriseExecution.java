package com.sodepa.erp.budgetaire.projet.infrastructure.adapter;

import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.CompteursAuJour;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.CompteursAuJour.Periode;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.Compteur;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.application.inputs.CreerLigneInput;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.budgetaire.projet.application.TypeProposition;
import com.sodepa.erp.budgetaire.projet.application.VoletBudget;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.NomsDimensions.Noms;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.PropositionEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.PropositionLigneEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.PropositionLigneRepository;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Propositions de départ tirées de l'exercice en cours (US-BUD-509).
 *
 * <p>
 * Une dépense repart de son crédit ouvert, avec l'engagé et le liquidé en
 * regard ; un produit, des recettes des douze derniers mois, qui enjambent
 * d'ordinaire deux exercices.
 * </p>
 */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RepriseExecution {

    private final ExerciceBudgetaireRepository exerciceRepository;
    private final LigneBudgetaireRepository ligneRepository;
    private final PropositionLigneRepository propositionLigneRepository;
    private final LigneBudgetaireAdapter lignesBudget;
    private final CompteursAuJour compteurs;
    private final NomsDimensions dimensions;
    private final Clock horloge;

    record Reprise(List<PropositionLigneEntity> lignes, List<String> ignorees) {
    }

    private record Combinaison(UUID structureId, UUID elementId, UUID natureId) {
    }

    Reprise lire(ExerciceBudgetaireEntity prepare, PropositionEntity proposition, String auteur) {
        int annee = prepare.getAnnee() - 1;
        ExerciceBudgetaireEntity enCours = exerciceRepository.findByAnnee(annee)
                .filter(x -> x.getEtat() == EtatExercice.EXECUTOIRE || x.getEtat() == EtatExercice.CLOS)
                .orElseThrow(() -> new ConflitMetierException("BUDGET_NON_EXECUTOIRE",
                        "Le budget " + annee + " n'est pas exécuté dans l'ERP : il n'y a rien à reprendre."));
        LocalDate jour = LocalDate.now(horloge);
        Map<Combinaison, Long> recettes = recettesDesDouzeMois(annee, jour);
        Noms noms = dimensions.lire();
        Set<Combinaison> saisies = propositionLigneRepository.findByPropositionIdIn(List.of(proposition.getId()))
                .stream().map(l -> new Combinaison(l.getStructureId(), l.getElementId(), l.getNatureId()))
                .collect(Collectors.toSet());
        Map<UUID, Periode> periodes = compteurs.lire(enCours.getId(), enCours.getDateDebut(), jour);
        List<PropositionLigneEntity> reprises = new ArrayList<>();
        Set<String> ignorees = new TreeSet<>();
        for (LigneBudgetaireEntity l : ligneRepository.findByExerciceId(enCours.getId())) {
            Combinaison combinaison = new Combinaison(l.getStructureId(), l.getElementId(), l.getNatureId());
            if (!concerne(l, proposition, noms) || saisies.contains(combinaison)) {
                continue;
            }
            ElementProgrammatiqueEntity element = noms.element(l.getElementId());
            if (proposition.getType() == TypeProposition.PPA && element.getNiveau() != NiveauProgrammatique.TACHE) {
                ignorees.add(element.getCode() + " : activité à décliner d'abord en tâches");
                continue;
            }
            boolean depense = noms.depense(l.getNatureId());
            Periode p = periodes.getOrDefault(l.getId(), Periode.VIDE);
            long credit = depense ? p.solde(Compteur.CREDIT_OUVERT) : l.getCreditInitial();
            long realise = depense ? p.solde(Compteur.LIQUIDE) : recettes.getOrDefault(combinaison, 0L);
            Constats constats = new Constats();
            lignesBudget.controlerCreation(new CreerLigneInput(prepare.getId(), l.getStructureId(), l.getElementId(),
                    l.getNatureId(), l.getSourceId(), credit), constats);
            if (!constats.liste().isEmpty()) {
                ignorees.add(noms.reference(l.getElementId(), l.getNatureId()) + " : "
                        + constats.liste().getFirst().message());
                continue;
            }
            reprises.add(PropositionLigneEntity.builder().id(UUID.randomUUID()).propositionId(proposition.getId())
                    .volet(proposition.getType() == TypeProposition.PPA ? VoletBudget.ACTIVITES
                            : VoletBudget.de(noms.nature(l.getNatureId())))
                    .structureId(l.getStructureId()).elementId(l.getElementId()).natureId(l.getNatureId())
                    .sourceId(l.getSourceId()).montant(depense ? credit : Math.max(0, realise)).creditPrecedent(credit)
                    .engagePrecedent(depense ? p.solde(Compteur.ENGAGE) : null).realisePrecedent(realise)
                    .saisiePar(auteur).saisieLe(horloge.instant()).build());
        }
        return new Reprise(reprises, List.copyOf(ignorees));
    }

    /** Un PPA reprend les dépenses de son programme ; un avant-projet, tout ce que porte la structure. */
    private static boolean concerne(LigneBudgetaireEntity l, PropositionEntity proposition, Noms noms) {
        if (proposition.getType() == TypeProposition.AVANT_PROJET) {
            return l.getStructureId().equals(proposition.getStructureId());
        }
        return noms.depense(l.getNatureId())
                && proposition.getProgrammeId().equals(noms.nomenclature().programmeDe(l.getElementId()));
    }

    private Map<Combinaison, Long> recettesDesDouzeMois(int annee, LocalDate jour) {
        LocalDate debut = jour.minusYears(1).plusDays(1);
        Map<Combinaison, Long> recettes = new HashMap<>();
        for (int a = annee - 1; a <= annee; a++) {
            exerciceRepository.findByAnnee(a).ifPresent(x -> {
                Map<UUID, Periode> periodes = compteurs.lire(x.getId(), debut, jour);
                ligneRepository.findByExerciceId(x.getId()).stream().filter(l -> periodes.containsKey(l.getId()))
                        .forEach(l -> recettes.merge(new Combinaison(l.getStructureId(), l.getElementId(),
                                l.getNatureId()), periodes.get(l.getId()).variation(Compteur.REALISE), Long::sum));
            });
        }
        return recettes;
    }
}

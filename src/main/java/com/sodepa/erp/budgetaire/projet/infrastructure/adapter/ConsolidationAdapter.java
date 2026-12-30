package com.sodepa.erp.budgetaire.projet.infrastructure.adapter;

import com.sodepa.erp.budgetaire.campagne.application.ActeurCampagne;
import com.sodepa.erp.budgetaire.campagne.application.EtapeCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.CampagneEnCours;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.ChronogrammeCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.DestinatairesCampagne;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.projet.application.EtatProjet;
import com.sodepa.erp.budgetaire.projet.application.outputs.ProjetBudgetOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.NomsDimensions.Noms;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.ArbitrageEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.OrigineProjetEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.ProjetBudgetEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.ProjetLigneEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.PropositionEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.PropositionLigneEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.ArbitrageRepository;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.OrigineProjetRepository;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.ProjetBudgetRepository;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.ProjetLigneRepository;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.PropositionLigneRepository;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.PropositionRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Consolidation des propositions en un projet de budget (US-BUD-510).
 *
 * <p>
 * Elle se relance tant que les débats sont ouverts : chaque passage produit un
 * projet et remplace le précédent, dont les arbitrages suivent pour les lignes
 * que personne n'a changées.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ConsolidationAdapter {

    private static final int MANQUANTS_MAX = 4000;

    private final ProjetBudgetRepository projetRepository;
    private final ProjetLigneRepository ligneRepository;
    private final OrigineProjetRepository origineRepository;
    private final ArbitrageRepository arbitrageRepository;
    private final PropositionRepository propositionRepository;
    private final PropositionLigneRepository propositionLigneRepository;
    private final AvancementPropositions avancement;
    private final NomsDimensions dimensions;
    private final LectureProjet lecture;
    private final CampagneEnCours enCours;
    private final ChronogrammeCampagne chronogramme;
    private final DestinatairesCampagne destinataires;
    private final UtilsService utilsService;
    private final Clock horloge;

    @Transactional
    public ProjetBudgetOutput consoliderProjet(Integer annee) {
        utilsService.hasPermission(Permissions.CONSOLIDER_BUDGET_PROJET);
        ExerciceBudgetaireEntity exercice = enCours.ouverte(annee);
        List<PropositionEntity> propositions = propositionRepository.findByExerciceId(exercice.getId()).stream()
                .filter(p -> p.getCircuit().soumis() && p.getSansObjetMotif() == null).toList();
        if (propositions.isEmpty()) {
            throw new ConflitMetierException("AUCUNE_PROPOSITION", "Aucune proposition n'est transmise pour "
                    + annee + " : il n'y a rien à consolider.");
        }
        ProjetBudgetEntity ancien = projetRepository.findByExerciceIdOrderByNumeroDesc(exercice.getId()).stream()
                .findFirst().map(p -> lecture.verrouiller(exercice, p.getNumero(), EtatProjet.CONSOLIDE,
                        EtatProjet.ARBITRE)).orElse(null);
        String moi = utilsService.getCurrentUserData().userId();
        List<String> manquants = manquants(exercice.getId());
        ProjetBudgetEntity projet = projetRepository.saveAndFlush(ProjetBudgetEntity.builder().id(UUID.randomUUID())
                .exerciceId(exercice.getId()).numero(ancien == null ? 1 : ancien.getNumero() + 1)
                .etat(EtatProjet.CONSOLIDE).manquants(manquants.isEmpty() ? null : enTexte(manquants))
                .consolidePar(moi).consolideLe(horloge.instant()).build());
        List<ProjetLigneEntity> lignes = additionner(projet, propositions);
        if (ancien != null) {
            reprendreArbitrages(ligneRepository.findByProjetId(ancien.getId()), lignes);
            ancien.setEtat(EtatProjet.REMPLACE);
            projetRepository.save(ancien);
        }
        ligneRepository.flush();
        chronogramme.faite(exercice.getId(), EtapeCampagne.CONSOLIDATION_BUDGET);
        if (manquants.isEmpty()) {
            chronogramme.faite(exercice.getId(), EtapeCampagne.INTEGRATION);
        }
        chronogramme.aRefaire(exercice.getId(), EtapeCampagne.DEBATS);
        destinataires.prevenir(ActeurCampagne.GROUPE_DE_TRAVAIL, exercice.getId(), moi, "Projet de budget consolidé",
                "Le projet de budget " + annee + " n° " + projet.getNumero() + " réunit " + propositions.size()
                        + " proposition(s) en " + lignes.size() + " ligne(s)" + (manquants.isEmpty() ? "."
                        : " ; il en manque " + manquants.size() + "."));
        log.info("Projet de budget {} n° {} consolidé : {} ligne(s), {} proposition(s) manquante(s).", annee,
                projet.getNumero(), lignes.size(), manquants.size());
        return lecture.fiche(exercice, projet);
    }

    private record Combinaison(UUID structureId, UUID elementId, UUID natureId) {
    }

    /** Une ligne par combinaison ; sa source est celle de la plus grosse proposition. */
    private List<ProjetLigneEntity> additionner(ProjetBudgetEntity projet, List<PropositionEntity> propositions) {
        Map<Combinaison, List<PropositionLigneEntity>> parCle = propositionLigneRepository.findByPropositionIdIn(
                propositions.stream().map(PropositionEntity::getId).toList()).stream()
                .sorted(Comparator.comparingLong(PropositionLigneEntity::getMontant).reversed())
                .collect(Collectors.groupingBy(l -> new Combinaison(l.getStructureId(), l.getElementId(),
                        l.getNatureId()), LinkedHashMap::new, Collectors.toList()));
        List<ProjetLigneEntity> lignes = new ArrayList<>();
        List<OrigineProjetEntity> origines = new ArrayList<>();
        parCle.forEach((cle, additionnees) -> {
            ProjetLigneEntity ligne = ProjetLigneEntity.builder().id(UUID.randomUUID()).projetId(projet.getId())
                    .structureId(cle.structureId()).elementId(cle.elementId()).natureId(cle.natureId())
                    .sourceId(additionnees.stream().map(PropositionLigneEntity::getSourceId).filter(Objects::nonNull)
                            .findFirst().orElse(null))
                    .propose(additionnees.stream().mapToLong(PropositionLigneEntity::getMontant).sum()).build();
            lignes.add(ligne);
            additionnees.forEach(l -> origines.add(OrigineProjetEntity.builder().id(UUID.randomUUID())
                    .projetLigneId(ligne.getId()).propositionId(l.getPropositionId()).montant(l.getMontant())
                    .justification(l.getJustification()).build()));
        });
        List<ProjetLigneEntity> enregistrees = ligneRepository.saveAllAndFlush(lignes);
        origineRepository.saveAll(origines);
        return enregistrees;
    }

    /** Une ligne dont la proposition a changé se débat de nouveau. */
    private void reprendreArbitrages(List<ProjetLigneEntity> anciennes, List<ProjetLigneEntity> nouvelles) {
        Map<Combinaison, ProjetLigneEntity> arbitrees = anciennes.stream().filter(l -> l.getArbitre() != null)
                .collect(Collectors.toMap(ConsolidationAdapter::cle, Function.identity()));
        for (ProjetLigneEntity l : nouvelles) {
            ProjetLigneEntity ancienne = arbitrees.get(cle(l));
            if (ancienne != null && ancienne.getPropose() == l.getPropose()) {
                l.setArbitre(ancienne.getArbitre());
                l.setCommentaire(ancienne.getCommentaire());
                l.setArbitrePar(ancienne.getArbitrePar());
                l.setArbitreLe(ancienne.getArbitreLe());
                ligneRepository.save(l);
                arbitrageRepository.save(ArbitrageEntity.builder().id(UUID.randomUUID()).projetLigneId(l.getId())
                        .avant(l.getPropose()).apres(l.getArbitre()).commentaire(l.getCommentaire())
                        .arbitrePar(l.getArbitrePar()).arbitreLe(l.getArbitreLe()).build());
            }
        }
    }

    private static Combinaison cle(ProjetLigneEntity l) {
        return new Combinaison(l.getStructureId(), l.getElementId(), l.getNatureId());
    }

    private List<String> manquants(UUID exerciceId) {
        Noms noms = dimensions.lire();
        return Stream.concat(avancement.programmesEnRetard(exerciceId).stream()
                        .map(p -> p.getCode() + " — " + p.getLibelle()).sorted(),
                avancement.structuresEnRetard(exerciceId).stream().map(s -> noms.structure(s.getId())).sorted()).toList();
    }

    /** La colonne est bornée ; au-delà, seul le nombre compte. */
    private static String enTexte(List<String> manquants) {
        String tous = String.join("\n", manquants);
        if (tous.length() <= MANQUANTS_MAX) {
            return tous;
        }
        String coupe = tous.substring(0, tous.lastIndexOf('\n', MANQUANTS_MAX - 40));
        return coupe + "\n… et " + (manquants.size() - coupe.split("\n").length) + " autres";
    }
}

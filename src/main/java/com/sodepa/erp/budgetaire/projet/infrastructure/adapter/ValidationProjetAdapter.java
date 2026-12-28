package com.sodepa.erp.budgetaire.projet.infrastructure.adapter;

import com.sodepa.erp.budgetaire.campagne.application.ActeurCampagne;
import com.sodepa.erp.budgetaire.campagne.application.EtapeCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.CampagneEnCours;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.ChronogrammeCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.DestinatairesCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.MembresGroupe;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.application.inputs.CreerLigneInput;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.projet.application.EtatProjet;
import com.sodepa.erp.budgetaire.projet.application.inputs.MotifProjetInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.ProjetInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.ProjetBudgetOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.NomsDimensions.Noms;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.ProjetBudgetEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.ProjetLigneEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.ProjetBudgetRepository;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.ProjetLigneRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;
import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Validation interne du projet de budget (US-BUD-512).
 *
 * <p>
 * Le groupe valide, puis le Directeur Général. Sa validation écrit les lignes
 * de l'exercice : le Conseil d'Administration approuve ce budget-là
 * (US-BUD-102), que la décision du DG rend ensuite exécutoire (US-BUD-103).
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ValidationProjetAdapter {

    private static final int REFUS_MONTRES = 5;

    private final ProjetBudgetRepository projetRepository;
    private final ProjetLigneRepository ligneRepository;
    private final LigneBudgetaireRepository budgetRepository;
    private final LigneBudgetaireAdapter lignesBudget;
    private final NomsDimensions dimensions;
    private final LectureProjet lecture;
    private final CampagneEnCours enCours;
    private final ChronogrammeCampagne chronogramme;
    private final MembresGroupe groupe;
    private final DestinatairesCampagne destinataires;
    private final UtilsService utilsService;
    private final Clock horloge;

    @Transactional
    public ProjetBudgetOutput validerParLeGroupe(ProjetInput input) {
        utilsService.hasPermission(Permissions.GET_BUDGET_CAMPAGNE_INFO);
        ExerciceBudgetaireEntity exercice = enCours.ouverte(input.annee());
        groupe.exigerBureau(exercice.getId());
        ProjetBudgetEntity projet = lecture.verrouiller(exercice, input.numero(), EtatProjet.ARBITRE);
        // Ce que le DG ne pourrait pas valider se corrige avant de lui être présenté.
        controler(exercice, ligneRepository.findByProjetId(projet.getId()));
        projet.setEtat(EtatProjet.VALIDE_GROUPE);
        projet.setGroupePar(moi());
        projet.setGroupeLe(horloge.instant());
        projet.setMotifRefus(null);
        projetRepository.saveAndFlush(projet);
        ProjetBudgetOutput fiche = lecture.fiche(exercice, projet);
        destinataires.prevenir(ActeurCampagne.DIRECTION_GENERALE, exercice.getId(), moi(), "Projet de budget à valider",
                "Le groupe de travail a validé le projet de budget " + exercice.getAnnee() + " : "
                        + fcfa(fiche.depenses()) + " de dépenses, " + fcfa(fiche.recettes()) + " de recettes.");
        return fiche;
    }

    @Transactional
    public ProjetBudgetOutput validerProjet(ProjetInput input) {
        utilsService.hasPermission(Permissions.VALIDER_BUDGET_PROJET);
        ExerciceBudgetaireEntity exercice = enCours.ouverte(input.annee());
        ProjetBudgetEntity projet = lecture.verrouiller(exercice, input.numero(), EtatProjet.VALIDE_GROUPE);
        exigerAutrePersonne(projet);
        List<ProjetLigneEntity> lignes = ligneRepository.findByProjetId(projet.getId());
        controler(exercice, lignes);
        projet.setEtat(EtatProjet.VALIDE_DG);
        projet.setValidePar(moi());
        projet.setValideLe(horloge.instant());
        projetRepository.saveAndFlush(projet);
        budgetRepository.saveAllAndFlush(lignes.stream().map(l -> LigneBudgetaireEntity.builder()
                .id(LigneBudgetaireAdapter.identifiantPour(exercice.getId(), l.getStructureId(), l.getElementId(),
                        l.getNatureId())).exerciceId(exercice.getId()).structureId(l.getStructureId())
                .elementId(l.getElementId()).natureId(l.getNatureId()).sourceId(l.getSourceId())
                .creditInitial(l.getRetenu()).projetId(projet.getId()).creePar(projet.getGroupePar())
                .creeLe(projet.getGroupeLe()).validePar(moi()).valideLe(horloge.instant()).build()).toList());
        chronogramme.faite(exercice.getId(), EtapeCampagne.VALIDATION_INTERNE);
        ProjetBudgetOutput fiche = lecture.fiche(exercice, projet);
        String message = "Le Directeur Général a validé le projet de budget " + exercice.getAnnee() + " : "
                + fcfa(fiche.depenses()) + " de dépenses. Il peut être présenté au Conseil d'Administration.";
        destinataires.prevenir(Stream.of(ActeurCampagne.GROUPE_DE_TRAVAIL, ActeurCampagne.SERVICE_DU_BUDGET,
                ActeurCampagne.SECRETARIAT_DG).flatMap(a -> destinataires.comptes(a, exercice.getId()).stream())
                .collect(Collectors.toSet()), moi(), "Projet de budget validé", message);
        log.info("Projet de budget {} n° {} validé en interne : {} ligne(s) chargée(s).", exercice.getAnnee(),
                projet.getNumero(), lignes.size());
        return fiche;
    }

    /** Le projet revient à l'état arbitré : le groupe corrige, puis valide de nouveau. */
    @Transactional
    public ProjetBudgetOutput refuserProjet(MotifProjetInput input) {
        utilsService.hasPermission(Permissions.VALIDER_BUDGET_PROJET);
        ExerciceBudgetaireEntity exercice = enCours.ouverte(input.annee());
        ProjetBudgetEntity projet = lecture.verrouiller(exercice, input.numero(), EtatProjet.VALIDE_GROUPE);
        projet.setMotifRefus(texte(input.motif(), 1000, "MOTIF_OBLIGATOIRE", "Indiquez le motif du refus."));
        projet.setEtat(EtatProjet.ARBITRE);
        projetRepository.saveAndFlush(projet);
        destinataires.prevenir(ActeurCampagne.GROUPE_DE_TRAVAIL, exercice.getId(), moi(), "Projet de budget refusé",
                "Le Directeur Général renvoie le projet de budget " + exercice.getAnnee() + " : "
                        + projet.getMotifRefus());
        return lecture.fiche(exercice, projet);
    }

    private void exigerAutrePersonne(ProjetBudgetEntity projet) {
        if (moi().equals(projet.getGroupePar())) {
            throw new ConflitMetierException("DECISION_PAR_LE_DEMANDEUR",
                    "Vous avez validé ce projet au nom du groupe de travail : une autre personne le valide en interne.");
        }
    }

    /** Une dimension a pu être désactivée depuis la proposition. */
    private void controler(ExerciceBudgetaireEntity exercice, List<ProjetLigneEntity> lignes) {
        if (budgetRepository.existsByExerciceId(exercice.getId())) {
            throw new ConflitMetierException("BUDGET_DEJA_SAISI", "Le budget " + exercice.getAnnee()
                    + " a déjà des lignes, saisies ou importées : retirez-les avant de valider le projet.");
        }
        Noms noms = dimensions.lire();
        List<String> refus = new ArrayList<>();
        for (ProjetLigneEntity l : lignes) {
            Constats constats = new Constats();
            lignesBudget.controlerCreation(new CreerLigneInput(exercice.getId(), l.getStructureId(), l.getElementId(),
                    l.getNatureId(), l.getSourceId(), l.getRetenu()), constats);
            constats.liste().stream().findFirst().ifPresent(c -> refus.add(
                    noms.reference(l.getElementId(), l.getNatureId()) + " : " + c.message()));
        }
        if (!refus.isEmpty()) {
            throw new ConflitMetierException("LIGNES_REFUSEES", refus.size() + " ligne(s) ne peuvent pas entrer au budget. "
                    + String.join(" ", refus.stream().limit(REFUS_MONTRES).toList()), Map.of("lignes", refus));
        }
    }

    private String moi() {
        return utilsService.getCurrentUserData().userId();
    }
}

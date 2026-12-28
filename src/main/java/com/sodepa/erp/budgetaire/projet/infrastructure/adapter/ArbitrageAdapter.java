package com.sodepa.erp.budgetaire.projet.infrastructure.adapter;

import com.sodepa.erp.budgetaire.campagne.application.ActeurCampagne;
import com.sodepa.erp.budgetaire.campagne.application.EtapeCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.CampagneEnCours;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.ChronogrammeCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.DestinatairesCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.MembresGroupe;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.ProgrammesCampagne;
import com.sodepa.erp.budgetaire.projet.application.EtatProjet;
import com.sodepa.erp.budgetaire.projet.application.inputs.ArbitrerInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.FixerPlafondInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.ProjetInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.LigneProjetDetailOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.ProjetBudgetOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.ArbitrageEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.PlafondEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.ProjetBudgetEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.entities.ProjetLigneEntity;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.ArbitrageRepository;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.PlafondRepository;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.ProjetBudgetRepository;
import com.sodepa.erp.budgetaire.projet.infrastructure.repo.ProjetLigneRepository;
import com.sodepa.erp.budgetaire.structure.infrastructure.repo.StructureBudgetaireRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;
import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/** Débats budgétaires : montants arbitrés, plafonds et fin des débats (US-BUD-511). */
@Service
@RequiredArgsConstructor
@Slf4j
public class ArbitrageAdapter {

    private final ProjetBudgetRepository projetRepository;
    private final ProjetLigneRepository ligneRepository;
    private final ArbitrageRepository arbitrageRepository;
    private final PlafondRepository plafondRepository;
    private final StructureBudgetaireRepository structureRepository;
    private final LectureProjet lecture;
    private final NomsDimensions dimensions;
    private final ProgrammesCampagne programmes;
    private final CampagneEnCours enCours;
    private final ChronogrammeCampagne chronogramme;
    private final MembresGroupe groupe;
    private final DestinatairesCampagne destinataires;
    private final UtilsService utilsService;
    private final Clock horloge;

    @Transactional
    public LigneProjetDetailOutput arbitrer(ArbitrerInput input) {
        ExerciceBudgetaireEntity exercice = ouvert(input.annee());
        ProjetBudgetEntity projet = lecture.verrouiller(exercice, input.numero(), EtatProjet.CONSOLIDE,
                EtatProjet.ARBITRE);
        ProjetLigneEntity ligne = lecture.ligneDe(projet, input.ligneId());
        if (!lecture.arbitrable(exercice, projet, dimensions.lire()).test(ligne)) {
            throw new AccesRefuseException(
                    "Cette ligne s'arbitre par le groupe de travail ou par le chef de son programme.");
        }
        long montant = montant(input.montant());
        String commentaire = texte(input.commentaire(), 1000, "COMMENTAIRE_OBLIGATOIRE", "Expliquez l'arbitrage.");
        if (montant == ligne.actuel()) {
            throw new RequeteInvalideException("MONTANT_INCHANGE", "La ligne est déjà à " + fcfa(montant) + ".");
        }
        String moi = utilsService.getCurrentUserData().userId();
        arbitrageRepository.save(ArbitrageEntity.builder().id(UUID.randomUUID()).projetLigneId(ligne.getId())
                .avant(ligne.actuel()).apres(montant).commentaire(commentaire).arbitrePar(moi)
                .arbitreLe(horloge.instant()).build());
        ligne.setArbitre(montant);
        ligne.setCommentaire(commentaire);
        ligne.setArbitrePar(moi);
        ligne.setArbitreLe(horloge.instant());
        if (projet.getEtat() == EtatProjet.ARBITRE) {
            // Reprise après un refus du DG : le montant retenu suit.
            ligne.setRetenu(montant);
        }
        ligneRepository.saveAndFlush(ligne);
        return lecture.detail(exercice, projet, ligne);
    }

    /** Un plafond avertit, il ne bloque pas : les débats partent des propositions qui le dépassent. */
    @Transactional
    public void fixerPlafond(FixerPlafondInput input) {
        ExerciceBudgetaireEntity exercice = ouvert(input.annee());
        if (!utilsService.detientUnePermission(Permissions.CONSOLIDER_BUDGET_PROJET)) {
            groupe.exigerBureau(exercice.getId());
        }
        if ((input.programmeId() == null) == (input.structureId() == null)) {
            throw new RequeteInvalideException("PLAFOND_SANS_OBJET", "Désignez un programme ou une structure.");
        }
        if (input.programmeId() != null) {
            programmes.programme(input.programmeId());
        } else if (!structureRepository.existsById(input.structureId())) {
            throw new RessourceIntrouvableException("Cette structure n'existe pas.");
        }
        Optional<PlafondEntity> existant = plafondRepository.findByExerciceId(exercice.getId()).stream()
                .filter(p -> Objects.equals(p.getProgrammeId(), input.programmeId())
                        && Objects.equals(p.getStructureId(), input.structureId())).findFirst();
        if (input.montant() == null) {
            existant.ifPresent(plafondRepository::delete);
            plafondRepository.flush();
            return;
        }
        PlafondEntity plafond = existant.orElseGet(() -> PlafondEntity.builder().id(UUID.randomUUID())
                .exerciceId(exercice.getId()).programmeId(input.programmeId()).structureId(input.structureId()).build());
        plafond.setMontant(montant(input.montant()));
        plafond.setFixePar(utilsService.getCurrentUserData().userId());
        plafond.setFixeLe(horloge.instant());
        plafondRepository.saveAndFlush(plafond);
    }

    /** Fin des débats : le montant en vigueur de chaque ligne devient le montant retenu. */
    @Transactional
    public ProjetBudgetOutput cloreDebats(ProjetInput input) {
        ExerciceBudgetaireEntity exercice = ouvert(input.annee());
        groupe.exigerBureau(exercice.getId());
        ProjetBudgetEntity projet = lecture.verrouiller(exercice, input.numero(), EtatProjet.CONSOLIDE);
        List<ProjetLigneEntity> lignes = ligneRepository.findByProjetId(projet.getId());
        lignes.forEach(l -> l.setRetenu(l.actuel()));
        ligneRepository.saveAll(lignes);
        String moi = utilsService.getCurrentUserData().userId();
        projet.setEtat(EtatProjet.ARBITRE);
        projet.setArbitrePar(moi);
        projet.setArbitreLe(horloge.instant());
        projetRepository.saveAndFlush(projet);
        chronogramme.faite(exercice.getId(), EtapeCampagne.INTEGRATION);
        chronogramme.faite(exercice.getId(), EtapeCampagne.DEBATS);
        ProjetBudgetOutput fiche = lecture.fiche(exercice, projet);
        destinataires.prevenir(ActeurCampagne.GROUPE_DE_TRAVAIL, exercice.getId(), moi, "Débats budgétaires clos",
                "Le projet de budget " + exercice.getAnnee() + " est arbitré à " + fcfa(fiche.depenses())
                        + " de dépenses. Le groupe de travail peut le valider.");
        return fiche;
    }

    private ExerciceBudgetaireEntity ouvert(Integer annee) {
        utilsService.hasPermission(Permissions.GET_BUDGET_CAMPAGNE_INFO);
        return enCours.ouverte(annee);
    }

    private static long montant(Long montant) {
        if (montant == null || montant < 0 || montant > LigneBudgetaireAdapter.CREDIT_MAX) {
            throw new RequeteInvalideException("MONTANT_INVALIDE",
                    "Le montant est en FCFA, positif ou nul, inférieur à mille milliards.");
        }
        return montant;
    }
}

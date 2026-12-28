package com.sodepa.erp.budgetaire.campagne.infrastructure.adapter;

import com.sodepa.erp.budgetaire.campagne.application.EtapeCampagne;
import com.sodepa.erp.budgetaire.campagne.application.EtatEtape;
import com.sodepa.erp.budgetaire.campagne.infrastructure.entities.CampagneEntity;
import com.sodepa.erp.budgetaire.campagne.infrastructure.entities.EtapeCampagneEntity;
import com.sodepa.erp.budgetaire.campagne.infrastructure.repo.EtapeCampagneRepository;
import com.sodepa.erp.budgetaire.commun.JoursOuvres;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Tient le chronogramme : propose les 25 échéances, les décale, et marque les
 * étapes que l'ERP constate lui-même (US-BUD-501, US-BUD-502).
 *
 * <p>
 * Les autres actes du budget appellent {@link #faite} sans savoir si une
 * campagne existe : le premier exercice s'est préparé sans elle, par import.
 * </p>
 */
@Component
@RequiredArgsConstructor
public class ChronogrammeCampagne {

    private final EtapeCampagneRepository etapeRepository;
    private final UtilsService utilsService;
    private final Clock horloge;

    /** Les étapes de la procédure, chacune à son délai en jours ouvrés après la précédente. */
    static List<EtapeCampagneEntity> proposer(UUID campagneId, LocalDate depart) {
        List<EtapeCampagneEntity> etapes = new ArrayList<>();
        LocalDate precedente = depart;
        for (EtapeCampagne e : EtapeCampagne.values()) {
            precedente = JoursOuvres.apres(precedente, e.delai());
            etapes.add(EtapeCampagneEntity.builder().id(UUID.randomUUID()).campagneId(campagneId).numero(e.numero())
                    .delai(e.delai()).echeance(precedente).build());
        }
        return etapes;
    }

    /**
     * Déplace une échéance : son délai change, les suivantes gardent le leur et
     * se décalent d'autant. Une étape déjà faite garde son échéance.
     */
    static void deplacer(CampagneEntity campagne, List<EtapeCampagneEntity> etapes, int numero, LocalDate echeance) {
        LocalDate precedente = numero == 1 ? campagne.getCirculaireRecueLe() : etapes.get(numero - 2).getEcheance();
        if (echeance.isBefore(precedente)) {
            throw new RequeteInvalideException("ECHEANCE_AVANT_LA_PRECEDENTE",
                    "L'échéance ne peut pas précéder celle de l'étape d'avant.");
        }
        EtapeCampagneEntity deplacee = etapes.get(numero - 1);
        deplacee.setDelai(JoursOuvres.entre(precedente, echeance));
        deplacee.setEcheance(echeance);
        deplacee.setRelanceeLe(null);
        LocalDate courante = echeance;
        for (EtapeCampagneEntity e : etapes.subList(numero, etapes.size())) {
            courante = JoursOuvres.apres(courante, e.getDelai());
            if (e.getFaiteLe() == null) {
                e.setEcheance(courante);
            }
        }
    }

    /** Marque une étape faite ; sans effet si l'exercice n'a pas de campagne ou si l'étape l'est déjà. */
    @Transactional
    public void faite(UUID exerciceId, EtapeCampagne etape) {
        etapeRepository.trouver(exerciceId, etape.numero()).filter(e -> e.getFaiteLe() == null)
                .ifPresent(e -> marquer(e, null));
    }

    /** Un travail rendu à son auteur rouvre l'étape qu'il avait terminée. */
    @Transactional
    public void aRefaire(UUID exerciceId, EtapeCampagne etape) {
        etapeRepository.trouver(exerciceId, etape.numero()).ifPresent(this::rouvrir);
    }

    void marquer(EtapeCampagneEntity e, String observation) {
        UUID auteur = utilsService.getCurrentUserIdOrNull();
        e.setFaiteLe(LocalDate.now(horloge));
        e.setFaitePar(auteur == null ? null : auteur.toString());
        e.setObservation(observation);
        etapeRepository.save(e);
    }

    void rouvrir(EtapeCampagneEntity e) {
        e.setFaiteLe(null);
        e.setFaitePar(null);
        e.setObservation(null);
        etapeRepository.save(e);
    }

    /** Une étape est en cours quand la précédente est faite, ou que son échéance est passée. */
    static EtatEtape etat(EtapeCampagneEntity e, EtapeCampagneEntity precedente, LocalDate aujourdhui) {
        if (e.getFaiteLe() != null) {
            return EtatEtape.FAITE;
        }
        if (aujourdhui.isAfter(e.getEcheance())) {
            return EtatEtape.EN_RETARD;
        }
        boolean commencee = precedente == null || precedente.getFaiteLe() != null
                || !aujourdhui.isBefore(precedente.getEcheance());
        return commencee ? EtatEtape.EN_COURS : EtatEtape.A_VENIR;
    }
}

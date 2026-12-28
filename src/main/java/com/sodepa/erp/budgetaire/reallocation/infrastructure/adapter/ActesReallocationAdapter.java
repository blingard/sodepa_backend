package com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.reallocation.application.ActionReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.GesteReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.TypePieceReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ActeReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.ReponseTutelleInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.ReallocationEntity;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.SaisineTutelleEntity;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.repo.SaisineTutelleRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Collections;
import java.util.Locale;
import java.util.UUID;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Actes pris hors de l'ERP et versés au dossier : résolution du Conseil
 * d'Administration (US-BUD-305), saisine des tutelles et leurs réponses
 * (US-BUD-309).
 */
@Service
@RequiredArgsConstructor
public class ActesReallocationAdapter {

    private final DossierReallocation dossier;
    private final SuiviReallocation suivi;
    private final SaisineTutelleRepository saisineRepository;
    private final UtilsService utilsService;
    private final Clock horloge;

    /** Rend exécutable une demande de niveau 3, ou régularise une mesure conservatoire. */
    @Transactional
    public ReallocationDetailOutput enregistrerResolution(ActeReallocationInput input) {
        utilsService.hasPermission(Permissions.ENREGISTRER_ACTE_BUDGET_REALLOCATION);

        ReallocationEntity r = dossier.aModifier(input.reallocationId(), GesteReallocation.ENREGISTRER_RESOLUTION);
        r.setResolutionReference(texte(input.reference(), 50, "REFERENCE_OBLIGATOIRE",
                "Indiquez le numéro de la résolution."));
        r.setResolutionDate(exigerDate(input.date(), horloge));
        suivi.joindre(r, TypePieceReallocation.RESOLUTION_CA, input.document());
        suivi.tracer(r, ActionReallocation.RESOLUTION_CA, r.getResolutionReference());
        suivi.passerA(r, r.getOperationId() == null ? EtatReallocation.A_EXECUTER : EtatReallocation.EXECUTEE);
        return dossier.enregistrer(r);
    }

    /** Suspend le circuit jusqu'à la réponse ; le courrier part hors de l'ERP (H-27). */
    @Transactional
    public ReallocationDetailOutput saisirTutelle(ActeReallocationInput input) {
        utilsService.hasPermission(Permissions.ENREGISTRER_ACTE_BUDGET_REALLOCATION);

        ReallocationEntity r = dossier.aModifier(input.reallocationId(), GesteReallocation.SAISIR_TUTELLE);
        if (input.tutelle() == null) {
            throw new RequeteInvalideException("TUTELLE_OBLIGATOIRE", "Indiquez la tutelle saisie.");
        }
        if (saisineRepository.findByReallocationIdOrderBySaisieLe(r.getId()).stream()
                .anyMatch(s -> s.getTutelle() == input.tutelle() && s.getRepondueLe() == null)) {
            throw new ConflitMetierException("TUTELLE_DEJA_SAISIE", "La " + input.tutelle().libelle()
                    .toLowerCase(Locale.ROOT) + " est déjà saisie de cette demande : sa réponse est attendue.");
        }
        String reference = reference(input.reference());
        saisineRepository.save(SaisineTutelleEntity.builder()
                .id(UUID.randomUUID())
                .reallocationId(r.getId())
                .tutelle(input.tutelle())
                .saisieLe(exigerDate(input.date(), horloge))
                .referenceCourrier(reference)
                .enregistreePar(suivi.moi())
                .build());
        SuiviReallocation.presents(Collections.singletonList(input.document()))
                .forEach(d -> suivi.joindre(r, TypePieceReallocation.COURRIER_TUTELLE, d));
        suivi.tracer(r, ActionReallocation.SAISINE_TUTELLE, input.tutelle().libelle() + ", courrier " + reference);
        if (r.getEtat() != EtatReallocation.EN_ATTENTE_TUTELLE) {
            r.setEtatReprise(r.getEtat());
            suivi.passerA(r, EtatReallocation.EN_ATTENTE_TUTELLE);
        }
        return dossier.enregistrer(r);
    }

    /** Verse la réponse au dossier ; le circuit reprend quand aucune autre n'est attendue. */
    @Transactional
    public ReallocationDetailOutput enregistrerReponse(ReponseTutelleInput input) {
        utilsService.hasPermission(Permissions.ENREGISTRER_ACTE_BUDGET_REALLOCATION);

        ReallocationEntity r = dossier.aModifier(input.reallocationId(), GesteReallocation.REPONDRE_TUTELLE);
        SaisineTutelleEntity saisine = saisineRepository.findById(input.saisineId())
                .filter(s -> s.getReallocationId().equals(r.getId()))
                .orElseThrow(() -> new RessourceIntrouvableException("Cette saisine n'existe pas."));
        if (saisine.getRepondueLe() != null) {
            throw new ConflitMetierException("REPONSE_DEJA_ENREGISTREE",
                    "La réponse à cette saisine est déjà enregistrée.");
        }
        LocalDate date = exigerDate(input.date(), horloge);
        if (date.isBefore(saisine.getSaisieLe())) {
            throw new RequeteInvalideException("DATE_AVANT_SAISINE", "La réponse ne peut pas précéder la saisine.");
        }
        saisine.setReferenceReponse(reference(input.reference()));
        saisine.setRepondueLe(date);
        saisine.setReponseEnregistreePar(suivi.moi());
        suivi.joindre(r, TypePieceReallocation.REPONSE_TUTELLE, input.document());
        suivi.tracer(r, ActionReallocation.REPONSE_TUTELLE, saisine.getTutelle().libelle() + ", réponse "
                + saisine.getReferenceReponse());
        if (r.getEtat() == EtatReallocation.EN_ATTENTE_TUTELLE
                && !saisineRepository.existsByReallocationIdAndRepondueLeIsNull(r.getId())) {
            suivi.reprendre(r);
        }
        return dossier.enregistrer(r);
    }

    private static String reference(String reference) {
        return texte(reference, 100, "REFERENCE_OBLIGATOIRE", "Indiquez la référence du courrier.");
    }

    /** Date d'un acte déjà pris. */
    static LocalDate exigerDate(LocalDate date, Clock horloge) {
        if (date == null) {
            throw new RequeteInvalideException("DATE_OBLIGATOIRE", "Indiquez la date.");
        }
        if (date.isAfter(LocalDate.now(horloge))) {
            throw new RequeteInvalideException("DATE_FUTURE", "La date ne peut pas être à venir.");
        }
        return date;
    }
}

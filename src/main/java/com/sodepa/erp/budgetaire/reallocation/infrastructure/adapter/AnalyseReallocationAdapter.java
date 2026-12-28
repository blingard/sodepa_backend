package com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.reallocation.application.ActionReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.CritereClassement;
import com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.GesteReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.LigneReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.NiveauReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.PointAnalyse;
import com.sodepa.erp.budgetaire.reallocation.application.TypePieceReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.AnalyserReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.TexteReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.ReallocationEntity;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.ReponseAnalyse;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.fcfa;
import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Analyse par le Service du Budget et proposition de la DAF (US-BUD-302,
 * US-BUD-304).
 *
 * <p>
 * L'analyste joint la note signée par la SDFBM et la DAF ; l'ERP contrôle le
 * disponible lui-même. Une note qui constate une incidence sur le plan de
 * performance ou sur l'équilibre du budget relève le niveau de la demande.
 * </p>
 */
@Service
@RequiredArgsConstructor
public class AnalyseReallocationAdapter {

    private final DossierReallocation dossier;
    private final SuiviReallocation suivi;
    private final ClassementReallocation classement;
    private final UtilsService utilsService;
    private final Clock horloge;

    /** Enregistre la note ; refusée si la ligne source ne peut pas céder le montant (RG-BUD-014). */
    @Transactional
    public ReallocationDetailOutput analyser(AnalyserReallocationInput input) {
        utilsService.hasPermission(Permissions.ANALYSER_BUDGET_REALLOCATION);

        ReallocationEntity r = dossier.aModifier(input.reallocationId(), GesteReallocation.ANALYSER);
        LigneReallocation source = dossier.lignes(List.of(r)).get(r.getLigneSourceId());
        if (r.getMontant() > source.disponible()) {
            long transferable = Math.max(0, source.disponible());
            throw new ConflitMetierException("DEMANDE_NON_RECEVABLE", "La ligne " + source.reference()
                    + " ne peut céder que " + fcfa(transferable) + " : la demande de " + fcfa(r.getMontant())
                    + " n'est pas recevable.", Map.of("transferable", transferable, "montantDemande", r.getMontant()));
        }
        r.setNoteSynthese(texte(input.synthese(), 4000, "SYNTHESE_OBLIGATOIRE", "Rédigez la synthèse de la note."));
        r.getAnalyse().clear();
        r.getAnalyse().addAll(reponses(input.points()));
        r.setAnalyseePar(suivi.moi());
        r.setAnalyseeLe(horloge.instant());
        r.setMotifRetour(null);
        reclasser(r);
        suivi.joindre(r, TypePieceReallocation.NOTE_TECHNIQUE, input.note());
        suivi.tracer(r, ActionReallocation.ANALYSE, null);
        suivi.passerA(r, EtatReallocation.ANALYSEE);
        return dossier.enregistrer(r);
    }

    /** Une réponse par point de la note ; un point non satisfait s'explique. */
    private static List<ReponseAnalyse> reponses(List<ReponseAnalyse> saisies) {
        Map<PointAnalyse, ReponseAnalyse> parPoint = new EnumMap<>(PointAnalyse.class);
        if (saisies != null) {
            saisies.stream().filter(s -> s != null && s.point() != null).forEach(s -> parPoint.put(s.point(), s));
        }
        return Arrays.stream(PointAnalyse.values()).map(point -> {
            ReponseAnalyse saisie = parPoint.get(point);
            if (saisie == null) {
                throw new RequeteInvalideException("ANALYSE_INCOMPLETE", "Répondez à chaque point de l'analyse : « "
                        + point.libelle() + " ».");
            }
            String observation = saisie.observation() == null || saisie.observation().isBlank() ? null
                    : saisie.observation();
            return new ReponseAnalyse(point, saisie.satisfait(), saisie.satisfait() && observation == null ? null
                    : texte(observation, 1000, "OBSERVATION_OBLIGATOIRE", "Expliquez pourquoi le point « "
                    + point.libelle() + " » n'est pas satisfait."));
        }).toList();
    }

    /** Ajoute au classement ce que seule l'analyse constate, avec la table du jour de la demande. */
    private void reclasser(ReallocationEntity r) {
        Set<CritereClassement> criteres = new HashSet<>(r.listeDesCriteres());
        for (ReponseAnalyse reponse : r.getAnalyse()) {
            CritereClassement critere = reponse.point().critere();
            if (critere != null && reponse.satisfait()) {
                criteres.remove(critere);
            } else if (critere != null) {
                criteres.add(critere);
            }
        }
        r.setListeDesCriteres(criteres);
        r.setNiveau(classement.niveau(criteres, LocalDate.ofInstant(r.getDemandeLe(), horloge.getZone())));
    }

    /** Renvoie la demande à son auteur avec une question. */
    @Transactional
    public ReallocationDetailOutput demanderComplement(TexteReallocationInput input) {
        utilsService.hasPermission(Permissions.ANALYSER_BUDGET_REALLOCATION);

        ReallocationEntity r = dossier.aModifier(input.reallocationId(), GesteReallocation.DEMANDER_COMPLEMENT);
        suivi.demanderComplement(r, input.texte());
        return dossier.enregistrer(r);
    }

    /** Clôt une demande irrecevable, refusée par le CA, ou que le disponible ne permet plus d'exécuter. */
    @Transactional
    public ReallocationDetailOutput classerSansSuite(TexteReallocationInput input) {
        utilsService.hasPermission(Permissions.ANALYSER_BUDGET_REALLOCATION);

        ReallocationEntity r = dossier.aModifier(input.reallocationId(), GesteReallocation.CLASSER);
        suivi.clore(r, ActionReallocation.CLASSEMENT, EtatReallocation.REJETEE, input.texte());
        return dossier.enregistrer(r);
    }

    /** Avis de la DAF, qui porte la demande au DG, ou d'abord au comité à partir du niveau 2. */
    @Transactional
    public ReallocationDetailOutput proposer(TexteReallocationInput input) {
        utilsService.hasPermission(Permissions.PROPOSER_BUDGET_REALLOCATION);

        ReallocationEntity r = dossier.aModifier(input.reallocationId(), GesteReallocation.PROPOSER);
        suivi.tracer(r, ActionReallocation.PROPOSITION,
                texte(input.texte(), 2000, "AVIS_OBLIGATOIRE", "Indiquez l'avis de la DAF."));
        suivi.passerA(r, r.getNiveau() == NiveauReallocation.NIVEAU_1 ? EtatReallocation.A_DECIDER
                : EtatReallocation.AU_COMITE);
        return dossier.enregistrer(r);
    }

    /** La DAF fait refaire la note ; l'analyste d'avant peut la reprendre. */
    @Transactional
    public ReallocationDetailOutput renvoyer(TexteReallocationInput input) {
        utilsService.hasPermission(Permissions.PROPOSER_BUDGET_REALLOCATION);

        ReallocationEntity r = dossier.aModifier(input.reallocationId(), GesteReallocation.RENVOYER);
        r.setMotifRetour(texte(input.texte(), 1000, "MOTIF_OBLIGATOIRE", "Indiquez ce que la note doit préciser."));
        suivi.tracer(r, ActionReallocation.RENVOI, r.getMotifRetour());
        r.setCycle(r.getCycle() + 1);
        suivi.passerA(r, EtatReallocation.SOUMISE);
        return dossier.enregistrer(r);
    }
}

package com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.NumerosDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.NumerosDepense.Prefixe;
import com.sodepa.erp.budgetaire.reallocation.application.ActionReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.GesteReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.NiveauReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.TypePieceReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.DeciderReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.DonnerAvisInput;
import com.sodepa.erp.budgetaire.reallocation.application.inputs.PrendreMesureInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.AvisComiteEntity;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.ReallocationEntity;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.repo.AvisComiteRepository;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.creation.FichierEnMemoire;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.sodepa.erp.budgetaire.depense.infrastructure.adapter.SaisieDepense.texte;

/**
 * Avis du comité, décision et mesure conservatoire du Directeur Général
 * (US-BUD-304 à 306).
 *
 * <p>
 * Le DG décide sans second regard : la demande, la note et l'avis viennent déjà
 * de trois autres personnes. Sa décision interne est éditée, numérotée et
 * archivée dans la même transaction.
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DecisionReallocationAdapter {

    private static final int POINT_MAX = 1000;

    private final DossierReallocation dossier;
    private final SuiviReallocation suivi;
    private final ExecutionReallocation execution;
    private final AvisComiteRepository avisRepository;
    private final LignesDepense lignesDepense;
    private final NumerosDepense numeros;
    private final PdfReallocation pdf;
    private final UtilsService utilsService;
    private final Clock horloge;

    /** Enregistre l'avis motivé du comité ; il éclaire le DG sans le lier, et aucun quorum n'est contrôlé (H-26). */
    @Transactional
    public ReallocationDetailOutput donnerAvis(DonnerAvisInput input) {
        utilsService.hasPermission(Permissions.DONNER_AVIS_BUDGET_REALLOCATION);

        ReallocationEntity r = dossier.aModifier(input.reallocationId(), GesteReallocation.DONNER_AVIS);
        if (input.sens() == null) {
            throw new RequeteInvalideException("SENS_OBLIGATOIRE", "Indiquez le sens de l'avis.");
        }
        List<String> membres = input.membres() == null ? List.of() : input.membres().stream()
                .filter(m -> m != null && !m.isBlank()).map(m -> texte(m, 200, "MEMBRE_INVALIDE", "Nom de membre trop long"))
                .distinct().toList();
        if (membres.isEmpty()) {
            throw new RequeteInvalideException("MEMBRES_OBLIGATOIRES", "Indiquez les membres présents.");
        }
        avisRepository.save(AvisComiteEntity.builder()
                .reallocationId(r.getId())
                .seanceLe(ActesReallocationAdapter.exigerDate(input.seanceLe(), horloge))
                .membres(new ArrayList<>(membres))
                .sens(input.sens())
                .opportunite(motive(input.opportunite(), "l'opportunité"))
                .regularite(motive(input.regularite(), "la régularité"))
                .soutenabilite(motive(input.soutenabilite(), "la soutenabilité"))
                .priorite(motive(input.priorite(), "la priorité"))
                .financement(motive(input.financement(), "la source de financement"))
                .enregistrePar(suivi.moi())
                .enregistreLe(horloge.instant())
                .build());
        SuiviReallocation.presents(Collections.singletonList(input.procesVerbal()))
                .forEach(p -> suivi.joindre(r, TypePieceReallocation.AVIS_COMITE, p));
        suivi.tracer(r, ActionReallocation.AVIS_COMITE, "Avis " + input.sens().libelle().toLowerCase(Locale.ROOT) + ".");
        suivi.passerA(r, EtatReallocation.A_DECIDER);
        return dossier.enregistrer(r);
    }

    private static String motive(String avis, String point) {
        return texte(avis, POINT_MAX, "AVIS_INCOMPLET", "Motivez l'avis sur " + point + ".");
    }

    /** Approuve, soumet au CA, demande un complément ou rejette ([PB] III 3 c, étape 4). */
    @Transactional
    public ReallocationDetailOutput decider(DeciderReallocationInput input) {
        utilsService.hasPermission(Permissions.DECIDER_BUDGET_REALLOCATION);

        ReallocationEntity r = dossier.aModifier(input.reallocationId(), GesteReallocation.DECIDER);
        switch (input.decision()) {
            case APPROUVER -> approuver(r, r.getNiveau() == NiveauReallocation.NIVEAU_3, input.commentaire());
            case SOUMETTRE_AU_CA -> approuver(r, true, input.commentaire());
            case DEMANDER_COMPLEMENT -> suivi.demanderComplement(r, input.commentaire());
            case REJETER -> suivi.clore(r, ActionReallocation.REJET, EtatReallocation.REJETEE, input.commentaire());
            case null -> throw new RequeteInvalideException("DECISION_OBLIGATOIRE", "Indiquez la décision.");
        }
        return dossier.enregistrer(r);
    }

    private void approuver(ReallocationEntity r, boolean parLeCa, String commentaire) {
        String porteeAuCa = parLeCa ? porterAuCa(r) : null;
        signer(r);
        suivi.tracer(r, ActionReallocation.DECISION, lignes(porteeAuCa, commentaire == null || commentaire.isBlank() ? null
                : texte(commentaire, 2000, "COMMENTAIRE_TROP_LONG", "Le commentaire est trop long")));
        suivi.passerA(r, parLeCa ? EtatReallocation.EN_ATTENTE_CA : EtatReallocation.A_EXECUTER);
    }

    /**
     * Le DG exécute une demande urgente avant tout avis (RG-BUD-017). Un refus
     * du budget annule la mesure : la demande reste où elle en était.
     */
    @Transactional
    public ReallocationDetailOutput prendreMesure(PrendreMesureInput input) {
        utilsService.hasPermission(Permissions.PRENDRE_MESURE_CONSERVATOIRE_BUDGET);

        ReallocationEntity r = dossier.aModifier(input.reallocationId(), GesteReallocation.PRENDRE_MESURE);
        if (!r.getUrgence().exceptionnelle()) {
            throw new ConflitMetierException("URGENCE_NON_EXCEPTIONNELLE", "Une mesure conservatoire suppose un cas "
                    + "d'urgence de la procédure : cette demande est d'urgence « " + r.getUrgence().libelle() + " ».");
        }
        String justification = texte(input.justification(), 2000, "JUSTIFICATION_OBLIGATOIRE",
                "Justifiez la mesure conservatoire.");
        String porteeAuCa = input.regularisationCa() ? porterAuCa(r) : null;
        r.setMesureConservatoire(true);
        r.setMesureJustification(justification);
        r.setEtatReprise(null);
        execution.executer(r).exigerAcceptee();
        signer(r);
        suivi.tracer(r, ActionReallocation.MESURE_CONSERVATOIRE, lignes(porteeAuCa, justification));
        suivi.passerA(r, r.getEtat());
        log.info("Réallocation {} exécutée par mesure conservatoire.", r.getNumero());
        return dossier.enregistrer(r);
    }

    /**
     * Le CA aura le dernier mot. Quand la table de décision ne l'exigeait pas,
     * l'historique le dit : les critères du dossier n'expliquent pas ce niveau.
     */
    private static String porterAuCa(ReallocationEntity r) {
        boolean dejaAuCa = r.getNiveau() == NiveauReallocation.NIVEAU_3;
        r.setNiveau(NiveauReallocation.NIVEAU_3);
        return dejaAuCa ? null : "Portée devant le Conseil d'Administration par le Directeur Général.";
    }

    private static String lignes(String... textes) {
        String joints = Stream.of(textes).filter(Objects::nonNull).collect(Collectors.joining("\n"));
        return joints.isEmpty() ? null : joints;
    }

    /** Numérote la décision interne, l'édite et l'archive. */
    private void signer(ReallocationEntity r) {
        r.setDecisionNumero(numeros.suivant(Prefixe.DR, lignesDepense.exercice(r.getExerciceId()),
                r.getStructureCibleId()));
        r.setDecideePar(suivi.moi());
        r.setDecideeLe(horloge.instant());
        suivi.joindre(r, TypePieceReallocation.DECISION, new FichierEnMemoire("document", r.getDecisionNumero() + ".pdf",
                "application/pdf", pdf.decision(dossier.detail(r))));
    }
}

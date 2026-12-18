package com.sodepa.erp.paie.infrastructure.adapter.regles;

import com.sodepa.erp.paie.infrastructure.entities.StatutPeriodePaie;
import com.sodepa.erp.paie.infrastructure.repo.PeriodePaieRepository;
import com.sodepa.erp.paie.infrastructure.repo.VariablePaieRepository;
import com.sodepa.erp.paie.presentation.requests.AjouterVariablePaieRequest;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Saisie d'une variable de paie : période existante et encore ouverte, employé
 * existant (refus sous leur champ). La même rubrique déjà saisie pour le même
 * employé sur la même période est un doublon probable : deux primes de même
 * code se cumuleraient au calcul. La variable n'a pas de code.
 */
@Component
@RequiredArgsConstructor
public class RegleCreationVariablePaie implements RegleDeCreation<RegleCreationVariablePaie.Saisie> {

    public static final String TYPE = "PAIE_VARIABLE";

    /** Une variable et sa période : l'API porte la période dans le chemin, le circuit dans le formulaire. */
    public record Saisie(UUID periodeId, AjouterVariablePaieRequest variable) {
    }

    private final VariablePaieRepository repository;
    private final PeriodePaieRepository periodes;
    private final EmployeRepository employes;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(Saisie f, Constats constats) {
        if (f.periodeId() != null) {
            periodes.findById(f.periodeId()).ifPresentOrElse(periode -> {
                if (periode.getStatut() == StatutPeriodePaie.VALIDEE || periode.getStatut() == StatutPeriodePaie.CLOTUREE) {
                    constats.refuser("periodeId", "PERIODE_PAIE_FERMEE",
                            "La période de paie " + periode.getCode() + " est déjà validée ou clôturée.");
                }
            }, () -> constats.refuser("periodeId", "PERIODE_PAIE_INTROUVABLE", "La période de paie désignée n'existe pas."));
        }
        UUID employeId = f.variable() != null ? f.variable().getEmployeId() : null;
        if (employeId != null && !employes.existsById(employeId)) {
            constats.refuser("employeId", "EMPLOYE_INTROUVABLE", "L'employé désigné n'existe pas.");
        }
    }

    @Override
    public Optional<CleDoublon> cle(Saisie f) {
        AjouterVariablePaieRequest v = f.variable();
        if (f.periodeId() == null || v == null || v.getEmployeId() == null
                || CleMetier.normaliser(v.getCodeRubrique()).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(CleDoublon.probable("codeRubrique", "rubrique déjà saisie pour cet employé sur cette période",
                CleMetier.de(f.periodeId(), v.getEmployeId(), v.getCodeRubrique())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        String[] parties = cle.valeur().split("\\" + CleMetier.SEPARATEUR, 3);
        return RegleDeCreation.existants(TYPE, repository.memeRubrique(parties[0], parties[1], parties[2]));
    }
}

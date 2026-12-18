package com.sodepa.erp.paie.infrastructure.adapter.regles;

import com.sodepa.erp.paie.infrastructure.repo.PeriodePaieRepository;
import com.sodepa.erp.paie.presentation.requests.CreerPeriodePaieRequest;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Ouverture d'une période de paie. Son code {@code AAAA-MM} se déduit de
 * l'année et du mois, et la contrainte unique de {@code paie_periodes.code}
 * interdit d'ouvrir deux fois le même mois : une période existante ou en
 * attente de validation est un doublon <strong>certain</strong>, qui ne se
 * force pas.
 */
@Component
@RequiredArgsConstructor
public class RegleCreationPeriodePaie implements RegleDeCreation<CreerPeriodePaieRequest> {

    public static final String TYPE = "PAIE_PERIODE";

    private final PeriodePaieRepository repository;

    /** Code d'une période : {@code AAAA-MM}. */
    public static String code(CreerPeriodePaieRequest f) {
        return String.format("%d-%02d", f.getAnnee(), f.getMois());
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(CreerPeriodePaieRequest f, Constats constats) {
        // Année et mois sont bornés par les annotations du formulaire ; rien d'autre à vérifier.
    }

    @Override
    public Optional<CleDoublon> cle(CreerPeriodePaieRequest f) {
        if (f.getAnnee() == null || f.getMois() == null) {
            return Optional.empty();
        }
        return Optional.of(CleDoublon.certaine("mois", "période de paie", code(f)));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return repository.findByCode(cle.valeur())
                .map(p -> List.of(Ressemblance.existant(TYPE, p.getId(), "Période de paie " + p.getCode())))
                .orElse(List.of());
    }
}

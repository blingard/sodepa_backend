package com.sodepa.erp.comptabilite.generale.infrastructure.adapter.regles;

import com.sodepa.erp.comptabilite.generale.application.inputs.CreateImmoInput;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.ImmobilisationRepository;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Création d'une immobilisation : mise en service après l'acquisition ; un
 * bien de même désignation acquis le même jour est un doublon probable.
 */
@Component
@RequiredArgsConstructor
public class RegleCreationImmobilisation implements RegleDeCreation<CreateImmoInput> {

    public static final String TYPE = "IMMOBILISATION";

    private final ImmobilisationRepository immobilisations;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(CreateImmoInput f, Constats constats) {
        if (f.dateAcquisition() != null && f.dateMiseEnService() != null
                && f.dateMiseEnService().isBefore(f.dateAcquisition())) {
            constats.refuser("dateMiseEnService", "MISE_EN_SERVICE_AVANT_ACQUISITION",
                    "Un bien ne peut pas être mis en service avant d'avoir été acquis.");
        }
        if (f.valeurResiduelle() != null && f.valeurOrigine() != null
                && f.valeurResiduelle().compareTo(f.valeurOrigine()) > 0) {
            constats.refuser("valeurResiduelle", "VALEUR_RESIDUELLE_EXCESSIVE",
                    "La valeur résiduelle ne peut pas dépasser la valeur d'origine.");
        }
    }

    @Override
    public Optional<CleDoublon> cle(CreateImmoInput f) {
        if (f.dateAcquisition() == null) {
            return Optional.empty();
        }
        return Optional.of(CleDoublon.probable("designation", "désignation et date d'acquisition",
                CleMetier.de(f.designation(), f.dateAcquisition())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return RegleDeCreation.existants(TYPE, immobilisations.memeBienMemeDate(cle.valeur()));
    }
}

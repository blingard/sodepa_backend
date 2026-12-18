package com.sodepa.erp.achats.infrastructure.adapter.regles;

import com.sodepa.erp.achats.infrastructure.entities.StatutMarcheDossier;
import com.sodepa.erp.achats.infrastructure.repo.MarcheDossierRepository;
import com.sodepa.erp.achats.infrastructure.repo.MarcheReceptionPvRepository;
import com.sodepa.erp.achats.presentation.requests.EnregistrerPvReceptionRequest;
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
 * Procès-verbal de réception : dossier de commande existant et non annulé
 * (refus sous {@code dossierId}). Un procès-verbal déjà établi pour le même
 * dossier est un doublon probable : une réception partielle en justifie un
 * second, avec un motif. Le numéro ({@code PV-REC-AAAA-NNNN}) est attribué à
 * la création réelle ; le fichier, déposé à la soumission, est retiré de
 * MinIO si la demande est annulée, rejetée ou expire.
 */
@Component
@RequiredArgsConstructor
public class RegleCreationPvReception implements RegleDeCreation<EnregistrerPvReceptionRequest> {

    public static final String TYPE = "MARCHE_RECEPTION_PV";

    private final MarcheReceptionPvRepository repository;
    private final MarcheDossierRepository dossiers;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(EnregistrerPvReceptionRequest f, Constats constats) {
        if (f.getDossierId() == null) {
            return;
        }
        dossiers.findById(f.getDossierId()).ifPresentOrElse(dossier -> {
            if (dossier.getStatut() == StatutMarcheDossier.ANNULE) {
                constats.refuser("dossierId", "DOSSIER_ANNULE",
                        "Le dossier " + dossier.getNumeroDossier() + " est annulé : il ne se réceptionne plus.");
            }
        }, () -> constats.refuser("dossierId", "DOSSIER_INTROUVABLE", "Le dossier de commande désigné n'existe pas."));
    }

    @Override
    public Optional<CleDoublon> cle(EnregistrerPvReceptionRequest f) {
        if (f.getDossierId() == null) {
            return Optional.empty();
        }
        return Optional.of(CleDoublon.probable("dossierId", "procès-verbal de réception de ce dossier",
                CleMetier.de(f.getDossierId())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        return RegleDeCreation.existants(TYPE, repository.memeDossier(cle.valeur()));
    }
}

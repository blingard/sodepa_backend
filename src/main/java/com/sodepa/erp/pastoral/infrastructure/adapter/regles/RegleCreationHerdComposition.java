package com.sodepa.erp.pastoral.infrastructure.adapter.regles;

import com.sodepa.erp.pastoral.infrastructure.repo.PastoralHerdCompositionRepository;
import com.sodepa.erp.pastoral.infrastructure.repo.PastoralRanchRepository;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Composition du troupeau (inventaire Herd Composition) d'un ranch pour un
 * exercice : ranch existant et actif, exercice non futur (refus sous leur
 * champ). Un inventaire déjà établi, ou demandé, pour le même ranch et le même
 * exercice est un doublon probable : l'approuver recalcule l'inventaire
 * existant, ce qui se confirme par un motif. Aucune contrainte d'unicité ne
 * couvre la paire ; l'inventaire n'a pas de code.
 */
@Component
@RequiredArgsConstructor
public class RegleCreationHerdComposition implements RegleDeCreation<RegleCreationHerdComposition.Inventaire> {

    public static final String TYPE = "HERD_COMPOSITION";

    /** Ranch et exercice inventoriés. */
    public record Inventaire(UUID ranchId, Integer anneeExercice) {
    }

    private final PastoralHerdCompositionRepository repository;
    private final PastoralRanchRepository ranches;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(Inventaire f, Constats constats) {
        if (f.ranchId() != null) {
            ranches.findById(f.ranchId()).ifPresentOrElse(ranch -> {
                if (!ranch.isActif()) {
                    constats.refuser("ranchId", "RANCH_INACTIF", "Le ranch " + ranch.getNom() + " est inactif.");
                }
            }, () -> constats.refuser("ranchId", "RANCH_INTROUVABLE", "Le ranch désigné n'existe pas."));
        }
        if (f.anneeExercice() != null && f.anneeExercice() > LocalDate.now().getYear()) {
            constats.refuser("anneeExercice", "EXERCICE_FUTUR", "L'exercice " + f.anneeExercice() + " n'est pas encore ouvert.");
        }
    }

    @Override
    public Optional<CleDoublon> cle(Inventaire f) {
        if (f.ranchId() == null || f.anneeExercice() == null) {
            return Optional.empty();
        }
        return Optional.of(CleDoublon.probable("anneeExercice", "inventaire du ranch pour cet exercice",
                CleMetier.de(f.ranchId(), f.anneeExercice())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        String[] parties = cle.valeur().split("\\" + CleMetier.SEPARATEUR, 2);
        return RegleDeCreation.existants(TYPE, repository.memeInventaire(parties[0], parties[1]));
    }
}

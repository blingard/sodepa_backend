package com.sodepa.erp.budgetaire.campagne.application;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Dit qui n'a pas rendu le livrable d'une étape que plusieurs personnes
 * partagent : la relance ne dérange pas les chefs de programme à jour
 * (US-BUD-502).
 */
public interface RetardatairesEtape {

    /** @return comptes à relancer ; vide si cette étape n'est pas suivie personne par personne */
    Optional<Set<UUID>> retardataires(UUID exerciceId, EtapeCampagne etape);
}

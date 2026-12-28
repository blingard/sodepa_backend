package com.sodepa.erp.budgetaire.campagne.application.outputs;

import com.sodepa.erp.budgetaire.campagne.application.TypeReunion;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** @param presences vides tant que le compte rendu n'est pas enregistré */
public record ReunionOutput(UUID id, TypeReunion type, String typeLibelle, String objet, Instant prevueLe, String lieu,
                            String ordreDuJour, String convoqueePar, Instant convoqueeLe, String compteRendu,
                            String tenuePar, Instant tenueLe, List<PresenceOutput> presences,
                            List<PieceCampagneOutput> pieces) {

    public record PresenceOutput(UUID utilisateurId, String nom, boolean present) {
    }
}

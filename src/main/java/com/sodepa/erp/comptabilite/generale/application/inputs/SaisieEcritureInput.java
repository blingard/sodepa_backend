package com.sodepa.erp.comptabilite.generale.application.inputs;

import com.sodepa.erp.utils.Devise;
import lombok.Builder;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Entrée pour la saisie d'une écriture comptable. Le numéro de pièce est
 * attribué par le système à la validation ; seule la reprise de l'historique
 * en fournit un.
 *
 * @param motifDoublon motif qui maintient la saisie malgré une écriture de même journal, date et libellé
 */
@Builder
public record SaisieEcritureInput(
        UUID journalId,
        String numeroPiece,
        String libelle,
        LocalDate dateComptable,
        Devise typeDevise,
        BigDecimal tauxChange,
        List<LigneInput> lignes,
        String motifDoublon
) {
    /** Saisie sans motif de doublon. */
    public SaisieEcritureInput(UUID journalId, String numeroPiece, String libelle, LocalDate dateComptable,
                               Devise typeDevise, BigDecimal tauxChange, List<LigneInput> lignes) {
        this(journalId, numeroPiece, libelle, dateComptable, typeDevise, tauxChange, lignes, null);
    }
}

package com.sodepa.erp.budgetaire.exercice.infrastructure.event;

import com.sodepa.erp.share.erreurs.RequeteInvalideException;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.UUID;

/**
 * Charge utile d'une demande d'approbation du budget par le Conseil
 * d'Administration (US-BUD-102), telle que la stocke le maker-checker.
 *
 * <p>
 * Une demande sur un exercice est soit sa création, soit une transition
 * d'état. Le type maker-checker ne suffit pas à les distinguer (la décision
 * exécutoire sera aussi un {@code UPDATE}) : la charge porte donc l'opération,
 * sous {@value #CLE_OPERATION}. La création, plus ancienne, n'en porte pas.
 * </p>
 *
 * <p>
 * Le document est archivé dans la GED dès la soumission : la charge ne garde
 * que son identifiant et son nom, que le validateur ouvre avant de trancher.
 * La date voyage en texte ISO, la charge revenant de la base en JSON.
 * </p>
 *
 * @param reference  numéro de la résolution
 * @param date       date de la résolution
 * @param documentId résolution signée, archivée dans la GED
 * @param fichier    nom du fichier archivé
 */
public record ApprobationCaEvent(String reference, LocalDate date, UUID documentId, String fichier) {

    static final String CLE_OPERATION = "operation";
    static final String OPERATION = "APPROBATION_CA";
    private static final String CLE_REFERENCE = "reference";
    private static final String CLE_DATE = "dateResolution";
    private static final String CLE_DOCUMENT = "documentId";
    private static final String CLE_FICHIER = "fichier";

    public Map<String, Object> versCharge() {
        return Map.of(CLE_OPERATION, OPERATION, CLE_REFERENCE, reference, CLE_DATE, date.toString(),
                CLE_DOCUMENT, documentId.toString(), CLE_FICHIER, fichier);
    }

    /** Vrai si la demande est une approbation, faux pour une création. */
    public static boolean estApprobation(Map<String, Object> charge) {
        return charge != null && OPERATION.equals(charge.get(CLE_OPERATION));
    }

    public static ApprobationCaEvent depuisCharge(Map<String, Object> charge) {
        try {
            return new ApprobationCaEvent(
                    (String) charge.get(CLE_REFERENCE),
                    LocalDate.parse((String) charge.get(CLE_DATE)),
                    UUID.fromString((String) charge.get(CLE_DOCUMENT)),
                    (String) charge.get(CLE_FICHIER));
        } catch (ClassCastException | NullPointerException | DateTimeParseException | IllegalArgumentException e) {
            throw new RequeteInvalideException("DEMANDE_ILLISIBLE",
                    "La demande ne précise pas la résolution du Conseil d'Administration à enregistrer.");
        }
    }
}

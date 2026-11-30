package com.sodepa.erp.budgetaire.nomenclature.presentation.requests;

import com.sodepa.erp.budgetaire.nomenclature.application.IndicateurCible;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.List;

/**
 * Un indicateur et sa cible, dans le corps d'une création ou d'une
 * modification d'élément.
 *
 * <p>Les contrôles (libellé et unité obligatoires, cible positive, doublons,
 * nombre d'indicateurs) sont faits par l'adaptateur, qui rend un code d'erreur
 * stable et le rang de l'indicateur fautif.</p>
 *
 * @param libelle ce que l'on mesure
 * @param unite   unité de la cible
 * @param cible   valeur visée
 */
public record IndicateurRequest(
        @Schema(example = "Part du cheptel vacciné")
        String libelle,
        @Schema(example = "%")
        String unite,
        @Schema(example = "95")
        BigDecimal cible
) {

    /** Liste reçue, ou liste vide si le client n'en envoie pas. */
    public static List<IndicateurCible> versCibles(List<IndicateurRequest> indicateurs) {
        return indicateurs == null ? List.of()
                : indicateurs.stream().map(i -> i == null ? new IndicateurCible(null, null, null)
                        : new IndicateurCible(i.libelle(), i.unite(), i.cible())).toList();
    }
}

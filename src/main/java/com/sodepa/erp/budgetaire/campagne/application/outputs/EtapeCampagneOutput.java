package com.sodepa.erp.budgetaire.campagne.application.outputs;

import com.sodepa.erp.budgetaire.campagne.application.EtatEtape;

import java.time.LocalDate;
import java.util.List;

/**
 * @param pieces           livrables déposés ; vide si l'ERP a constaté l'étape ou si une observation en tient lieu
 * @param pieceObligatoire une observation ne suffit pas à déclarer l'étape faite
 */
public record EtapeCampagneOutput(int numero, String libelle, String responsables, String livrable, int delai,
                                  LocalDate echeance, EtatEtape etat, LocalDate faiteLe, String faitePar,
                                  String observation, LocalDate relanceeLe, List<PieceCampagneOutput> pieces,
                                  boolean pieceObligatoire) {
}

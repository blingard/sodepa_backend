package com.sodepa.erp.dashboard.application;

import com.sodepa.erp.workflow.application.operations.FormeAnterieureOperation;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Demandes d'import MDM ({@code MDM_IMPORT}) soumises avant le lot 5 : la
 * méthode recevait trois arguments — famille, lignes, auteur — là où elle
 * reçoit aujourd'hui un seul {@link ImportFichesMdm}. Ces demandes se
 * rejouent sous la forme actuelle, sans motif de doublon : une ligne qui
 * ressemble à une fiche existante est rejetée au rapport d'import.
 */
@Component
public class ImportFichesMdmFormeAnterieure implements FormeAnterieureOperation {

    @Override
    public String operation() {
        return "MDM_IMPORT";
    }

    @Override
    public int nombreArguments() {
        return 3;
    }

    @Override
    public List<Object> convertir(List<?> anterieurs) {
        Map<String, Object> demande = new LinkedHashMap<>();
        demande.put("codeFamille", anterieurs.get(0));
        demande.put("lignes", anterieurs.get(1));
        demande.put("auteurUsername", anterieurs.get(2));
        demande.put("motifDoublon", null);
        return List.of(demande);
    }
}

package com.sodepa.erp.workflow.application;

import com.sodepa.erp.utils.MakerCheckerEntityName;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * La table des permissions de décision recopie les contrôles des adaptateurs
 * appelés par l'orchestrateur. Elle ne doit oublier aucun objet décidé, sinon
 * un circuit dont le dernier valideur ne peut pas décider passerait sans
 * avertissement ; elle ne doit pas non plus en inventer.
 */
class PermissionsDeDecisionTest {

    private static final Path ORCHESTRATEUR = Path.of(
            "src/main/java/com/sodepa/erp/workflow/application/WorkflowCompletionOrchestrator.java");

    /** Objets nommés dans un {@code case … ->} de {@code executeMakerCheckerDecision}. */
    private static Set<MakerCheckerEntityName> objetsDecidesParLOrchestrateur() throws Exception {
        String source = Files.readString(ORCHESTRATEUR, StandardCharsets.UTF_8);
        int debut = source.indexOf("public void executeMakerCheckerDecision(");
        int fin = source.indexOf("private boolean handleDirectDomainCompletion(");
        assertTrue(debut > 0 && fin > debut, "méthode executeMakerCheckerDecision introuvable");
        Set<MakerCheckerEntityName> objets = EnumSet.noneOf(MakerCheckerEntityName.class);
        Matcher cas = Pattern.compile("case ([A-Z_][A-Z0-9_, ]*) ->").matcher(source.substring(debut, fin));
        while (cas.find()) {
            Arrays.stream(cas.group(1).split(",")).map(String::trim)
                    .forEach(nom -> objets.add(MakerCheckerEntityName.valueOf(nom)));
        }
        return objets;
    }

    @Test
    @DisplayName("chaque objet décidé par l'orchestrateur a sa permission de décision, et réciproquement")
    void tableCoherenteAvecLOrchestrateur() throws Exception {
        Set<MakerCheckerEntityName> decides = objetsDecidesParLOrchestrateur();
        assertTrue(decides.size() > 30, "lecture de l'orchestrateur suspecte : " + decides);
        // Une OPERATION porte sa propre permission de décision, lue au catalogue des opérations.
        assertTrue(decides.remove(MakerCheckerEntityName.OPERATION));
        assertEquals(decides, PermissionsDeDecision.table().keySet());
    }

    @Test
    @DisplayName("un objet sans contrôle à la décision n'a pas de permission")
    void objetHorsTable() {
        assertTrue(PermissionsDeDecision.pour(null).isEmpty());
        for (MakerCheckerEntityName objet : MakerCheckerEntityName.values()) {
            assertEquals(PermissionsDeDecision.table().containsKey(objet), PermissionsDeDecision.pour(objet).isPresent(), objet.name());
        }
    }
}

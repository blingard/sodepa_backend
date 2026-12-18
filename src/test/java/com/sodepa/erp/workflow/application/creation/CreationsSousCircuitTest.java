package com.sodepa.erp.workflow.application.creation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.RegleSimple;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Le contrôle unique des créations faites par une opération sous circuit. */
class CreationsSousCircuitTest {

    record Saisie(String nom, String motifDoublon) {
    }

    record Copie(String modele, String motifDoublon) {
    }

    private final ApplicationContext contexte = mock(ApplicationContext.class);
    private final ControleCreation controle = mock(ControleCreation.class);
    private final CreationsSousCircuit creations = new CreationsSousCircuit(contexte, controle, new ObjectMapper());

    private final RegleSimple<Saisie> parSaisie = new RegleSimple<>("FICHE", Saisie.class, null,
            f -> CleDoublon.probable("nom", "nom", f.nom()), cle -> List.of());
    private final RegleSimple<Copie> parCopie = new RegleSimple<>("FICHE", Copie.class, null,
            f -> CleDoublon.probable("nom", "nom", f.modele()), cle -> List.of());

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void regles(RegleDeCreation... regles) {
        Map<String, RegleDeCreation> beans = new LinkedHashMap<>();
        for (int i = 0; i < regles.length; i++) {
            beans.put("regle" + i, regles[i]);
        }
        when(contexte.getBeansOfType(RegleDeCreation.class)).thenReturn(beans);
    }

    @Test
    @DisplayName("un type à plusieurs formulaires : la règle se choisit par la classe du formulaire")
    void regleParFormulaire() {
        regles(parSaisie, parCopie);
        assertSame(parSaisie, creations.regle("FICHE", new Saisie("a", null)));
        assertSame(parCopie, creations.regle("FICHE", new Copie("a", null)));
        assertThrows(IllegalStateException.class, () -> creations.regle("INCONNU", new Saisie("a", null)));
    }

    @Test
    @DisplayName("le motif de doublon se lit dans le formulaire, quel qu'il soit")
    void motif() {
        regles(parSaisie);
        Saisie saisie = new Saisie("Dupont", "homonyme");
        assertEquals("homonyme", creations.motif(saisie));
        assertNull(creations.motif(2027), "un formulaire réduit à une valeur n'en porte pas");

        creations.exiger("FICHE", saisie);
        verify(controle).exiger(parSaisie, saisie, "homonyme");
    }
}

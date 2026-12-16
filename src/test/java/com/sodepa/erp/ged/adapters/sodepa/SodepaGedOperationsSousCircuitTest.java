package com.sodepa.erp.ged.adapters.sodepa;

import static org.assertj.core.api.Assertions.assertThat;

import com.sodepa.erp.ged.core.courrier.GedCourrierFeatureConfiguration;
import com.sodepa.erp.workflow.application.operations.OperationsDeclarees;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.AspectJExpressionPointcut;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Les opérations GED déclarées sont bien interceptées, et l'interception ne
 * touche pas les beans du socle qui ne peuvent pas être enveloppés.
 */
class SodepaGedOperationsSousCircuitTest {

    private static AspectJExpressionPointcut interception() {
        AspectJExpressionPointcut p = new AspectJExpressionPointcut();
        p.setExpression((String) ReflectionTestUtils.getField(
                com.sodepa.erp.workflow.application.operations.CircuitDesOperations.class, "DECLAREES"));
        return p;
    }

    @Test
    void chaqueDeclarationEstInterceptee() {
        AspectJExpressionPointcut p = interception();
        for (OperationsDeclarees.Declaration d : new SodepaGedOperationsSousCircuit().declarations()) {
            Method m = Arrays.stream(d.type().getMethods()).filter(x -> x.getName().equals(d.methode()))
                    .findFirst().orElseThrow(() -> new AssertionError("méthode introuvable : " + d.methode()));
            assertThat(p.matches(m, d.type())).as(d.type().getSimpleName() + "." + d.methode()).isTrue();
            assertThat(Modifier.isFinal(d.type().getModifiers())).isFalse();
        }
    }

    @Test
    void lesBeansFinalsNeSontPasVises() throws Exception {
        Class<?> statut = GedCourrierFeatureConfiguration.GedCourrierModuleStatus.class;
        Method m = statut.getMethods()[0];
        assertThat(interception().getClassFilter().matches(statut) && interception().matches(m, statut)).isFalse();
    }
}

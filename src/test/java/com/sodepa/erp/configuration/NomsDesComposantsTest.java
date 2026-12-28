package com.sodepa.erp.configuration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.SimpleBeanDefinitionRegistry;
import org.springframework.context.annotation.ClassPathBeanDefinitionScanner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Spring nomme un composant d'après sa classe, sans son paquet : deux
 * {@code ClotureRestController} compilent, mais empêchent l'application de
 * démarrer. Les tests par tranche ne le voient pas, aucun ne chargeant tout.
 */
class NomsDesComposantsTest {

    @Test
    @DisplayName("Deux composants ne portent pas le même nom : l'application démarre")
    void nomsUniques() {
        SimpleBeanDefinitionRegistry registre = new SimpleBeanDefinitionRegistry();
        assertThatCode(() -> new ClassPathBeanDefinitionScanner(registre).scan("com.sodepa.erp")).doesNotThrowAnyException();
        assertThat(registre.getBeanDefinitionCount()).isGreaterThan(500);
    }
}

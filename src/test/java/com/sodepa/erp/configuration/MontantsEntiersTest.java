package com.sodepa.erp.configuration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Un montant reçu en JSON n'est jamais arrondi : « 10.5 » devenait 10 FCFA, sans que personne ne le voie. */
@DisplayName("Lecture du JSON — les montants sont entiers")
class MontantsEntiersTest {

    private record Montant(Long montant) {
    }

    @Test
    @DisplayName("Un montant décimal est refusé, un montant entier est lu")
    void montantDecimal() throws IOException {
        PropertySource<?> application = new YamlPropertySourceLoader()
                .load("application", new ClassPathResource("application.yml")).getFirst();
        new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class))
                .withInitializer(c -> c.getEnvironment().getPropertySources().addLast(application))
                .run(contexte -> {
                    JsonMapper lecteur = contexte.getBean(JsonMapper.class);
                    assertThat(lecteur.readValue("{\"montant\":10}", Montant.class).montant()).isEqualTo(10L);
                    assertThatThrownBy(() -> lecteur.readValue("{\"montant\":10.5}", Montant.class))
                            .isInstanceOf(JacksonException.class);
                });
    }
}

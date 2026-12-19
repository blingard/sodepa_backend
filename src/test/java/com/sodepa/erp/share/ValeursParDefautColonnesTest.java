package com.sodepa.erp.share;

import com.sodepa.erp.ged.infrastructure.entities.DocumentGedEntity;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import org.hibernate.annotations.ColumnDefault;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Valeur par défaut d'une colonne : par {@link ColumnDefault}, jamais dans
 * {@code columnDefinition}. Hibernate reprend {@code columnDefinition} tel
 * quel comme type de la colonne quand la mise à jour du schéma la retouche
 * ({@code alter column … set data type varchar(50) default 'ACTIF'}), ce que
 * PostgreSQL refuse au démarrage.
 */
class ValeursParDefautColonnesTest {

    @Test
    @DisplayName("aucune entité ne met de valeur par défaut dans columnDefinition")
    void pasDeDefautDansColumnDefinition() throws Exception {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Entity.class));
        List<String> fautifs = new ArrayList<>();
        int entites = 0;
        for (BeanDefinition bd : scanner.findCandidateComponents("com.sodepa.erp")) {
            entites++;
            for (Class<?> c = Class.forName(bd.getBeanClassName()); c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    Column colonne = f.getAnnotation(Column.class);
                    JoinColumn jointure = f.getAnnotation(JoinColumn.class);
                    String definition = colonne != null ? colonne.columnDefinition()
                            : jointure != null ? jointure.columnDefinition() : "";
                    if (definition.toLowerCase(Locale.ROOT).matches(".*\\bdefault\\b.*")) {
                        fautifs.add(c.getSimpleName() + "." + f.getName() + " : " + definition);
                    }
                }
            }
        }

        assertThat(entites).as("entités recensées").isGreaterThan(100);
        assertThat(fautifs).as("poser @ColumnDefault et retirer la valeur de columnDefinition").isEmpty();
    }

    @Test
    @DisplayName("statut du compte : varchar(30) par défaut 'ACTIF', comme le changelog 21.0 ; mêmes défauts qu'avant ailleurs")
    void declarationsConformesAuSchema() throws Exception {
        Field statut = UtilisateurEntity.class.getDeclaredField("statutCompte");
        assertThat(statut.getAnnotation(Column.class).length()).isEqualTo(30);
        assertThat(statut.getAnnotation(Column.class).columnDefinition()).isEmpty();
        assertThat(statut.getAnnotation(ColumnDefault.class).value()).isEqualTo("'ACTIF'");
        assertThat(UtilisateurEntity.builder().build().getStatutCompte()).isEqualTo("ACTIF");
        assertThat(UtilisateurEntity.class.getDeclaredField("mfaActive").getAnnotation(ColumnDefault.class).value())
                .isEqualTo("false");
        assertThat(DocumentGedEntity.class.getDeclaredField("statutCycleVie").getAnnotation(ColumnDefault.class).value())
                .isEqualTo("'ARCHIVE'");
        assertThat(DocumentGedEntity.class.getDeclaredField("numeroVersion").getAnnotation(ColumnDefault.class).value())
                .isEqualTo("1");
    }
}

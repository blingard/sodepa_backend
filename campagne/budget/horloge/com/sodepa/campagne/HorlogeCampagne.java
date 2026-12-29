package com.sodepa.campagne;

import org.springframework.aop.support.AopUtils;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Horloge pilotable et déclencheur des tâches planifiées, pour la campagne de
 * tests seulement.
 *
 * <p>
 * Cette classe vit hors de {@code src/} : elle n'est ni compilée ni livrée avec
 * l'application. Le lanceur de la campagne l'ajoute au classpath et la déclare
 * par {@code spring.main.sources}. L'heure simulée se lit dans un fichier, ce
 * qui permet d'avancer de plusieurs mois sans redémarrer.
 * </p>
 */
@Configuration
public class HorlogeCampagne {

    private static final ZoneId DOUALA = ZoneId.of("Africa/Douala");
    private static final Path DOSSIER = Path.of(System.getProperty("campagne.etat"));

    @Bean
    @Primary
    Clock horlogeDeCampagne() {
        return new Decalee(DOUALA);
    }

    /** Une ligne « ClasseDuBean.methode » dans le fichier « declencher » lance la tâche ; le résultat est écrit à côté. */
    @Bean
    ApplicationRunner declencheurDeCampagne(ApplicationContext contexte) {
        return arguments -> {
            Thread veille = new Thread(() -> surveiller(contexte), "campagne-declencheur");
            veille.setDaemon(true);
            veille.start();
        };
    }

    private static void surveiller(ApplicationContext contexte) {
        Path demande = DOSSIER.resolve("declencher");
        while (true) {
            try {
                if (Files.exists(demande)) {
                    String tache = Files.readString(demande).trim();
                    Files.delete(demande);
                    Files.writeString(DOSSIER.resolve("declenche"), tache + " " + lancer(contexte, tache));
                }
                Thread.sleep(200);
            } catch (InterruptedException e) {
                return;
            } catch (IOException e) {
                // Fichier en cours d'écriture : nouvelle lecture au tour suivant.
            }
        }
    }

    private static String lancer(ApplicationContext contexte, String tache) {
        String classe = tache.substring(0, tache.indexOf('.'));
        String methode = tache.substring(tache.indexOf('.') + 1);
        for (String nom : contexte.getBeanDefinitionNames()) {
            if (nom.equalsIgnoreCase(classe)) {
                Object bean = contexte.getBean(nom);
                try {
                    var m = AopUtils.getTargetClass(bean).getMethod(methode);
                    AopUtils.selectInvocableMethod(m, bean.getClass()).invoke(bean);
                    return "OK";
                } catch (InvocationTargetException e) {
                    return "ERREUR " + e.getCause();
                } catch (ReflectiveOperationException | RuntimeException e) {
                    return "ERREUR " + e;
                }
            }
        }
        return "ERREUR bean introuvable";
    }

    /** Heure réelle, plus l'écart entre la date demandée et l'instant où elle a été demandée. */
    private static final class Decalee extends Clock {
        private final ZoneId zone;

        private Decalee(ZoneId zone) {
            this.zone = zone;
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId autre) {
            return new Decalee(autre);
        }

        @Override
        public Instant instant() {
            return Instant.now().plus(ecart());
        }

        private static Duration ecart() {
            Path fichier = DOSSIER.resolve("horloge");
            try {
                if (!Files.exists(fichier)) {
                    return Duration.ZERO;
                }
                String texte = Files.readString(fichier).trim();
                if (texte.isEmpty()) {
                    return Duration.ZERO;
                }
                Instant voulu = LocalDateTime.parse(texte).atZone(DOUALA).toInstant();
                return Duration.between(Files.getLastModifiedTime(fichier).toInstant(), voulu);
            } catch (IOException e) {
                return Duration.ZERO;
            }
        }
    }
}

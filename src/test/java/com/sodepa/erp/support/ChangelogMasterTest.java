package com.sodepa.erp.support;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Le changelog maître inclut chaque changelog du dossier, une fois, un par
 * {@code include}.
 * <p>
 * Deux branches qui ajoutent chacune leur changelog en fin de fichier peuvent
 * fusionner sans conflit apparent en un seul {@code include} portant deux clés
 * {@code file} : le YAML reste lisible, mais l'une des deux clés écrase
 * l'autre et un changelog n'est jamais joué. Ce test lit le texte, pas le
 * YAML, précisément pour voir ce doublon.
 * </p>
 */
class ChangelogMasterTest {

    private static final Path DOSSIER = Path.of("src/main/resources/db/changelog");
    private static final Pattern FICHIER = Pattern.compile("^\\s*file:\\s*db/changelog/(\\S+)\\s*$");

    @Test
    @DisplayName("un fichier par include, chaque changelog du dossier inclus exactement une fois")
    void chaqueChangelogUneFois() throws IOException {
        List<String> lignes = Files.readAllLines(DOSSIER.resolve("db-changelog-master.yaml"), StandardCharsets.UTF_8);
        int includes = 0;
        List<String> inclus = new ArrayList<>();
        for (String ligne : lignes) {
            if (ligne.trim().equals("- include:")) {
                includes++;
            }
            Matcher m = FICHIER.matcher(ligne);
            if (m.matches()) {
                inclus.add(m.group(1));
            }
        }
        assertEquals(includes, inclus.size(), "un include porte plusieurs clés file, ou aucune");
        assertEquals(inclus.size(), new TreeSet<>(inclus).size(), "changelog inclus deux fois : " + inclus);

        TreeSet<String> presents = new TreeSet<>();
        try (Stream<Path> fichiers = Files.list(DOSSIER)) {
            fichiers.map(p -> p.getFileName().toString())
                    .filter(nom -> nom.matches("db-changelog-[0-9.]+\\.yaml"))
                    .forEach(presents::add);
        }
        assertEquals(presents, new TreeSet<>(inclus), "changelog du dossier absent du maître, ou inclus sans exister");
        List<String> numerotes = inclus.stream().filter(nom -> nom.matches("db-changelog-[0-9.]+\\.yaml")).toList();
        List<String> tries = numerotes.stream().sorted(Comparator.comparing(ChangelogMasterTest::numero)).toList();
        assertEquals(tries, numerotes, "changelogs inclus hors de l'ordre de leurs numéros");
    }

    private static double numero(String nom) {
        return Double.parseDouble(nom.replace("db-changelog-", "").replace(".yaml", ""));
    }
}

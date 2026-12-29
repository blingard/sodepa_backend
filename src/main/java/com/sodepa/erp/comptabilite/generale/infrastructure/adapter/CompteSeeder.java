package com.sodepa.erp.comptabilite.generale.infrastructure.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.CompteEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.CompteRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Charge le plan comptable SYSCOHADA au premier démarrage.
 *
 * <p>
 * Les comptes s'écrivent directement, sans demande de validation : le plan
 * officiel n'est la demande de personne, et seul le moteur tranche une demande.
 * </p>
 */
@Component
@RequiredArgsConstructor
@Slf4j
@Order(3)
public class CompteSeeder implements CommandLineRunner {

    private static final int NIVEAU_CLASSE = 1;

    private final CompteRepository compteRepository;

    /**
     * Le plan est chargé dès qu'il a ses classes : d'autres modules créent au
     * besoin des comptes isolés, qui ne disent rien de sa présence.
     */
    @Override
    public void run(String... args) {
        if (compteRepository.existsByNiveau(NIVEAU_CLASSE)) {
            log.info("Le plan comptable est déjà initialisé dans la base de données.");
            return;
        }
        ClassPathResource resource = new ClassPathResource("planComptableOHADA.json");
        if (!resource.exists()) {
            log.warn("Fichier planComptableOHADA.json introuvable dans le classpath. Initialisation annulée.");
            return;
        }
        try {
            Set<String> presents = compteRepository.findAll().stream()
                    .map(CompteEntity::getCode)
                    .collect(Collectors.toSet());
            List<CompteEntity> comptes = lire(resource).stream()
                    .filter(compte -> !presents.contains(compte.getCode()))
                    .toList();
            // Une seule transaction : le plan entre en entier, ou pas du tout.
            compteRepository.saveAll(comptes);
            log.info("Plan comptable SYSCOHADA initialisé : {} comptes enregistrés.", comptes.size());
        } catch (Exception e) {
            log.error("Erreur lors de l'initialisation du plan comptable : ", e);
        }
    }

    /** Classes, comptes principaux et sous-comptes du fichier, chacun après son parent. */
    private List<CompteEntity> lire(ClassPathResource resource) throws IOException {
        List<CompteEntity> comptes = new ArrayList<>();
        try (InputStream inputStream = resource.getInputStream()) {
            for (JsonNode classe : new ObjectMapper().readTree(inputStream)) {
                String codeClasse = classe.get("code").asText();
                String nature = determineNatureByClass(codeClasse);
                comptes.add(compte(classe, null, NIVEAU_CLASSE, nature));
                for (JsonNode principal : classe.path("comptes")) {
                    comptes.add(compte(principal, codeClasse, 2, nature));
                    ajouterSousComptesRecursif(comptes, principal, 3, nature);
                }
            }
        }
        return comptes;
    }

    private static void ajouterSousComptesRecursif(
            List<CompteEntity> comptes, JsonNode parent, int niveau, String nature) {
        String codeParent = parent.get("code").asText();
        for (JsonNode sousCompte : parent.path("sousComptes")) {
            comptes.add(compte(sousCompte, codeParent, niveau, nature));
            if (sousCompte.has("sousComptes") && sousCompte.path("sousComptes").isArray()) {
                ajouterSousComptesRecursif(comptes, sousCompte, niveau + 1, nature);
            }
        }
    }

    private static CompteEntity compte(JsonNode noeud, String codeParent, int niveau, String nature) {
        return CompteEntity.builder()
                .id(UUID.randomUUID())
                .code(noeud.get("code").asText())
                .intitule(noeud.get("intitule").asText())
                .parentCode(codeParent)
                .niveau(niveau)
                .nature(nature)
                .isAuxiliaire(false)
                .build();
    }

    private String determineNatureByClass(String classCode) {
        return switch (classCode) {
            case "1" -> "CAPITAUX_PROPRES_RESSOURCES_DURABLES";
            case "2" -> "ACTIF_IMMOBILISE";
            case "3" -> "STOCKS";
            case "4" -> "TIERS";
            case "5" -> "TRESORERIE";
            case "6" -> "CHARGE";
            case "7" -> "PRODUIT";
            case "8" -> "HAO";
            case "9" -> "ANALYTIQUE_ENGAGEMENTS";
            default -> "INCONNUE";
        };
    }
}

package com.sodepa.erp.budgetaire.depense.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.depense.application.outputs.ImputationOutput;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.structure.infrastructure.entities.StructureBudgetaireEntity;
import com.sodepa.erp.budgetaire.structure.infrastructure.repo.StructureBudgetaireRepository;
import com.sodepa.erp.budgetaire.transitoire.infrastructure.adapter.DisponibleTransitoire;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Lignes d'une dépense : ce qu'un visa, un bon d'engagement ou une caisse
 * contrôlent de la même façon avant de toucher au crédit, et ce que leurs
 * fiches en affichent.
 *
 * <p>
 * Une dépense relève d'une seule structure : c'est elle qui donne le numéro de
 * la pièce (H-08), l'ordonnateur qui signe et le périmètre de qui la voit. Le
 * disponible, lui, n'est contrôlé que par le moteur d'exécution, sous verrou.
 * </p>
 */
@Component
@RequiredArgsConstructor
public class LignesDepense {

    private final LigneBudgetaireRepository ligneRepository;
    private final ExerciceBudgetaireRepository exerciceRepository;
    private final StructureBudgetaireRepository structureRepository;
    private final PerimetreBudgetaire perimetre;
    private final DisponibleTransitoire disponibleTransitoire;

    /** Exercice et structure d'une dépense. */
    public record Dossier(ExerciceBudgetaireEntity exercice, StructureBudgetaireEntity structure) {
    }

    /**
     * Contrôle la saisie des lignes et le périmètre de l'utilisateur.
     *
     * @throws RequeteInvalideException si une ligne manque, se répète ou n'existe pas
     */
    public Dossier controler(List<ImputationLigne> imputations) {
        Dossier dossier = controlerSansPerimetre(imputations);
        perimetre.exigerAcces(dossier.structure().getId(), "Cette ligne budgétaire");
        return dossier;
    }

    /** Même contrôle pour la pièce d'un autre module, qui a vérifié les droits de l'utilisateur chez lui. */
    public Dossier controlerSansPerimetre(List<ImputationLigne> imputations) {
        if (imputations == null || imputations.isEmpty()) {
            throw new RequeteInvalideException("IMPUTATION_OBLIGATOIRE", "Imputez la dépense sur au moins une ligne.");
        }
        Set<UUID> ids = imputations.stream().map(ImputationLigne::ligneId).collect(Collectors.toSet());
        if (ids.size() != imputations.size()) {
            throw new RequeteInvalideException("LIGNE_EN_DOUBLE",
                    "Une ligne n'apparaît qu'une fois : cumulez ses montants.");
        }
        // Avant tout total : une somme de montants démesurés déborderait et passerait pour une petite dépense.
        if (imputations.stream().anyMatch(i -> i.montant() > LigneBudgetaireAdapter.CREDIT_MAX)) {
            throw new RequeteInvalideException("MONTANT_INVALIDE",
                    "Un montant est un nombre entier de FCFA, positif, inférieur à mille milliards.");
        }
        List<LigneBudgetaireEntity> lignes = ligneRepository.findAllById(ids);
        if (lignes.size() != ids.size()) {
            throw new RequeteInvalideException("LIGNE_INTROUVABLE", "Une des lignes choisies n'existe pas.");
        }
        if (lignes.stream().map(LigneBudgetaireEntity::getExerciceId).distinct().count() > 1) {
            throw new RequeteInvalideException("LIGNES_D_EXERCICES_DIFFERENTS",
                    "Une dépense porte sur les lignes d'un seul exercice.");
        }
        if (lignes.stream().map(LigneBudgetaireEntity::getStructureId).distinct().count() > 1) {
            throw new RequeteInvalideException("LIGNES_DE_STRUCTURES_DIFFERENTES",
                    "Une dépense relève d'une seule structure : établissez une pièce par structure.");
        }
        LigneBudgetaireEntity premiere = lignes.getFirst();
        return new Dossier(exercice(premiere.getExerciceId()), structure(premiere.getStructureId()));
    }

    public ExerciceBudgetaireEntity exercice(UUID id) {
        return exerciceRepository.findById(id)
                .orElseThrow(() -> new IllegalStateException("Exercice " + id + " introuvable"));
    }

    public StructureBudgetaireEntity structure(UUID id) {
        return structureRepository.findById(id)
                .orElseThrow(() -> new IllegalStateException("Structure " + id + " introuvable"));
    }

    /** Lignes de plusieurs pièces, lues en une fois : une page de fiches ne les lit pas une par une. */
    public Descriptions decrire(Collection<UUID> ligneIds) {
        Map<UUID, Description> parId = new HashMap<>();
        if (!ligneIds.isEmpty()) {
            Map<UUID, Long> restes = disponibleTransitoire.restes(ligneIds);
            for (Object[] r : ligneRepository.descriptions(ligneIds)) {
                Long reste = restes.get((UUID) r[0]);
                parId.put((UUID) r[0], new Description(r[1] + " × " + r[3], (String) r[2], (String) r[4],
                        reste == null ? nombre(r[5]) - nombre(r[6]) - nombre(r[7]) : reste, reste != null));
            }
        }
        return new Descriptions(parId);
    }

    /** Nom d'une ligne dans un message : « Salaires — Abattoir de Yaoundé (GA-01) ». */
    public Map<UUID, String> nommer(Collection<UUID> ligneIds) {
        Map<UUID, String> noms = new HashMap<>();
        if (!ligneIds.isEmpty()) {
            List<Object[]> rangs = ligneRepository.descriptions(ligneIds);
            Map<UUID, String> structures = structures(rangs.stream().map(r -> (UUID) r[8]).collect(Collectors.toSet()));
            rangs.forEach(r -> noms.put((UUID) r[0], r[4] + " — " + structures.get((UUID) r[8]) + " (" + r[1] + ")"));
        }
        return noms;
    }

    private static long nombre(Object valeur) {
        return valeur == null ? 0 : ((Number) valeur).longValue();
    }

    private record Description(String reference, String element, String nature, long disponible,
                               boolean transitoire) {
    }

    /** Descriptions lues, prêtes à compléter les imputations de chaque pièce. */
    public static final class Descriptions {
        private final Map<UUID, Description> parId;

        private Descriptions(Map<UUID, Description> parId) {
            this.parId = parId;
        }

        public List<ImputationOutput> de(Collection<ImputationLigne> imputations) {
            return imputations.stream().map(i -> {
                Description d = parId.getOrDefault(i.ligneId(), new Description("?", "?", "?", 0, false));
                return new ImputationOutput(i.ligneId(), d.reference(), d.element(), d.nature(), i.montant(),
                        d.disponible(), d.transitoire());
            }).toList();
        }
    }

    /** Année de chaque exercice, pour les listes. */
    public Map<UUID, Integer> annees(Collection<UUID> exerciceIds) {
        return exerciceRepository.findAllById(exerciceIds).stream().collect(
                Collectors.toMap(ExerciceBudgetaireEntity::getId, ExerciceBudgetaireEntity::getAnnee));
    }

    /** Intitulé de l'unité de chaque structure, pour les listes. */
    public Map<UUID, String> structures(Collection<UUID> structureIds) {
        Map<UUID, String> noms = new HashMap<>();
        if (!structureIds.isEmpty()) {
            structureRepository.intitules(structureIds).forEach(r -> noms.put((UUID) r[0], (String) r[2]));
        }
        return noms;
    }
}

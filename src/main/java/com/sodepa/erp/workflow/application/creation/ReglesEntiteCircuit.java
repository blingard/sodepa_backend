package com.sodepa.erp.workflow.application.creation;

import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.workflow.infrastructure.entities.PolitiqueValidation;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDomaine;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowEtapeDefinitionEntity;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Règles de configuration d'un circuit : ce sur quoi il porte, et ses étapes
 * qui créent une entité.
 */
@Component
public class ReglesEntiteCircuit {

    private final CatalogueEntitesCircuit catalogue;
    private final OperationsEnAttente operations;

    public ReglesEntiteCircuit(CatalogueEntitesCircuit catalogue, OperationsEnAttente operations) {
        this.catalogue = catalogue;
        this.operations = operations;
    }

    /** Entité d'un circuit et domaine qui en découle. */
    public record Cible(String entite, WorkflowDomaine domaine) {
    }

    /**
     * Entité et domaine d'un circuit qu'on crée ou modifie. Sans entité, le
     * circuit garde la sienne, ou devient une opération métier. Le domaine
     * d'un type se déduit ; celui d'une opération métier ou d'un document GED
     * se choisit.
     *
     * @param actuelle entité du circuit modifié ; {@code null} à la création
     * @param figee    l'entité du circuit modifié ne change plus
     */
    public Cible cible(String demandee, WorkflowDomaine domaineDemande, String actuelle, boolean figee) {
        String entite = demandee == null || demandee.isBlank()
                ? (actuelle != null ? actuelle : CatalogueEntitesCircuit.OPERATION)
                : CatalogueEntitesCircuit.normaliser(demandee);
        CatalogueEntitesCircuit.EntiteCircuit e = catalogue.trouver(entite)
                .orElseThrow(() -> new RequeteInvalideException("ENTITE_INCONNUE",
                        "Ce circuit ne peut pas porter sur « " + demandee + " »."));
        if (actuelle != null && !entite.equals(actuelle) && figee) {
            throw new ConflitMetierException("ENTITE_FIGEE",
                    "Ce circuit a déjà été mis en service : il porte sur « " + catalogue.libelle(actuelle)
                            + " » et n'en change plus. Dupliquez-le pour un autre type.");
        }
        if (CatalogueEntitesCircuit.TOUS_TYPES.equals(entite) && !CatalogueEntitesCircuit.TOUS_TYPES.equals(actuelle)) {
            throw new RequeteInvalideException("ENTITE_RESERVEE",
                    "« " + e.libelle() + " » est réservé au circuit standard.");
        }
        if (!e.speciale()) {
            return new Cible(entite, e.domaine());
        }
        if (domaineDemande == null) {
            if (CatalogueEntitesCircuit.TOUS_TYPES.equals(entite)) {
                return new Cible(entite, WorkflowDomaine.GOUVERNANCE);
            }
            throw new RequeteInvalideException("DOMAINE_OBLIGATOIRE",
                    "Choisissez le domaine de ce circuit : « " + e.libelle() + " » n'en impose pas.");
        }
        return new Cible(entite, domaineDemande);
    }

    /**
     * Les étapes qui créent une entité : un type qu'un module sait créer,
     * différent de celui du circuit, des champs obligatoires qui existent, un
     * seul valideur pour saisir, et au moins une étape active après elles
     * pour relire la saisie.
     */
    public void verifierEtapes(WorkflowDefinitionEntity def) {
        List<WorkflowEtapeDefinitionEntity> etapes = def.getEtapes() != null ? def.getEtapes() : List.of();
        Optional<Integer> derniereActive = etapes.stream()
                .filter(WorkflowEtapeDefinitionEntity::isActif)
                .map(WorkflowEtapeDefinitionEntity::getOrdre)
                .max(Comparator.naturalOrder());
        for (WorkflowEtapeDefinitionEntity etape : etapes) {
            if (etape.getEntiteACreer() == null || etape.getEntiteACreer().isBlank()) {
                etape.setEntiteACreer(null);
                etape.setChampsCreationObligatoires(null);
                etape.setChampsCreationSaisis(null);
                continue;
            }
            String type = CatalogueEntitesCircuit.normaliser(etape.getEntiteACreer());
            etape.setEntiteACreer(type);
            String nom = "l'étape « " + etape.getIntitule() + " »";
            if (!catalogue.estCreable(type)) {
                throw new RequeteInvalideException("ETAPE_ENTITE_NON_CREABLE",
                        "Une étape ne peut pas créer « " + catalogue.libelle(type) + " » (" + nom + ").");
            }
            if (type.equals(def.getEntite())) {
                throw new RequeteInvalideException("ETAPE_MEME_ENTITE",
                        "Ce circuit crée déjà « " + catalogue.libelle(type) + " » à sa fin : " + nom
                                + " doit créer un autre type.");
            }
            if (etape.getPolitiqueValidation() != null
                    && etape.getPolitiqueValidation() != PolitiqueValidation.ONLY_ONE_CAN_VALIDATE) {
                throw new RequeteInvalideException("ETAPE_CREATION_POLITIQUE",
                        "Un seul valideur saisit l'entité : " + nom + " doit être validée par un seul valideur.");
            }
            if (etape.isActif() && derniereActive.isPresent() && derniereActive.get().equals(etape.getOrdre())) {
                throw new RequeteInvalideException("ETAPE_CREATION_DERNIERE",
                        "Une autre étape doit relire la saisie : " + nom + " ne peut pas être la dernière.");
            }
            List<String> enPlus = etape.getChampsCreationObligatoires() != null
                    ? etape.getChampsCreationObligatoires() : List.of();
            Set<String> connus = operations.champsCreation(type).stream()
                    .map(ChampModifiableResponse::cle).collect(Collectors.toSet());
            List<String> saisis = etape.getChampsCreationSaisis();
            List<String> inconnus = java.util.stream.Stream.concat(enPlus.stream(),
                            saisis != null ? saisis.stream() : java.util.stream.Stream.empty())
                    .filter(c -> !connus.contains(c)).distinct().toList();
            if (!inconnus.isEmpty()) {
                throw new RequeteInvalideException("CHAMP_INCONNU",
                        "Ces champs n'appartiennent pas à « " + catalogue.libelle(type) + " » : "
                                + String.join(", ", inconnus) + ".");
            }
            etape.setChampsCreationObligatoires(enPlus.isEmpty() ? null : List.copyOf(enPlus));
            // Un champ rendu obligatoire est forcément saisi à l'étape.
            if (saisis != null) {
                Set<String> retenus = new java.util.LinkedHashSet<>(saisis);
                retenus.addAll(enPlus);
                etape.setChampsCreationSaisis(List.copyOf(retenus));
            }
        }
    }
}

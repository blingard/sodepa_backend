package com.sodepa.erp.budgetaire.nomenclature.infrastructure.event;

import com.sodepa.erp.budgetaire.commun.OperationReferentiel;
import com.sodepa.erp.budgetaire.nomenclature.application.IndicateurCible;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.ArrayList;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

/**
 * Charge utile d'une demande portant sur un élément de la nomenclature, telle
 * que la stocke le maker-checker.
 *
 * <p>
 * Une seule forme pour les quatre opérations : seuls les champs utiles à
 * l'opération sont remplis. Pour une modification, la charge porte l'état
 * voulu complet des champs modifiables (libellé, description, responsable) :
 * un champ absent est un champ vidé, pas un champ inchangé.
 * </p>
 *
 * <p>
 * La conversion est faite à la main, comme pour l'exercice : la charge revient
 * de la base en {@code Map} JSON, et les identifiants y sont des chaînes.
 * </p>
 *
 * @param operation     opération demandée
 * @param niveau        niveau de l'élément (création)
 * @param code          code de l'élément (création) : absent depuis que le code est attribué à la
 *                      création réelle, il ne figure que dans les demandes soumises auparavant
 * @param libelle       libellé (création, modification)
 * @param description   description facultative (création, modification)
 * @param parentId      parent (création d'un élément qui n'est pas un programme)
 * @param responsableId utilisateur responsable (création, modification)
 * @param motif         motif (désactivation, réactivation)
 * @param indicateurs   indicateurs et cibles, état voulu complet (création, modification) ;
 *                      absent d'une demande soumise avant US-BUD-105, il vaut liste vide
 */
public record DemandeNomenclatureEvent(
        OperationReferentiel operation,
        NiveauProgrammatique niveau,
        String code,
        String libelle,
        String description,
        UUID parentId,
        UUID responsableId,
        String motif,
        List<IndicateurCible> indicateurs
) {

    public DemandeNomenclatureEvent {
        indicateurs = indicateurs == null ? null : List.copyOf(indicateurs);
    }

    public static DemandeNomenclatureEvent creation(NiveauProgrammatique niveau, String code, String libelle,
                                                    String description, UUID parentId, UUID responsableId,
                                                    List<IndicateurCible> indicateurs) {
        return new DemandeNomenclatureEvent(OperationReferentiel.CREER, niveau, code, libelle, description,
                parentId, responsableId, null, indicateurs);
    }

    /** Création sans indicateur. */
    public static DemandeNomenclatureEvent creation(NiveauProgrammatique niveau, String code, String libelle,
                                                    String description, UUID parentId, UUID responsableId) {
        return creation(niveau, code, libelle, description, parentId, responsableId, List.of());
    }

    public static DemandeNomenclatureEvent modification(String libelle, String description, UUID responsableId,
                                                        List<IndicateurCible> indicateurs) {
        return new DemandeNomenclatureEvent(OperationReferentiel.MODIFIER, null, null, libelle, description,
                null, responsableId, null, indicateurs);
    }

    /** Modification sans indicateur : ceux de l'élément sont retirés. */
    public static DemandeNomenclatureEvent modification(String libelle, String description, UUID responsableId) {
        return modification(libelle, description, responsableId, List.of());
    }

    public static DemandeNomenclatureEvent changementEtat(OperationReferentiel operation, String motif) {
        return new DemandeNomenclatureEvent(operation, null, null, null, null, null, null, motif, null);
    }

    /** Charge à confier au maker-checker ; les champs vides n'y figurent pas. */
    public Map<String, Object> versCharge() {
        Map<String, Object> charge = new LinkedHashMap<>();
        charge.put("operation", operation.name());
        ajouter(charge, "niveau", niveau == null ? null : niveau.name());
        ajouter(charge, "code", code);
        ajouter(charge, "libelle", libelle);
        ajouter(charge, "description", description);
        ajouter(charge, "parentId", parentId == null ? null : parentId.toString());
        ajouter(charge, "responsableId", responsableId == null ? null : responsableId.toString());
        ajouter(charge, "motif", motif);
        // Une liste vide n'est pas écrite : son absence vaut déjà « aucun indicateur ».
        if (indicateurs != null && !indicateurs.isEmpty()) {
            List<Map<String, Object>> liste = new ArrayList<>();
            for (IndicateurCible i : indicateurs) {
                Map<String, Object> indicateur = new LinkedHashMap<>();
                indicateur.put("libelle", i.libelle());
                indicateur.put("unite", i.unite());
                indicateur.put("cible", i.cible().toPlainString());
                liste.add(indicateur);
            }
            charge.put("indicateurs", liste);
        }
        return charge;
    }

    public static DemandeNomenclatureEvent depuisCharge(Map<String, Object> charge) {
        if (charge == null) {
            throw illisible();
        }
        try {
            String niveau = texte(charge, "niveau");
            String parent = texte(charge, "parentId");
            String responsable = texte(charge, "responsableId");
            OperationReferentiel operation = OperationReferentiel.valueOf(texte(charge, "operation"));
            return new DemandeNomenclatureEvent(
                    operation,
                    niveau == null ? null : NiveauProgrammatique.valueOf(niveau),
                    texte(charge, "code"),
                    texte(charge, "libelle"),
                    texte(charge, "description"),
                    parent == null ? null : UUID.fromString(parent),
                    responsable == null ? null : UUID.fromString(responsable),
                    texte(charge, "motif"),
                    indicateurs(charge.get("indicateurs"), operation));
        } catch (IllegalArgumentException | NullPointerException | ClassCastException e) {
            throw illisible();
        }
    }

    /**
     * Une création ou une modification porte toujours une liste ; une
     * demande soumise avant US-BUD-105 n'en a pas, ce qui vaut « aucun
     * indicateur ».
     */
    private static List<IndicateurCible> indicateurs(Object valeur, OperationReferentiel operation) {
        if (valeur == null) {
            return operation == OperationReferentiel.CREER || operation == OperationReferentiel.MODIFIER
                    ? List.of() : null;
        }
        List<IndicateurCible> liste = new ArrayList<>();
        for (Object element : (List<?>) valeur) {
            Map<?, ?> indicateur = (Map<?, ?>) element;
            liste.add(new IndicateurCible(
                    String.valueOf(indicateur.get("libelle")),
                    String.valueOf(indicateur.get("unite")),
                    new BigDecimal(String.valueOf(indicateur.get("cible")))));
        }
        return liste;
    }

    private static void ajouter(Map<String, Object> charge, String cle, String valeur) {
        if (valeur != null) {
            charge.put(cle, valeur);
        }
    }

    private static String texte(Map<String, Object> charge, String cle) {
        Object valeur = charge.get(cle);
        return valeur == null ? null : valeur.toString();
    }

    private static RequeteInvalideException illisible() {
        return new RequeteInvalideException("DEMANDE_ILLISIBLE",
                "La demande ne décrit pas lisiblement l'opération à appliquer à la nomenclature.");
    }
}

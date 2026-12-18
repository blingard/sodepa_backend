package com.sodepa.erp.achats.infrastructure.adapter.circuit;

import com.sodepa.erp.achats.application.AchatsService;
import com.sodepa.erp.achats.infrastructure.adapter.regles.RegleCreationMarcheDossier;
import com.sodepa.erp.achats.infrastructure.repo.ExpressionBesoinRepository;
import com.sodepa.erp.achats.infrastructure.repo.FournisseurRepository;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.achats.presentation.requests.CreerMarcheDossierRequest;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Création d'un dossier de commande d'une ligne par une étape de circuit. La
 * procédure, l'examen CIPM et le numéro découlent du montant, comme dans le
 * module ; la TVA se saisit en pourcentage, au taux en vigueur à défaut.
 */
@Component
@RequiredArgsConstructor
public class MarcheDossierCreateurCircuit
        implements CreateurEntite<MarcheDossierCreateurCircuit.CreationMarcheDossierCircuit> {

    public record CreationMarcheDossierCircuit(
            @NotBlank @Size(max = 50) String objet,
            UUID expressionBesoinId,
            @NotNull UUID fournisseurId,
            @Size(max = 50) String ligneBudgetaireCode,
            /** Ligne choisie dans la liste des lignes imputables : elle fait foi et donne le code. */
            UUID ligneBudgetaireId,
            @PositiveOrZero Integer delaiLivraisonJours,
            @NotBlank @Size(max = 255) String designation,
            @NotNull @Positive BigDecimal quantite,
            @Size(max = 30) String uniteMesure,
            @NotNull @Positive BigDecimal prixUnitaireHt,
            @Positive BigDecimal tauxTva
    ) {
    }

    private final AchatsService achatsService;
    private final FournisseurRepository fournisseurRepository;
    private final ExpressionBesoinRepository expressionBesoinRepository;
    private final RegleCreationMarcheDossier regleDossier;

    @Override
    public String type() {
        return "MARCHE_DOSSIER";
    }

    @Override
    public Class<CreationMarcheDossierCircuit> formulaire() {
        return CreationMarcheDossierCircuit.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return Map.of(
                "expressionBesoinId", ReferenceCible.parId(ExpressionBesoinReferencesCircuit.TYPE),
                "fournisseurId", ReferenceCible.parId(FournisseurReferencesCircuit.TYPE),
                "ligneBudgetaireId", ReferenceCible.parId(com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.circuit.LignesImputablesReferencesCircuit.TYPE));
    }

    /**
     * Même contrôle que l'API : fournisseur actif, expression de besoin non
     * rejetée, dossier ressemblant. Fournisseur et expression peuvent naître
     * dans le même circuit : sans eux, le reste est déjà contrôlé. Le numéro
     * est attribué à la création.
     */
    @Override
    public RegleDeCreation<CreationMarcheDossierCircuit> regle() {
        return regleDossier.pour(f -> requete(f,
                fournisseurRepository.existsById(f.fournisseurId()) ? f.fournisseurId() : null,
                f.expressionBesoinId() != null && expressionBesoinRepository.existsById(f.expressionBesoinId())
                        ? f.expressionBesoinId() : null));
    }

    /** Modification par une étape : la ligne choisie et le texte d'imputation, contrôlés comme à la création. */
    @Override
    public void controlerModification(Map<String, Object> champs) {
        regleDossier.exigerImputationModifiee(champs);
    }

    @Override
    public String creer(CreationMarcheDossierCircuit f, ContexteCreation contexte) {
        return achatsService.creerDossierDepuisCircuit(requete(f, f.fournisseurId(), f.expressionBesoinId())).toString();
    }

    private static CreerMarcheDossierRequest requete(CreationMarcheDossierCircuit f, UUID fournisseurId, UUID besoinId) {
        return CreerMarcheDossierRequest.builder()
                .expressionBesoinId(besoinId)
                .fournisseurId(fournisseurId)
                .objet(f.objet().trim())
                .ligneBudgetaireCode(f.ligneBudgetaireCode())
                .ligneBudgetaireId(f.ligneBudgetaireId())
                .delaiLivraisonJours(f.delaiLivraisonJours())
                .lignes(List.of(CreerMarcheDossierRequest.LigneMarcheDossierRequest.builder()
                        .designation(f.designation().trim())
                        .quantite(f.quantite())
                        .uniteMesure(f.uniteMesure() != null && !f.uniteMesure().isBlank() ? f.uniteMesure().trim() : null)
                        .prixUnitaireHt(f.prixUnitaireHt())
                        .tauxTva(f.tauxTva())
                        .build()))
                .build();
    }
}

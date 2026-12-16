package com.sodepa.erp.achats.infrastructure.adapter.circuit;

import com.sodepa.erp.achats.application.AchatsService;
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
            @PositiveOrZero Integer delaiLivraisonJours,
            @NotBlank @Size(max = 255) String designation,
            @NotNull @Positive BigDecimal quantite,
            @Size(max = 20) String uniteMesure,
            @NotNull @Positive BigDecimal prixUnitaireHt,
            @Positive BigDecimal tauxTva
    ) {
    }

    private final AchatsService achatsService;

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
                "fournisseurId", ReferenceCible.parId(FournisseurReferencesCircuit.TYPE));
    }

    @Override
    public String creer(CreationMarcheDossierCircuit f, ContexteCreation contexte) {
        return achatsService.creerDossierDepuisCircuit(CreerMarcheDossierRequest.builder()
                .expressionBesoinId(f.expressionBesoinId())
                .fournisseurId(f.fournisseurId())
                .objet(f.objet().trim())
                .ligneBudgetaireCode(f.ligneBudgetaireCode())
                .delaiLivraisonJours(f.delaiLivraisonJours())
                .lignes(List.of(CreerMarcheDossierRequest.LigneMarcheDossierRequest.builder()
                        .designation(f.designation().trim())
                        .quantite(f.quantite())
                        .uniteMesure(f.uniteMesure() != null && !f.uniteMesure().isBlank() ? f.uniteMesure().trim() : null)
                        .prixUnitaireHt(f.prixUnitaireHt())
                        .tauxTva(f.tauxTva())
                        .build()))
                .build()).toString();
    }
}

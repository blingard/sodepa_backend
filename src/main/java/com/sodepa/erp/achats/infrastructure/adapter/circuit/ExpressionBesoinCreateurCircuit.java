package com.sodepa.erp.achats.infrastructure.adapter.circuit;

import com.sodepa.erp.achats.application.AchatsService;
import com.sodepa.erp.achats.infrastructure.adapter.regles.RegleCreationExpressionBesoin;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.achats.presentation.requests.CreerExpressionBesoinRequest;
import com.sodepa.erp.organigramme.infrastructure.adapter.circuit.UnitesReferencesCircuit;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Création d'une expression de besoin d'une ligne par une étape de circuit. Le
 * demandeur est la personne qui a saisi ; le numéro est attribué par le module.
 */
@Component
@RequiredArgsConstructor
public class ExpressionBesoinCreateurCircuit
        implements CreateurEntite<ExpressionBesoinCreateurCircuit.CreationExpressionBesoinCircuit> {

    public record CreationExpressionBesoinCircuit(
            @NotNull UUID uniteOrganisationnelleId,
            @Size(max = 100) String ligneBudgetaireImputation,
            /** Ligne choisie dans la liste des lignes imputables : elle fait foi et donne le texte. */
            UUID ligneBudgetaireId,
            @NotBlank @Size(min = 10, max = 100) String motif,
            @NotBlank @Size(min = 10, max = 100) String designation,
            @Size(min = 10, max = 100) String specificationsTechniques,
            @Size(max = 30) String uniteMesure,
            @NotNull @Positive BigDecimal quantite,
            @NotNull @Positive BigDecimal prixUnitaireEstime
    ) {
    }

    private final AchatsService achatsService;
    private final EmployeRepository employeRepository;
    private final UserRepository userRepository;
    private final UniteOrganisationnelleRepository uniteRepository;
    private final RegleCreationExpressionBesoin regleExpressionBesoin;

    @Override
    public String type() {
        return "EXPRESSION_BESOIN";
    }

    @Override
    public Class<CreationExpressionBesoinCircuit> formulaire() {
        return CreationExpressionBesoinCircuit.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return Map.of(
                "uniteOrganisationnelleId", ReferenceCible.parId(UnitesReferencesCircuit.TYPE),
                "ligneBudgetaireId", ReferenceCible.parId(com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.circuit.LignesImputablesReferencesCircuit.TYPE));
    }

    /**
     * Même contrôle que l'API : unité existante, article déjà demandé par
     * l'unité cette année. L'unité peut naître dans le même circuit : sans
     * elle, le reste est déjà contrôlé. Le numéro est attribué à la création.
     */
    @Override
    public RegleDeCreation<CreationExpressionBesoinCircuit> regle() {
        return regleExpressionBesoin.pour(f -> requete(f,
                        uniteRepository.existsById(f.uniteOrganisationnelleId()) ? f.uniteOrganisationnelleId() : null),
                Map.of("lignes", "designation"));
    }

    /** Modification par une étape : la ligne choisie et le texte d'imputation, contrôlés comme à la création. */
    @Override
    public void controlerModification(Map<String, Object> champs) {
        regleExpressionBesoin.exigerImputationModifiee(champs);
    }

    @Override
    public String creer(CreationExpressionBesoinCircuit f, ContexteCreation contexte) {
        CreerExpressionBesoinRequest requete = requete(f, f.uniteOrganisationnelleId());
        if (contexte.makerId() != null) {
            employeRepository.findByUtilisateurId(contexte.makerId()).ifPresent(e -> requete.setDemandeurId(e.getId()));
            userRepository.findById(contexte.makerId())
                    .ifPresent(u -> requete.setDemandeurNom(u.getPrenom() + " " + u.getNom()));
        }
        return achatsService.creerExpressionBesoinDepuisCircuit(requete).toString();
    }

    private static CreerExpressionBesoinRequest requete(CreationExpressionBesoinCircuit f, UUID uniteId) {
        return CreerExpressionBesoinRequest.builder()
                .uniteOrganisationnelleId(uniteId)
                .motif(f.motif().trim())
                .ligneBudgetaireImputation(f.ligneBudgetaireImputation())
                .ligneBudgetaireId(f.ligneBudgetaireId())
                .lignes(List.of(CreerExpressionBesoinRequest.LigneExpressionBesoinRequest.builder()
                        .designation(f.designation().trim())
                        .specificationsTechniques(f.specificationsTechniques())
                        .quantite(f.quantite())
                        .uniteMesure(f.uniteMesure() != null && !f.uniteMesure().isBlank() ? f.uniteMesure().trim() : null)
                        .prixUnitaireEstime(f.prixUnitaireEstime())
                        .build()))
                .build();
    }
}

package com.sodepa.erp.tresorerie.regies.infrastructure.adapter.circuit;

import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.tresorerie.regies.application.RegiesTresorerieService;
import com.sodepa.erp.tresorerie.regies.infrastructure.repo.TresorerieRegieRepository;
import com.sodepa.erp.tresorerie.regies.presentation.requests.EnregistrerDepenseRegieRequest;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

/**
 * Dépense de régie par une étape de circuit : plafond d'une menue dépense et
 * solde de la caisse sont contrôlés par le module, qui débite la régie.
 */
@Component
@RequiredArgsConstructor
public class RegieDepenseCreateurCircuit
        implements CreateurEntite<RegieDepenseCreateurCircuit.CreationDepenseRegieCircuit> {

    public record CreationDepenseRegieCircuit(
            @NotNull UUID regieId,
            @NotNull LocalDate dateDepense,
            @NotBlank @Size(max = 150) String beneficiaire,
            @NotBlank @Size(max = 255) String motif,
            @Size(max = 100) String imputationBudgetaire,
            /** Ligne choisie dans la liste des lignes imputables : elle fait foi et donne le texte. */
            UUID ligneBudgetaireId,
            @NotNull @DecimalMin("1") BigDecimal montantDepenseFcfa,
            @Size(max = 100) String justificatifRef
    ) {
    }

    private final RegiesTresorerieService regiesService;
    private final TresorerieRegieRepository regieRepository;
    private final com.sodepa.erp.tresorerie.regies.infrastructure.adapter.regles.RegleCreationDepenseRegie regleDepense;

    @Override
    public String type() {
        return "REGIE_DEPENSE";
    }

    @Override
    public Class<CreationDepenseRegieCircuit> formulaire() {
        return CreationDepenseRegieCircuit.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return Map.of(
                "regieId", ReferenceCible.parId(RegieReferencesCircuit.TYPE),
                "ligneBudgetaireId", ReferenceCible.parId(com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.circuit.LignesImputablesReferencesCircuit.TYPE));
    }

    /**
     * Règles du module : date non future, plafond d'une menue dépense ; la
     * régie peut naître dans le même circuit, inconnue elle n'est contrôlée
     * (active, caisse suffisante) qu'à la création réelle ; même dépense le
     * même jour : doublon probable.
     */
    @Override
    public com.sodepa.erp.share.doublons.RegleDeCreation<CreationDepenseRegieCircuit> regle() {
        return regleDepense.pour(f -> requete(f, regieRepository.existsById(f.regieId()) ? f.regieId() : null));
    }

    /** Modification par une étape : la ligne choisie et le texte d'imputation, contrôlés comme à la création. */
    @Override
    public void controlerModification(Map<String, Object> champs) {
        regleDepense.exigerImputationModifiee(champs);
    }

    @Override
    public String creer(CreationDepenseRegieCircuit f, ContexteCreation contexte) {
        return regiesService.enregistrerDepenseDepuisCircuit(requete(f, f.regieId())).toString();
    }

    private static EnregistrerDepenseRegieRequest requete(CreationDepenseRegieCircuit f, UUID regieId) {
        return EnregistrerDepenseRegieRequest.builder()
                .regieId(regieId)
                .dateDepense(f.dateDepense())
                .beneficiaire(f.beneficiaire().trim())
                .motif(f.motif().trim())
                .imputationBudgetaire(f.imputationBudgetaire())
                .ligneBudgetaireId(f.ligneBudgetaireId())
                .montantDepenseFcfa(f.montantDepenseFcfa())
                .justificatifRef(f.justificatifRef() != null && !f.justificatifRef().isBlank() ? f.justificatifRef().trim() : null)
                .build();
    }
}

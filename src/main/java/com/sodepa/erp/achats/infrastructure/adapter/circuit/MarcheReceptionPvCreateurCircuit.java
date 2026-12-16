package com.sodepa.erp.achats.infrastructure.adapter.circuit;

import com.sodepa.erp.achats.application.AchatsService;
import com.sodepa.erp.achats.infrastructure.entities.ResultatConformitePv;
import com.sodepa.erp.achats.presentation.requests.EnregistrerPvReceptionRequest;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

/**
 * Enregistrement d'un procès-verbal de réception par une étape de circuit. Le
 * fichier déposé à la saisie rejoint le stockage du module, qui numérote le PV.
 */
@Component
@RequiredArgsConstructor
public class MarcheReceptionPvCreateurCircuit
        implements CreateurEntite<MarcheReceptionPvCreateurCircuit.CreationPvReceptionCircuit> {

    public record CreationPvReceptionCircuit(
            @NotNull UUID dossierId,
            @NotNull @PastOrPresent LocalDate dateReception,
            @NotBlank @Size(max = 255) String lieuReception,
            @NotNull ResultatConformitePv resultatConformite,
            @Size(max = 255) String observations,
            @Size(max = 100) String numeroFactureDefinitive,
            @Positive BigDecimal montantFactureLiquide,
            @NotNull MultipartFile fichierPv
    ) {
    }

    private final AchatsService achatsService;

    @Override
    public String type() {
        return "MARCHE_RECEPTION_PV";
    }

    @Override
    public Class<CreationPvReceptionCircuit> formulaire() {
        return CreationPvReceptionCircuit.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return Map.of(
                "dossierId", ReferenceCible.parId(MarcheDossierReferencesCircuit.TYPE));
    }

    @Override
    public String creer(CreationPvReceptionCircuit f, ContexteCreation contexte) {
        MultipartFile fichier = contexte.fichier("fichierPv")
                .orElseThrow(() -> new RequeteInvalideException("FICHIER_PV_MANQUANT",
                        "Le fichier du procès-verbal de réception est obligatoire."));
        return achatsService.enregistrerPvDepuisCircuit(EnregistrerPvReceptionRequest.builder()
                .dossierId(f.dossierId())
                .dateReception(f.dateReception())
                .lieuReception(f.lieuReception().trim())
                .resultatConformite(f.resultatConformite())
                .observations(f.observations())
                .numeroFactureDefinitive(f.numeroFactureDefinitive())
                .montantFactureLiquide(f.montantFactureLiquide())
                .fichierPv(fichier)
                .build()).toString();
    }
}

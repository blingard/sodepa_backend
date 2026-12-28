package com.sodepa.erp.budgetaire.campagne.presentation.rest;

import com.sodepa.erp.budgetaire.campagne.application.inputs.DeposerLivrableInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.EtapeInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.ModifierEcheanceInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.MotifCampagneInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.OuvrirCampagneInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.PieceCampagneInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.RedigerLettreInput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.CampagneOutput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.CampagneResumeOutput;
import com.sodepa.erp.budgetaire.campagne.application.usecase.ConsulterCampagneUseCase;
import com.sodepa.erp.budgetaire.campagne.application.usecase.DeposerLivrableUseCase;
import com.sodepa.erp.budgetaire.campagne.application.usecase.EditerLettreUseCase;
import com.sodepa.erp.budgetaire.campagne.application.usecase.ListerCampagnesUseCase;
import com.sodepa.erp.budgetaire.campagne.application.usecase.ModifierEcheanceUseCase;
import com.sodepa.erp.budgetaire.campagne.application.usecase.OuvrirCampagneUseCase;
import com.sodepa.erp.budgetaire.campagne.application.usecase.RedigerLettreUseCase;
import com.sodepa.erp.budgetaire.campagne.application.usecase.RefuserLettreUseCase;
import com.sodepa.erp.budgetaire.campagne.application.usecase.RouvrirEtapeUseCase;
import com.sodepa.erp.budgetaire.campagne.application.usecase.SignerLettreUseCase;
import com.sodepa.erp.budgetaire.campagne.application.usecase.SoumettreLettreUseCase;
import com.sodepa.erp.budgetaire.campagne.application.usecase.TelechargerPieceCampagneUseCase;
import com.sodepa.erp.budgetaire.campagne.presentation.requests.ModifierEcheanceRequest;
import com.sodepa.erp.budgetaire.campagne.presentation.requests.MotifCampagneRequest;
import com.sodepa.erp.budgetaire.campagne.presentation.requests.OuvrirCampagneRequest;
import com.sodepa.erp.budgetaire.campagne.presentation.requests.RedigerLettreRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/** Campagne de préparation du budget : lettre-circulaire et chronogramme (US-BUD-501, US-BUD-502). */
@RestController
@RequestMapping("/api/budget/campagnes")
@RequiredArgsConstructor
@Tag(name = "Budget — campagne", description = "Préparation du budget d'un exercice : lettre-circulaire et chronogramme")
public class CampagneRestController {

    private final ListerCampagnesUseCase listerCampagnesUseCase;
    private final OuvrirCampagneUseCase ouvrirCampagneUseCase;
    private final ConsulterCampagneUseCase consulterCampagneUseCase;
    private final RedigerLettreUseCase redigerLettreUseCase;
    private final SoumettreLettreUseCase soumettreLettreUseCase;
    private final SignerLettreUseCase signerLettreUseCase;
    private final RefuserLettreUseCase refuserLettreUseCase;
    private final EditerLettreUseCase editerLettreUseCase;
    private final ModifierEcheanceUseCase modifierEcheanceUseCase;
    private final DeposerLivrableUseCase deposerLivrableUseCase;
    private final RouvrirEtapeUseCase rouvrirEtapeUseCase;
    private final TelechargerPieceCampagneUseCase telechargerPieceCampagneUseCase;

    @Operation(summary = "Lister les campagnes et leur avancement")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping
    public List<CampagneResumeOutput> listerCampagnes() {
        return listerCampagnesUseCase.execute(null);
    }

    @Operation(summary = "Ouvrir la campagne d'un exercice en préparation")
    @PreAuthorize("hasAuthority('PREPARER_BUDGET_CAMPAGNE')")
    @PostMapping
    public CampagneOutput ouvrirCampagne(@Valid @RequestBody OuvrirCampagneRequest request) {
        return ouvrirCampagneUseCase.execute(new OuvrirCampagneInput(request.annee(), request.circulaireReference(),
                request.circulaireRecueLe(), request.orientations()));
    }

    @Operation(summary = "Consulter une campagne et ses 25 étapes")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping("/{annee}")
    public CampagneOutput consulterCampagne(@PathVariable Integer annee) {
        return consulterCampagneUseCase.execute(annee);
    }

    @Operation(summary = "Enregistrer la lettre-circulaire et les orientations")
    @PreAuthorize("hasAuthority('PREPARER_BUDGET_CAMPAGNE')")
    @PutMapping("/{annee}/lettre")
    public CampagneOutput redigerLettre(@PathVariable Integer annee, @Valid @RequestBody RedigerLettreRequest request) {
        return redigerLettreUseCase.execute(new RedigerLettreInput(annee, request.orientations(), request.lettre()));
    }

    @Operation(summary = "Éditer la lettre-circulaire en PDF, signée ou en projet")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping("/{annee}/lettre/document")
    public ResponseEntity<byte[]> editerLettre(@PathVariable Integer annee) {
        return editerLettreUseCase.execute(annee).enReponse();
    }

    @Operation(summary = "Présenter la lettre-circulaire à la signature du Directeur Général")
    @PreAuthorize("hasAuthority('PREPARER_BUDGET_CAMPAGNE')")
    @PostMapping("/{annee}/lettre/soumettre")
    public CampagneOutput soumettreLettre(@PathVariable Integer annee) {
        return soumettreLettreUseCase.execute(annee);
    }

    /** Archive la lettre et prévient les chefs de programme et les chefs d'unité. */
    @Operation(summary = "Signer et diffuser la lettre-circulaire")
    @PreAuthorize("hasAuthority('SIGNER_BUDGET_CAMPAGNE')")
    @PostMapping("/{annee}/lettre/signer")
    public CampagneOutput signerLettre(@PathVariable Integer annee) {
        return signerLettreUseCase.execute(annee);
    }

    @Operation(summary = "Rendre la lettre-circulaire à la DPD, avec un motif")
    @PreAuthorize("hasAuthority('SIGNER_BUDGET_CAMPAGNE')")
    @PostMapping("/{annee}/lettre/refuser")
    public CampagneOutput refuserLettre(@PathVariable Integer annee, @Valid @RequestBody MotifCampagneRequest request) {
        return refuserLettreUseCase.execute(new MotifCampagneInput(annee, request.motif()));
    }

    /** Les échéances suivantes se décalent en gardant leur délai. */
    @Operation(summary = "Déplacer l'échéance d'une étape")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @PutMapping("/{annee}/etapes/{numero}/echeance")
    public CampagneOutput modifierEcheance(@PathVariable Integer annee, @PathVariable int numero,
                                           @Valid @RequestBody ModifierEcheanceRequest request) {
        return modifierEcheanceUseCase.execute(new ModifierEcheanceInput(annee, numero, request.echeance()));
    }

    @Operation(summary = "Déposer le livrable d'une étape, ou dire ce qui a été fait")
    @PreAuthorize("hasAuthority('PREPARER_BUDGET_CAMPAGNE')")
    @PostMapping(path = "/{annee}/etapes/{numero}/livrable", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CampagneOutput deposerLivrable(@PathVariable Integer annee, @PathVariable int numero,
                                          @RequestParam(required = false) @Size(max = 2000) String observation,
                                          @RequestPart(value = "document", required = false) MultipartFile document) {
        return deposerLivrableUseCase.execute(new DeposerLivrableInput(annee, numero, observation, document));
    }

    @Operation(summary = "Rouvrir une étape marquée faite par erreur")
    @PreAuthorize("hasAuthority('PREPARER_BUDGET_CAMPAGNE')")
    @PostMapping("/{annee}/etapes/{numero}/rouvrir")
    public CampagneOutput rouvrirEtape(@PathVariable Integer annee, @PathVariable int numero) {
        return rouvrirEtapeUseCase.execute(new EtapeInput(annee, numero));
    }

    @Operation(summary = "Télécharger une pièce de la campagne")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping("/{annee}/pieces/{pieceId}")
    public ResponseEntity<byte[]> telechargerPiece(@PathVariable Integer annee, @PathVariable UUID pieceId) {
        return telechargerPieceCampagneUseCase.execute(new PieceCampagneInput(annee, pieceId)).enReponse();
    }
}

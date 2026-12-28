package com.sodepa.erp.budgetaire.campagne.presentation.rest;

import com.sodepa.erp.budgetaire.campagne.application.inputs.ConvoquerReunionInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.MotifCampagneInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.PreparerGroupeInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.SignerGroupeInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.TenirReunionInput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.GroupeTravailOutput;
import com.sodepa.erp.budgetaire.campagne.application.usecase.ConsulterGroupeTravailUseCase;
import com.sodepa.erp.budgetaire.campagne.application.usecase.ConvoquerReunionUseCase;
import com.sodepa.erp.budgetaire.campagne.application.usecase.EditerDecisionGroupeUseCase;
import com.sodepa.erp.budgetaire.campagne.application.usecase.PreparerGroupeTravailUseCase;
import com.sodepa.erp.budgetaire.campagne.application.usecase.RefuserGroupeTravailUseCase;
import com.sodepa.erp.budgetaire.campagne.application.usecase.SignerGroupeTravailUseCase;
import com.sodepa.erp.budgetaire.campagne.application.usecase.SoumettreGroupeTravailUseCase;
import com.sodepa.erp.budgetaire.campagne.application.usecase.TenirReunionUseCase;
import com.sodepa.erp.budgetaire.campagne.presentation.requests.ConvoquerReunionRequest;
import com.sodepa.erp.budgetaire.campagne.presentation.requests.MotifCampagneRequest;
import com.sodepa.erp.budgetaire.campagne.presentation.requests.PreparerGroupeRequest;
import com.sodepa.erp.budgetaire.campagne.presentation.requests.SignerGroupeRequest;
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

/** Groupe de travail de la campagne : décision et réunions (US-BUD-503). */
@RestController
@RequestMapping("/api/budget/campagnes/{annee}/groupe")
@RequiredArgsConstructor
@Tag(name = "Budget — groupe de travail", description = "Décision, membres et réunions du groupe de travail")
public class GroupeTravailRestController {

    private final ConsulterGroupeTravailUseCase consulterGroupeTravailUseCase;
    private final PreparerGroupeTravailUseCase preparerGroupeTravailUseCase;
    private final SoumettreGroupeTravailUseCase soumettreGroupeTravailUseCase;
    private final SignerGroupeTravailUseCase signerGroupeTravailUseCase;
    private final RefuserGroupeTravailUseCase refuserGroupeTravailUseCase;
    private final EditerDecisionGroupeUseCase editerDecisionGroupeUseCase;
    private final ConvoquerReunionUseCase convoquerReunionUseCase;
    private final TenirReunionUseCase tenirReunionUseCase;

    @Operation(summary = "Consulter le groupe de travail et ses réunions")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping
    public GroupeTravailOutput consulterGroupe(@PathVariable Integer annee) {
        return consulterGroupeTravailUseCase.execute(annee);
    }

    @Operation(summary = "Composer le groupe de travail")
    @PreAuthorize("hasAuthority('PREPARER_BUDGET_CAMPAGNE')")
    @PutMapping
    public GroupeTravailOutput preparerGroupe(@PathVariable Integer annee,
                                              @Valid @RequestBody PreparerGroupeRequest request) {
        return preparerGroupeTravailUseCase.execute(new PreparerGroupeInput(annee, request.membres()));
    }

    @Operation(summary = "Présenter la décision à la signature du Directeur Général")
    @PreAuthorize("hasAuthority('PREPARER_BUDGET_CAMPAGNE')")
    @PostMapping("/soumettre")
    public GroupeTravailOutput soumettreGroupe(@PathVariable Integer annee) {
        return soumettreGroupeTravailUseCase.execute(annee);
    }

    /** Chaque membre reçoit l'accès à la campagne, au titre de la décision. */
    @Operation(summary = "Signer la décision qui crée le groupe de travail")
    @PreAuthorize("hasAuthority('SIGNER_BUDGET_CAMPAGNE')")
    @PostMapping("/signer")
    public GroupeTravailOutput signerGroupe(@PathVariable Integer annee,
                                            @Valid @RequestBody SignerGroupeRequest request) {
        return signerGroupeTravailUseCase.execute(new SignerGroupeInput(annee, request.reference()));
    }

    @Operation(summary = "Rendre la décision à la DPD, avec un motif")
    @PreAuthorize("hasAuthority('SIGNER_BUDGET_CAMPAGNE')")
    @PostMapping("/refuser")
    public GroupeTravailOutput refuserGroupe(@PathVariable Integer annee,
                                             @Valid @RequestBody MotifCampagneRequest request) {
        return refuserGroupeTravailUseCase.execute(new MotifCampagneInput(annee, request.motif()));
    }

    @Operation(summary = "Éditer la décision en PDF, signée ou en projet")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @GetMapping("/document")
    public ResponseEntity<byte[]> editerDecision(@PathVariable Integer annee) {
        return editerDecisionGroupeUseCase.execute(annee).enReponse();
    }

    /** Ouvert au bureau du groupe, d'où la seule habilitation de lecture : l'adaptateur contrôle le rôle. */
    @Operation(summary = "Convoquer une réunion du groupe de travail")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @PostMapping("/reunions")
    public GroupeTravailOutput convoquerReunion(@PathVariable Integer annee,
                                                @Valid @RequestBody ConvoquerReunionRequest request) {
        return convoquerReunionUseCase.execute(new ConvoquerReunionInput(annee, request.type(), request.objet(),
                request.prevueLe(), request.lieu(), request.ordreDuJour()));
    }

    @Operation(summary = "Enregistrer les présences, le compte rendu et les pièces d'une réunion")
    @PreAuthorize("hasAuthority('GET_BUDGET_CAMPAGNE_INFO')")
    @PostMapping(path = "/reunions/{reunionId}/compte-rendu", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public GroupeTravailOutput tenirReunion(@PathVariable Integer annee, @PathVariable UUID reunionId,
                                            @RequestParam(required = false) List<UUID> presents,
                                            @RequestParam @Size(max = 8000) String compteRendu,
                                            @RequestPart(value = "pieces", required = false)
                                            List<MultipartFile> pieces) {
        return tenirReunionUseCase.execute(new TenirReunionInput(annee, reunionId, presents, compteRendu, pieces));
    }
}

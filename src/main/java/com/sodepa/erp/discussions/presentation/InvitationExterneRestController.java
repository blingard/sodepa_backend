package com.sodepa.erp.discussions.presentation;

import com.sodepa.erp.discussions.application.InvitesExternes;
import com.sodepa.erp.discussions.application.VuesDiscussions.Entree;
import com.sodepa.erp.discussions.application.VuesDiscussions.Invitation;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * Ce que voit un invité externe, sans compte ni session : le secret de son lien
 * tient lieu de preuve. Il voyage dans le corps, jamais dans l'adresse, que les
 * serveurs gardent dans leurs journaux.
 */
@RestController
@RequestMapping("/api/v1/visio/invitation")
@RequiredArgsConstructor
@Tag(name = "Discussions")
public class InvitationExterneRestController {

    private final InvitesExternes externes;

    public record Lien(String jeton) {
    }

    @PostMapping("/consultation")
    @Operation(summary = "Où en est mon invitation")
    public Invitation consulter(@RequestBody Lien lien) {
        return externes.consulter(lien.jeton());
    }

    @PostMapping("/demande")
    @Operation(summary = "Demander à entrer dans la réunion")
    public Invitation demander(@RequestBody Lien lien) {
        return externes.demander(lien.jeton());
    }

    @PostMapping("/entree")
    @Operation(summary = "De quoi entrer dans la salle, une fois admis par l'organisateur")
    public Entree entrer(@RequestBody Lien lien) {
        return externes.entrer(lien.jeton());
    }
}

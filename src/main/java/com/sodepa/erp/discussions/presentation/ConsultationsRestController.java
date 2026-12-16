package com.sodepa.erp.discussions.presentation;

import com.sodepa.erp.discussions.application.ConsultationsSurMotif;
import com.sodepa.erp.discussions.application.VuesDiscussions.Consultation;
import com.sodepa.erp.discussions.application.VuesDiscussions.DiscussionConsultable;
import com.sodepa.erp.discussions.application.VuesDiscussions.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** Ouvrir une discussion sans y participer, sur motif enregistré. */
@RestController
@RequestMapping("/api/v1/discussions/consultations")
@RequiredArgsConstructor
@Tag(name = "Discussions — consultation sur motif")
public class ConsultationsRestController {

    private final ConsultationsSurMotif consultations;

    public record Demande(UUID discussionId, String motif) {
    }

    @GetMapping
    @PreAuthorize("hasAuthority('DISCUSSIONS_CONSULTER')")
    @Operation(summary = "Le journal des consultations : qui, quand, pourquoi")
    public List<Consultation> journal() {
        return consultations.journal();
    }

    @GetMapping("/discussions")
    @PreAuthorize("hasAuthority('DISCUSSIONS_CONSULTER')")
    @Operation(summary = "Les discussions d'une personne, sans leur contenu")
    public List<DiscussionConsultable> discussionsDe(@RequestParam UUID utilisateurId) {
        return consultations.discussionsDe(utilisateurId);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('DISCUSSIONS_CONSULTER')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Ouvrir une discussion pour une heure, en donnant un motif")
    public Consultation ouvrir(@RequestBody Demande demande) {
        return consultations.ouvrir(demande.discussionId(), demande.motif());
    }

    @GetMapping("/{id}/messages")
    @PreAuthorize("hasAuthority('DISCUSSIONS_CONSULTER')")
    @Operation(summary = "Les messages de la discussion que je consulte")
    public Page messages(@PathVariable UUID id, @RequestParam(required = false) Long avant,
                         @RequestParam(defaultValue = "50") int taille) {
        return consultations.messages(id, avant, taille);
    }

    @GetMapping("/{id}/fichiers/{fichier}")
    @PreAuthorize("hasAuthority('DISCUSSIONS_CONSULTER')")
    @Operation(summary = "Télécharger un fichier de la discussion que je consulte")
    public ResponseEntity<Resource> fichier(@PathVariable UUID id, @PathVariable UUID fichier) {
        return TelechargementFichier.de(consultations.fichier(id, fichier));
    }
}

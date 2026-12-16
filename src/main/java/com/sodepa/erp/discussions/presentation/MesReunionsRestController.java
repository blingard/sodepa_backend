package com.sodepa.erp.discussions.presentation;

import com.sodepa.erp.discussions.application.MesReunions;
import com.sodepa.erp.discussions.application.MesReunions.Demande;
import com.sodepa.erp.discussions.application.VuesDiscussions.Reunion;
import com.sodepa.erp.discussions.infrastructure.ParticipantEntity.Reponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Les réunions planifiées de la personne connectée. Comme ses discussions,
 * elles s'ouvrent sans permission : le service vérifie qu'elle y est invitée,
 * et qu'elle organise celle qu'elle modifie. On y entre par l'appel de la
 * discussion du même identifiant.
 */
@RestController
@RequestMapping("/api/v1/discussions/reunions")
@RequiredArgsConstructor
@Tag(name = "Discussions")
public class MesReunionsRestController {

    private final MesReunions reunions;

    public record Annulation(String motif) {
    }

    public record MaReponse(Reponse reponse) {
    }

    public record Decision(boolean admis) {
    }

    @GetMapping
    @Operation(summary = "Mes réunions qui touchent une période, annulées comprises")
    public List<Reunion> lister(@RequestParam Instant du, @RequestParam Instant au) {
        return reunions.lister(du, au);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Planifier une réunion, que j'organise")
    public Reunion planifier(@RequestBody Demande demande) {
        return reunions.planifier(demande);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Modifier une réunion que j'organise ; déplacée, elle redemande une réponse à chacun")
    public Reunion modifier(@PathVariable UUID id, @RequestBody Demande demande) {
        return reunions.modifier(id, demande);
    }

    @PostMapping("/{id}/annulation")
    @Operation(summary = "Annuler une réunion que j'organise")
    public Reunion annuler(@PathVariable UUID id, @RequestBody Annulation demande) {
        return reunions.annuler(id, demande.motif());
    }

    @PutMapping("/{id}/reponse")
    @Operation(summary = "Accepter ou refuser une invitation")
    public Reunion repondre(@PathVariable UUID id, @RequestBody MaReponse demande) {
        return reunions.repondre(id, demande.reponse());
    }

    @PutMapping("/{id}/externes/{externe}/decision")
    @Operation(summary = "Faire entrer un invité externe dans une réunion que j'organise, ou le refuser")
    public Reunion decider(@PathVariable UUID id, @PathVariable UUID externe, @RequestBody Decision demande) {
        return reunions.decider(id, externe, demande.admis());
    }
}

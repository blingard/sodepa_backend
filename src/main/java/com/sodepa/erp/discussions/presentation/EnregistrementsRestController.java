package com.sodepa.erp.discussions.presentation;

import com.sodepa.erp.discussions.application.ArchivesReunions.Fichier;
import com.sodepa.erp.discussions.application.Enregistrements;
import com.sodepa.erp.discussions.application.VuesDiscussions.Enregistrement;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

/**
 * L'enregistrement des réunions. Comme elles, sans permission : le service
 * vérifie que la personne y est invitée, qu'elle l'organise pour l'enregistrer,
 * et la GED vérifie ses droits sur chaque fichier.
 */
@RestController
@RequestMapping("/api/v1/discussions/reunions/{id}/enregistrements")
@RequiredArgsConstructor
@Tag(name = "Discussions")
public class EnregistrementsRestController {

    private final Enregistrements enregistrements;

    public record Acces(String jeton) {
    }

    @GetMapping
    @Operation(summary = "Les enregistrements d'une réunion où je suis invité")
    public List<Enregistrement> lister(@PathVariable UUID id) {
        return enregistrements.lister(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Enregistrer la réunion ouverte que j'organise ; les participants en sont avertis")
    public Enregistrement demarrer(@PathVariable UUID id) {
        return enregistrements.demarrer(id);
    }

    @PostMapping("/arret")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Arrêter l'enregistrement en cours ; la réunion continue")
    public void arreter(@PathVariable UUID id) {
        enregistrements.arreter(id);
    }

    @PostMapping("/{enregistrement}/lecture")
    @Operation(summary = "De quoi lire la vidéo pendant quelques heures")
    public Acces lireVideo(@PathVariable UUID id, @PathVariable UUID enregistrement) {
        return new Acces(enregistrements.lireVideo(id, enregistrement));
    }

    @GetMapping("/{enregistrement}/retranscription/telecharger")
    @Operation(summary = "Télécharger la retranscription, dans sa dernière version")
    public ResponseEntity<Resource> lireTexte(@PathVariable UUID id, @PathVariable UUID enregistrement) {
        Fichier fichier = enregistrements.lireTexte(id, enregistrement);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(fichier.mime()))
                .contentLength(fichier.taille())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(fichier.nom(), StandardCharsets.UTF_8).build().toString())
                .body(new InputStreamResource(fichier.morceaux().lire(0, fichier.taille())));
    }

    @PostMapping("/{enregistrement}/retranscription")
    @Operation(summary = "Recommencer une retranscription qui a échoué, pour une réunion que j'organise")
    public Enregistrement retranscrire(@PathVariable UUID id, @PathVariable UUID enregistrement) {
        return enregistrements.retranscrire(id, enregistrement);
    }
}

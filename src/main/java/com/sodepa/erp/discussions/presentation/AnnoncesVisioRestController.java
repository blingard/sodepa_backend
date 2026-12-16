package com.sodepa.erp.discussions.presentation;

import com.sodepa.erp.discussions.application.MesAppels;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * Les annonces du serveur vidéo : arrivées, départs, fin d'un appel. Ouvert
 * sans session, car c'est un serveur qui appelle ; chaque annonce porte une
 * signature, faite avec le secret partagé, que le service exige.
 */
@RestController
@RequestMapping("/api/v1/visio/annonces")
@RequiredArgsConstructor
@Tag(name = "Discussions")
public class AnnoncesVisioRestController {

    private final MesAppels appels;

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Annonce signée du serveur vidéo")
    public void annonce(@RequestBody byte[] corps,
                        @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String signature) {
        appels.annonce(corps, signature);
    }
}

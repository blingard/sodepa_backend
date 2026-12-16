package com.sodepa.erp.discussions.presentation;

import com.sodepa.erp.discussions.application.ArchivesReunions;
import com.sodepa.erp.discussions.application.ArchivesReunions.Fichier;
import com.sodepa.erp.discussions.application.JetonsLecture;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRange;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Les morceaux d'une vidéo, pour le lecteur du navigateur. Il ne sait pas
 * présenter la session : il présente un jeton de quelques heures, obtenu avec
 * elle et limité à une vidéo.
 */
@RestController
@RequestMapping("/api/v1/visio/enregistrements")
@RequiredArgsConstructor
@Tag(name = "Discussions")
public class LectureEnregistrementRestController {

    /** Le lecteur redemande la suite : un envoi court libère la connexion s'il change de passage. */
    static final long MORCEAU = 4L * 1024 * 1024;

    private final JetonsLecture jetons;
    private final ArchivesReunions archives;

    @GetMapping("/telecharger")
    @Operation(summary = "Un morceau de vidéo, contre un jeton de lecture")
    public ResponseEntity<Resource> lire(@RequestParam String jeton,
                                         @RequestHeader(name = HttpHeaders.RANGE, required = false) String plage) {
        Fichier fichier = jetons.lire(jeton).flatMap(archives::relire).orElseThrow(
                () -> new RessourceIntrouvableException("Cette vidéo n'est plus accessible. Rouvrez-la."));
        long taille = fichier.taille();
        long debut = 0;
        long fin = taille - 1;
        if (plage != null) {
            try {
                List<HttpRange> demandees = HttpRange.parseRanges(plage);
                debut = demandees.getFirst().getRangeStart(taille);
                fin = demandees.getFirst().getRangeEnd(taille);
            } catch (IllegalArgumentException | java.util.NoSuchElementException e) {
                debut = taille;
            }
            if (debut >= taille) {
                return ResponseEntity.status(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                        .header(HttpHeaders.CONTENT_RANGE, "bytes */" + taille).build();
            }
            fin = Math.min(fin, debut + MORCEAU - 1);
        }
        ResponseEntity.BodyBuilder reponse = ResponseEntity.status(plage == null ? HttpStatus.OK
                        : HttpStatus.PARTIAL_CONTENT)
                .contentType(MediaType.parseMediaType(fichier.mime())).contentLength(fin - debut + 1)
                .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                .header("X-Content-Type-Options", "nosniff")
                // L'adresse porte le jeton : qu'elle ne parte pas vers un autre site.
                .header("Referrer-Policy", "no-referrer")
                .cacheControl(CacheControl.noStore());
        if (plage != null) {
            reponse.header(HttpHeaders.CONTENT_RANGE, "bytes " + debut + "-" + fin + "/" + taille);
        }
        return reponse.body(new InputStreamResource(fichier.morceaux().lire(debut, fin - debut + 1)));
    }
}

package com.sodepa.erp.tempsreel.presentation;

import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.tempsreel.application.FluxOuverts;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Le flux d'événements du compte connecté : le serveur y annonce ce qui a
 * changé, l'écran relit par les routes habituelles.
 */
@RestController
@RequestMapping("/api/v1/temps-reel")
@RequiredArgsConstructor
@Tag(name = "Temps réel", description = "Signaux de changement pour les écrans ouverts")
public class TempsReelRestController {

    private static final Duration DUREE_MAX = Duration.ofMinutes(30);

    private final FluxOuverts flux;
    private final UtilsService utilsService;
    private final JwtDecoder jetons;

    @GetMapping(value = "/flux", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Suivre en direct ce qui change pour moi (notifications, tâches, droits, mails)")
    public ResponseEntity<SseEmitter> flux() {
        var moi = utilsService.getCurrentUserData();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore().noTransform())
                // Un relais nginx qui mettrait la réponse en tampon retiendrait les signaux.
                .header("X-Accel-Buffering", "no")
                .body(flux.ouvrir(UUID.fromString(moi.userId()), duree(jetons.decode(moi.jwtToken()).getExpiresAt())));
    }

    /** Le flux ne survit pas au jeton qui l'a ouvert. */
    static Duration duree(Instant echeance) {
        if (echeance == null) {
            return DUREE_MAX;
        }
        Duration reste = Duration.between(Instant.now(), echeance);
        return reste.compareTo(DUREE_MAX) > 0 ? DUREE_MAX : reste;
    }
}

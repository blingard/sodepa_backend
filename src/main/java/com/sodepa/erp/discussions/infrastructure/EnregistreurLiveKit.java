package com.sodepa.erp.discussions.infrastructure;

import com.fasterxml.jackson.databind.JsonNode;
import com.sodepa.erp.discussions.application.Enregistreur;
import com.sodepa.erp.share.erreurs.ServiceIndisponibleException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * L'enregistreur de LiveKit (service « egress »), commandé par le serveur vidéo.
 * Il choisit lui-même où déposer : son espace et ses accès sont dans sa
 * configuration, l'ERP ne lui donne que le nom du fichier.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EnregistreurLiveKit implements Enregistreur {

    private static final Map<String, Object> DROITS = Map.of("roomRecord", true);

    /** Une heure pèse environ 500 Mo. Quinze images par seconde suffisent à des visages et à un écran partagé. */
    private static final Map<String, Object> QUALITE = Map.of("width", 1280, "height", 720, "framerate", 15,
            "video_codec", "H264_MAIN", "video_bitrate", 1000, "audio_codec", "AAC", "audio_bitrate", 96);

    private final VisioLiveKit serveur;

    @Override
    public String filmer(UUID salle, String cle) {
        return lancer("StartRoomCompositeEgress", Map.of("room_name", salle.toString(), "layout", "grid",
                "advanced", QUALITE, "file_outputs", List.of(Map.of("file_type", "MP4", "filepath", cle,
                        "disable_manifest", true))));
    }

    @Override
    public String garderLeSon(UUID salle, String piste, String cle) {
        return lancer("StartTrackEgress", Map.of("room_name", salle.toString(), "track_id", piste,
                "file", Map.of("filepath", cle, "disable_manifest", true)));
    }

    private String lancer(String commande, Map<String, Object> corps) {
        try {
            return champ(serveur.commander("Egress", commande, DROITS, corps), "egress_id", "egressId").asText();
        } catch (ServiceIndisponibleException e) {
            throw new ServiceIndisponibleException("ENREGISTREMENT_INDISPONIBLE",
                    "L'enregistrement est indisponible : une autre réunion est peut-être en cours d'enregistrement."
                            + " Réessayez plus tard.");
        }
    }

    @Override
    public void arreter(String capture) {
        try {
            serveur.commander("Egress", "StopEgress", DROITS, Map.of("egress_id", capture));
        } catch (ServiceIndisponibleException e) {
            log.info("Enregistreur : la capture {} est déjà finie.", capture);
        }
    }

    @Override
    public List<Micro> micros(UUID salle) {
        JsonNode reponse = serveur.commander("RoomService", "ListParticipants",
                Map.of("roomAdmin", true, "room", salle.toString()), Map.of("room", salle.toString()));
        List<Micro> micros = new ArrayList<>();
        reponse.path("participants").forEach(p -> p.path("tracks").forEach(t -> {
            if ("MICROPHONE".equals(t.path("source").asText())) {
                micros.add(new Micro(t.path("sid").asText(), p.path("name").asText()));
            }
        }));
        return micros;
    }

    @Override
    public Map<String, Capture> captures(UUID salle) {
        JsonNode reponse = serveur.commander("Egress", "ListEgress", DROITS, Map.of("room_name", salle.toString()));
        Map<String, Capture> captures = new HashMap<>();
        reponse.path("items").forEach(c -> captures.put(champ(c, "egress_id", "egressId").asText(), lire(c)));
        return captures;
    }

    private static Capture lire(JsonNode capture) {
        JsonNode fichier = champ(capture, "file_results", "fileResults").path(0);
        long debut = champ(fichier, "started_at", "startedAt").asLong();
        Avancement avancement = switch (capture.path("status").asText()) {
            case "EGRESS_COMPLETE", "EGRESS_LIMIT_REACHED" -> Avancement.FINIE;
            case "EGRESS_FAILED", "EGRESS_ABORTED" -> {
                log.warn("Enregistreur : capture ratée ({}).", capture.path("error").asText());
                yield Avancement.RATEE;
            }
            default -> Avancement.EN_COURS;
        };
        // LiveKit compte en nanosecondes.
        return new Capture(avancement, debut == 0 ? null : Instant.ofEpochSecond(0, debut),
                Duration.ofNanos(fichier.path("duration").asLong()));
    }

    /** Selon la version du serveur, un champ porte l'un ou l'autre nom. */
    private static JsonNode champ(JsonNode objet, String nom, String autre) {
        return objet.has(nom) ? objet.path(nom) : objet.path(autre);
    }
}

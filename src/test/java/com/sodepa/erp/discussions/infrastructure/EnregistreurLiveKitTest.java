package com.sodepa.erp.discussions.infrastructure;

import com.sodepa.erp.discussions.application.Enregistreur.Avancement;
import com.sodepa.erp.discussions.application.Enregistreur.Capture;
import com.sodepa.erp.discussions.application.Enregistreur.Micro;
import com.sodepa.erp.discussions.application.Transcripteur.Phrase;
import com.sodepa.erp.discussions.config.TranscriptionProperties;
import com.sodepa.erp.discussions.config.VisioProperties;
import com.sodepa.erp.share.erreurs.ServiceIndisponibleException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Ce que l'ERP demande à l'enregistreur et au service de retranscription, et ce qu'il comprend de leurs réponses. */
class EnregistreurLiveKitTest {

    private final RestClient.Builder http = RestClient.builder();
    private final MockRestServiceServer serveur = MockRestServiceServer.bindTo(http).build();
    private final EnregistreurLiveKit enregistreur = new EnregistreurLiveKit(new VisioLiveKit(proprietes(), http));
    private final UUID salle = UUID.randomUUID();

    private static VisioProperties proprietes() {
        VisioProperties p = new VisioProperties();
        p.setUrl("http://visio:7880");
        p.setUrlPublique("wss://visio.sodepa.cm");
        p.setCleApi("sodepa");
        p.setSecret("un-secret-de-test-de-plus-de-32-caracteres");
        return p;
    }

    @Test
    @DisplayName("filmer et garder un son disent où déposer, jamais avec quels accès")
    void lancer() {
        serveur.expect(requestTo("http://visio:7880/twirp/livekit.Egress/StartRoomCompositeEgress"))
                .andExpect(jsonPath("$.room_name").value(salle.toString()))
                .andExpect(jsonPath("$.file_outputs[0].filepath").value("e/video.mp4"))
                .andExpect(jsonPath("$.file_outputs[0].s3").doesNotExist())
                .andRespond(withSuccess("{\"egress_id\":\"EG_1\"}", MediaType.APPLICATION_JSON));
        serveur.expect(requestTo("http://visio:7880/twirp/livekit.Egress/StartTrackEgress"))
                .andExpect(jsonPath("$.track_id").value("TR_1"))
                .andExpect(jsonPath("$.file.filepath").value("e/son.ogg"))
                .andRespond(withSuccess("{\"egressId\":\"EG_2\"}", MediaType.APPLICATION_JSON));

        assertEquals("EG_1", enregistreur.filmer(salle, "e/video.mp4"));
        assertEquals("EG_2", enregistreur.garderLeSon(salle, "TR_1", "e/son.ogg"));
    }

    @Test
    @DisplayName("sans enregistreur libre, l'échec le dit ; arrêter une capture déjà finie est sans effet")
    void indisponible() {
        serveur.expect(requestTo("http://visio:7880/twirp/livekit.Egress/StartRoomCompositeEgress"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        serveur.expect(requestTo("http://visio:7880/twirp/livekit.Egress/StopEgress"))
                .andRespond(withStatus(HttpStatus.PRECONDITION_FAILED));

        ServiceIndisponibleException e = assertThrows(ServiceIndisponibleException.class,
                () -> enregistreur.filmer(salle, "x"));
        assertTrue(e.getMessage().contains("enregistrement"), e.getMessage());
        assertDoesNotThrow(() -> enregistreur.arreter("EG_1"));
    }

    @Test
    @DisplayName("seuls les micros comptent ; une capture finie donne son instant de départ et sa durée")
    void lire() {
        serveur.expect(requestTo("http://visio:7880/twirp/livekit.RoomService/ListParticipants")).andRespond(withSuccess("""
                {"participants":[{"name":"Anne","tracks":[{"sid":"TR_c","source":"CAMERA"},
                 {"sid":"TR_m","source":"MICROPHONE","muted":true}]},{"name":"Bruno","tracks":[]}]}""",
                MediaType.APPLICATION_JSON));
        serveur.expect(requestTo("http://visio:7880/twirp/livekit.Egress/ListEgress"))
                .andExpect(jsonPath("$.room_name").value(salle.toString())).andRespond(withSuccess("""
                {"items":[
                 {"egress_id":"EG_1","status":"EGRESS_COMPLETE","file_results":[
                   {"started_at":"1765875600500000000","duration":"61000000000"}]},
                 {"egress_id":"EG_2","status":"EGRESS_LIMIT_REACHED","file_results":[{"started_at":"1765875600000000000"}]},
                 {"egress_id":"EG_3","status":"EGRESS_ACTIVE","file_results":[]},
                 {"egress_id":"EG_4","status":"EGRESS_ABORTED","error":"Start signal not received"}]}""",
                MediaType.APPLICATION_JSON));

        assertEquals(List.of(new Micro("TR_m", "Anne")), enregistreur.micros(salle));
        Map<String, Capture> captures = enregistreur.captures(salle);
        assertEquals(new Capture(Avancement.FINIE, Instant.ofEpochMilli(1765875600500L), Duration.ofSeconds(61)),
                captures.get("EG_1"));
        assertEquals(Avancement.FINIE, captures.get("EG_2").avancement());
        assertEquals(new Capture(Avancement.EN_COURS, null, Duration.ZERO), captures.get("EG_3"));
        assertEquals(Avancement.RATEE, captures.get("EG_4").avancement());
    }

    @Test
    @DisplayName("la parole reconnue revient en phrases datées ; une réponse sans phrases est une erreur")
    void transcrire() {
        TranscriptionProperties p = new TranscriptionProperties();
        assertFalse(new TranscripteurWhisper(p).installe());
        p.setUrl("http://parole:8178");
        RestClient.Builder client = RestClient.builder();
        MockRestServiceServer parole = MockRestServiceServer.bindTo(client).build();
        TranscripteurWhisper transcripteur = new TranscripteurWhisper(p, client);
        parole.expect(requestTo("http://parole:8178/inference")).andRespond(withSuccess("""
                {"segments":[{"start":0.5,"end":2.25,"text":" Bonjour à tous."},{"start":3,"end":4,"text":" "}]}""",
                MediaType.APPLICATION_JSON));
        parole.expect(requestTo("http://parole:8178/inference"))
                .andRespond(withSuccess("{\"error\":\"FFmpeg conversion failed.\"}", MediaType.APPLICATION_JSON));

        assertEquals(List.of(new Phrase(500, 2250, "Bonjour à tous.")),
                transcripteur.transcrire(new ByteArrayInputStream(new byte[4])));
        assertThrows(java.io.UncheckedIOException.class,
                () -> transcripteur.transcrire(new ByteArrayInputStream(new byte[4])));
    }
}

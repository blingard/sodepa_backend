package com.sodepa.erp.discussions.infrastructure;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sodepa.erp.discussions.application.Visio.Annonce;
import com.sodepa.erp.discussions.application.Visio.TypeAnnonce;
import com.sodepa.erp.discussions.config.VisioProperties;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ServiceIndisponibleException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Les jetons d'entrée, les commandes et la signature des annonces du serveur vidéo. */
class VisioLiveKitTest {

    private static final String SECRET = "un-secret-de-test-de-plus-de-32-caracteres";

    private final VisioProperties proprietes = proprietes();
    private final RestClient.Builder http = RestClient.builder();
    private final MockRestServiceServer serveur = MockRestServiceServer.bindTo(http).build();
    private final VisioLiveKit visio = new VisioLiveKit(proprietes, http);
    private final UUID salle = UUID.randomUUID();
    private final UUID compte = UUID.randomUUID();

    private static VisioProperties proprietes() {
        VisioProperties p = new VisioProperties();
        p.setUrl("http://visio:7880");
        p.setUrlPublique("wss://visio.sodepa.cm");
        p.setCleApi("sodepa");
        p.setSecret(SECRET);
        return p;
    }

    @Test
    @DisplayName("le jeton n'ouvre qu'une salle, au nom de la personne, pour quelques minutes")
    void jeton() throws Exception {
        SignedJWT jeton = SignedJWT.parse(visio.jeton(salle, compte, "Anne Essai", false));
        assertTrue(jeton.verify(new MACVerifier(SECRET)));
        JWTClaimsSet contenu = jeton.getJWTClaimsSet();
        assertEquals("sodepa", contenu.getIssuer());
        assertEquals(compte.toString(), contenu.getSubject());
        assertEquals("Anne Essai", contenu.getStringClaim("name"));
        assertTrue(contenu.getExpirationTime().before(Date.from(Instant.now().plusSeconds(301))));
        Map<String, Object> droits = contenu.getJSONObjectClaim("video");
        assertEquals(salle.toString(), droits.get("room"));
        assertEquals(true, droits.get("roomJoin"));
        assertNull(droits.get("roomAdmin"));
        assertNull(droits.get("roomCreate"));
        assertEquals(Map.of(), contenu.getJSONObjectClaim("attributes"));
        assertEquals(Map.of("externe", "oui"), SignedJWT.parse(visio.jeton(salle, compte, "Paul", true))
                .getJWTClaimsSet().getJSONObjectClaim("attributes"));
    }

    @Test
    @DisplayName("les personnes présentes se lisent par leur identité")
    void presents() {
        serveur.expect(requestTo("http://visio:7880/twirp/livekit.RoomService/ListParticipants"))
                .andExpect(jsonPath("$.room").value(salle.toString()))
                .andRespond(withSuccess("{\"participants\":[{\"identity\":\"" + compte + "\"}]}",
                        MediaType.APPLICATION_JSON));
        assertEquals(Set.of(compte), visio.presents(salle));
    }

    @Test
    @DisplayName("les salles ouvertes se lisent dans la réponse du serveur ; une panne se dit « indisponible »")
    void salles() {
        serveur.expect(requestTo("http://visio:7880/twirp/livekit.RoomService/ListRooms"))
                .andExpect(jsonPath("$.names[0]").value(salle.toString()))
                .andRespond(withSuccess("{\"rooms\":[{\"name\":\"" + salle + "\"},{\"name\":\"autre\"}]}", MediaType.APPLICATION_JSON));
        assertEquals(Set.of(salle), visio.ouvertes(List.of(salle)));

        serveur.reset();
        serveur.expect(requestTo("http://visio:7880/twirp/livekit.RoomService/CreateRoom"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        assertThrows(ServiceIndisponibleException.class, () -> visio.ouvrirSalle(salle));

        serveur.reset();
        serveur.expect(requestTo("http://visio:7880/twirp/livekit.RoomService/DeleteRoom"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertDoesNotThrow(() -> visio.fermerSalle(salle));
    }

    @Test
    @DisplayName("sans configuration, les appels sont indisponibles et aucune annonce n'est acceptée")
    void sansConfiguration() {
        proprietes.setSecret("");
        assertThrows(ServiceIndisponibleException.class, () -> visio.ouvrirSalle(salle));
        assertThrows(AccesRefuseException.class, () -> visio.lire("{}".getBytes(StandardCharsets.UTF_8), "x"));
    }

    private byte[] corps(String evenement) {
        return ("{\"event\":\"" + evenement + "\",\"room\":{\"name\":\"" + salle + "\"},\"participant\":{\"identity\":\""
                + compte + "\"}}").getBytes(StandardCharsets.UTF_8);
    }

    private static String signature(byte[] corps, String secret, String emetteur, Instant expiration) throws Exception {
        String empreinte = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(corps));
        SignedJWT jeton = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), new JWTClaimsSet.Builder().issuer(emetteur)
                .expirationTime(Date.from(expiration)).claim("sha256", empreinte).build());
        jeton.sign(new MACSigner(secret));
        return jeton.serialize();
    }

    @Test
    @DisplayName("une annonce n'est lue que signée par le serveur, pour ce corps, et à temps")
    void annonces() throws Exception {
        byte[] depart = corps("participant_left");
        Instant bientot = Instant.now().plusSeconds(60);
        assertEquals(new Annonce(TypeAnnonce.DEPART, salle, compte),
                visio.lire(depart, signature(depart, SECRET, "sodepa", bientot)).orElseThrow());
        byte[] autre = corps("track_published");
        assertTrue(visio.lire(autre, signature(autre, SECRET, "sodepa", bientot)).isEmpty());

        assertThrows(AccesRefuseException.class, () -> visio.lire(depart, null));
        assertThrows(AccesRefuseException.class, () -> visio.lire(depart, "n'importe quoi"));
        String duBon = signature(depart, SECRET, "sodepa", bientot);
        assertThrows(AccesRefuseException.class, () -> visio.lire(corps("room_finished"), duBon), "corps changé");
        String fausse = signature(depart, "un-autre-secret-de-plus-de-32-caracteres", "sodepa", bientot);
        assertThrows(AccesRefuseException.class, () -> visio.lire(depart, fausse));
        String perimee = signature(depart, SECRET, "sodepa", Instant.now().minusSeconds(5));
        assertThrows(AccesRefuseException.class, () -> visio.lire(depart, perimee));
        String dAilleurs = signature(depart, SECRET, "autre", bientot);
        assertThrows(AccesRefuseException.class, () -> visio.lire(depart, dAilleurs));
        // Un jeton d'entrée est signé du même secret, mais n'a pas d'empreinte : il ne vaut pas annonce.
        String entree = visio.jeton(salle, compte, "Anne", false);
        assertThrows(AccesRefuseException.class, () -> visio.lire(depart, entree));
    }
}

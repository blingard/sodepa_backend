package com.sodepa.erp.discussions.infrastructure;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sodepa.erp.discussions.application.Visio;
import com.sodepa.erp.discussions.config.VisioProperties;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ServiceIndisponibleException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.ParseException;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Collection;
import java.util.Date;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Serveur vidéo LiveKit, par son API HTTP. Les deux sens se signent avec le
 * secret partagé : les jetons que l'ERP délivre, et les annonces qu'il reçoit.
 */
@Slf4j
@Component
public class VisioLiveKit implements Visio {

    /** Le temps d'entrer : une fois dans la salle, le serveur vidéo renouvelle lui-même le jeton. */
    private static final Duration VALIDITE_ENTREE = Duration.ofMinutes(5);
    private static final Duration VALIDITE_COMMANDE = Duration.ofMinutes(1);
    /** Une salle où personne n'entre, puis une salle que tout le monde a quittée, se ferment après ces secondes. */
    private static final int ATTENTE_PREMIER_S = 60;
    private static final int ATTENTE_RETOUR_S = 10;

    private static final ObjectMapper JSON = new ObjectMapper();

    private final VisioProperties proprietes;
    private final RestClient client;

    @Autowired
    public VisioLiveKit(VisioProperties proprietes) {
        this(proprietes, RestClient.builder().requestFactory(fabrique()));
    }

    VisioLiveKit(VisioProperties proprietes, RestClient.Builder client) {
        this.proprietes = proprietes;
        this.client = client.build();
    }

    private static SimpleClientHttpRequestFactory fabrique() {
        SimpleClientHttpRequestFactory fabrique = new SimpleClientHttpRequestFactory();
        fabrique.setConnectTimeout(Duration.ofSeconds(3));
        // Sur un serveur occupé, l'enregistreur met plusieurs secondes à accepter une réunion.
        fabrique.setReadTimeout(Duration.ofSeconds(15));
        return fabrique;
    }

    @Override
    public void ouvrirSalle(UUID salle) {
        commander("CreateRoom", Map.of("roomCreate", true), Map.of("name", salle.toString(),
                "empty_timeout", ATTENTE_PREMIER_S, "departure_timeout", ATTENTE_RETOUR_S));
    }

    @Override
    public Set<UUID> ouvertes(Collection<UUID> salles) {
        JsonNode reponse = commander("ListRooms", Map.of("roomList", true),
                Map.of("names", salles.stream().map(UUID::toString).toList()));
        Set<UUID> ouvertes = new HashSet<>();
        reponse.path("rooms").forEach(r -> uuid(r.path("name").asText("")).ifPresent(ouvertes::add));
        return ouvertes;
    }

    @Override
    public void fermerSalle(UUID salle) {
        tenter("DeleteRoom", Map.of("roomCreate", true), Map.of("room", salle.toString()));
    }

    @Override
    public void faireSortir(UUID salle, UUID compte) {
        tenter("RemoveParticipant", Map.of("roomAdmin", true, "room", salle.toString()),
                Map.of("room", salle.toString(), "identity", compte.toString()));
    }

    @Override
    public Set<UUID> presents(UUID salle) {
        JsonNode reponse = commander("ListParticipants", Map.of("roomAdmin", true, "room", salle.toString()),
                Map.of("room", salle.toString()));
        Set<UUID> presents = new HashSet<>();
        reponse.path("participants").forEach(p -> uuid(p.path("identity").asText("")).ifPresent(presents::add));
        return presents;
    }

    @Override
    public String jeton(UUID salle, UUID compte, String nom, boolean externe) {
        return signer(new JWTClaimsSet.Builder().subject(compte.toString()).claim("name", nom)
                        .claim("attributes", externe ? Map.of("externe", "oui") : Map.of()),
                Map.of("roomJoin", true, "room", salle.toString(), "canPublish", true, "canSubscribe", true,
                        "canPublishData", false), VALIDITE_ENTREE);
    }

    @Override
    public String adresse() {
        return proprietes.getUrlPublique();
    }

    @Override
    public Optional<Annonce> lire(byte[] corps, String signature) {
        if (!proprietes.configuree() || !signeeParLeServeur(corps, signature)) {
            throw new AccesRefuseException("Annonce du serveur vidéo non signée.");
        }
        JsonNode annonce;
        try {
            annonce = JSON.readTree(corps);
        } catch (IOException e) {
            return Optional.empty();
        }
        String salle = annonce.path("room").path("name").asText("");
        UUID compte = uuid(annonce.path("participant").path("identity").asText("")).orElse(null);
        return switch (annonce.path("event").asText("")) {
            case "participant_joined" -> de(TypeAnnonce.ARRIVEE, salle, compte, compte != null);
            case "participant_left", "participant_connection_aborted" ->
                    de(TypeAnnonce.DEPART, salle, compte, compte != null);
            case "room_finished" -> de(TypeAnnonce.SALLE_FERMEE, salle, null, true);
            case "track_published" -> de(TypeAnnonce.MICRO, salle, null,
                    "MICROPHONE".equals(annonce.path("track").path("source").asText("")));
            case "egress_ended" -> de(TypeAnnonce.CAPTURE,
                    annonce.path("egressInfo").path("roomName").asText(""), null, true);
            default -> Optional.empty();
        };
    }

    private static Optional<Annonce> de(TypeAnnonce type, String salle, UUID compte, boolean utile) {
        return utile ? uuid(salle).map(s -> new Annonce(type, s, compte)) : Optional.empty();
    }

    /** Signée avec le secret partagé, pas encore périmée, et pour ce corps-là. */
    private boolean signeeParLeServeur(byte[] corps, String signature) {
        if (signature == null) {
            return false;
        }
        try {
            SignedJWT jeton = SignedJWT.parse(signature);
            JWTClaimsSet contenu = jeton.getJWTClaimsSet();
            return JWSAlgorithm.HS256.equals(jeton.getHeader().getAlgorithm())
                    && jeton.verify(new MACVerifier(secret()))
                    && proprietes.getCleApi().equals(contenu.getIssuer())
                    && contenu.getExpirationTime() != null && contenu.getExpirationTime().after(new Date())
                    && MessageDigest.isEqual(empreinte(corps), empreinteAnnoncee(contenu));
        } catch (ParseException | JOSEException | IllegalArgumentException e) {
            return false;
        }
    }

    private static byte[] empreinteAnnoncee(JWTClaimsSet contenu) throws ParseException {
        String empreinte = contenu.getStringClaim("sha256");
        return empreinte == null ? new byte[0] : Base64.getDecoder().decode(empreinte);
    }

    private static byte[] empreinte(byte[] corps) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(corps);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private void tenter(String commande, Map<String, Object> droits, Map<String, Object> corps) {
        try {
            commander(commande, droits, corps);
        } catch (ServiceIndisponibleException e) {
            log.info("Serveur vidéo : {} sans effet.", commande);
        }
    }

    private JsonNode commander(String commande, Map<String, Object> droits, Map<String, Object> corps) {
        return commander("RoomService", commande, droits, corps);
    }

    JsonNode commander(String service, String commande, Map<String, Object> droits, Map<String, Object> corps) {
        if (!proprietes.configuree()) {
            throw indisponible();
        }
        try {
            String reponse = client.post().uri(proprietes.getUrl() + "/twirp/livekit." + service + "/" + commande)
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(h -> h.setBearerAuth(signer(new JWTClaimsSet.Builder(), droits, VALIDITE_COMMANDE)))
                    .body(JSON.writeValueAsString(corps)).retrieve().body(String.class);
            return JSON.readTree(reponse == null || reponse.isBlank() ? "{}" : reponse);
        } catch (RestClientException | JsonProcessingException e) {
            log.warn("Serveur vidéo, {} : {}", commande, e.getMessage());
            throw indisponible();
        }
    }

    private static ServiceIndisponibleException indisponible() {
        return new ServiceIndisponibleException("VISIO_INDISPONIBLE",
                "Les appels sont momentanément indisponibles. Réessayez plus tard.");
    }

    private String signer(JWTClaimsSet.Builder contenu, Map<String, Object> droits, Duration validite) {
        Instant maintenant = Instant.now();
        SignedJWT jeton = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), contenu.issuer(proprietes.getCleApi())
                .notBeforeTime(Date.from(maintenant.minusSeconds(10)))
                .expirationTime(Date.from(maintenant.plus(validite))).claim("video", droits).build());
        try {
            jeton.sign(new MACSigner(secret()));
        } catch (JOSEException e) {
            log.error("Serveur vidéo : secret inutilisable ({}).", e.getMessage());
            throw indisponible();
        }
        return jeton.serialize();
    }

    private byte[] secret() {
        return proprietes.getSecret().getBytes(StandardCharsets.UTF_8);
    }

    private static Optional<UUID> uuid(String valeur) {
        try {
            return Optional.of(UUID.fromString(valeur));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}

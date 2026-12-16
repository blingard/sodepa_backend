package com.sodepa.erp.discussions.infrastructure;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.discussions.application.Transcripteur;
import com.sodepa.erp.discussions.config.TranscriptionProperties;
import com.sodepa.erp.share.erreurs.ServiceIndisponibleException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** Whisper, par le serveur HTTP de whisper.cpp. */
@Component
public class TranscripteurWhisper implements Transcripteur {

    /** Sans carte graphique, une longue réunion se transcrit en plusieurs heures. */
    private static final Duration PATIENCE = Duration.ofHours(12);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final TranscriptionProperties proprietes;
    private final RestClient client;

    @Autowired
    public TranscripteurWhisper(TranscriptionProperties proprietes) {
        this(proprietes, RestClient.builder().requestFactory(fabrique()));
    }

    TranscripteurWhisper(TranscriptionProperties proprietes, RestClient.Builder client) {
        this.proprietes = proprietes;
        this.client = client.build();
    }

    private static SimpleClientHttpRequestFactory fabrique() {
        SimpleClientHttpRequestFactory fabrique = new SimpleClientHttpRequestFactory();
        fabrique.setConnectTimeout(Duration.ofSeconds(5));
        fabrique.setReadTimeout(PATIENCE);
        return fabrique;
    }

    @Override
    public boolean installe() {
        return proprietes.getUrl() != null && !proprietes.getUrl().isBlank();
    }

    @Override
    public List<Phrase> transcrire(InputStream son) {
        try {
            Path fichier = Files.createTempFile("reunion-", ".ogg");
            try {
                Files.copy(son, fichier, StandardCopyOption.REPLACE_EXISTING);
                return lire(envoyer(fichier));
            } finally {
                Files.deleteIfExists(fichier);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private String envoyer(Path fichier) {
        if (!installe()) {
            throw indisponible();
        }
        MultiValueMap<String, Object> formulaire = new LinkedMultiValueMap<>();
        formulaire.add("file", new FileSystemResource(fichier));
        formulaire.add("response_format", "verbose_json");
        formulaire.add("language", proprietes.getLangue());
        try {
            return client.post().uri(proprietes.getUrl() + "/inference").contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(formulaire).retrieve().body(String.class);
        } catch (ResourceAccessException e) {
            if (e.getCause() instanceof ConnectException || e.getCause() instanceof UnknownHostException) {
                throw indisponible();
            }
            throw e;
        }
    }

    private static List<Phrase> lire(String reponse) throws IOException {
        JsonNode lu = JSON.readTree(reponse == null ? "{}" : reponse);
        if (!lu.has("segments")) {
            throw new IOException("Réponse inattendue du service de retranscription : " + lu.path("error").asText());
        }
        List<Phrase> phrases = new ArrayList<>();
        lu.path("segments").forEach(s -> phrases.add(new Phrase(Math.round(s.path("start").asDouble() * 1000),
                Math.round(s.path("end").asDouble() * 1000), s.path("text").asText().strip())));
        return phrases.stream().filter(p -> !p.texte().isEmpty()).toList();
    }

    private static ServiceIndisponibleException indisponible() {
        return new ServiceIndisponibleException("RETRANSCRIPTION_INDISPONIBLE",
                "La retranscription est momentanément indisponible.");
    }
}

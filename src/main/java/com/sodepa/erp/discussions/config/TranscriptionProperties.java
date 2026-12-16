package com.sodepa.erp.discussions.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Le service qui met les réunions enregistrées en texte. Sans adresse, elles s'enregistrent sans texte. */
@Component
@ConfigurationProperties(prefix = "sodepa.transcription")
@Getter
@Setter
public class TranscriptionProperties {

    private String url;

    /** Langue parlée, en deux lettres ; {@code auto} la laisse deviner pour chaque personne. */
    private String langue = "fr";
}

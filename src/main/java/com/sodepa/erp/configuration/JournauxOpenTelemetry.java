package com.sodepa.erp.configuration;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.instrumentation.logback.appender.v1_0.OpenTelemetryAppender;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.stereotype.Component;

/**
 * Relie l'appender {@code OTEL} de {@code logback-spring.xml} au SDK
 * OpenTelemetry de l'application : les logs partent alors au collecteur avec
 * l'identifiant de leur trace. Sans export ({@code OBSERVABILITE_EXPORT}
 * absent), ils ne vont nulle part ailleurs que dans la console.
 */
@Component
class JournauxOpenTelemetry implements InitializingBean {

    private final OpenTelemetry openTelemetry;

    JournauxOpenTelemetry(OpenTelemetry openTelemetry) {
        this.openTelemetry = openTelemetry;
    }

    @Override
    public void afterPropertiesSet() {
        OpenTelemetryAppender.install(openTelemetry);
    }
}

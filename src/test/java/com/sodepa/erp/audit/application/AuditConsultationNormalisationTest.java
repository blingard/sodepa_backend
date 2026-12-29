package com.sodepa.erp.audit.application;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AuditConsultationNormalisationTest {

    @Test
    @DisplayName("normaliserActivite renseigne action, method, path, details et username depuis ClickHouse")
    void normaliserActiviteClickHouse() {
        Map<String, Object> raw = Map.of(
                "id", "12345678-1234-1234-1234-1234567890ab",
                "userId", "u-1",
                "username", "denis.koulagna",
                "httpMethod", "POST",
                "uri", "/api/budget/exercices/init_create",
                "responseStatus", "202",
                "remoteIp", "127.0.0.1",
                "durationMs", 42L
        );

        Map<String, Object> norm = AuditConsultationService.normaliserActivite(raw);

        assertThat(norm.get("username")).isEqualTo("denis.koulagna");
        assertThat(norm.get("method")).isEqualTo("POST");
        assertThat(norm.get("path")).isEqualTo("/api/budget/exercices/init_create");
        assertThat(norm.get("action")).isEqualTo("HTTP 202");
        assertThat(String.valueOf(norm.get("details"))).contains("Statut 202").contains("127.0.0.1");
    }

    @Test
    @DisplayName("normaliserTransaction renseigne dateEcriture, refEcriture, codeJournal et compteCode")
    void normaliserTransactionClickHouse() {
        Map<String, Object> raw = Map.of(
                "id", "abcdef12-1234-1234-1234-1234567890ab",
                "date_comptable", "2026-12-28T10:00:00",
                "compte_code", "6011",
                "libelle", "Achat provende",
                "debit", new BigDecimal("150000"),
                "credit", BigDecimal.ZERO
        );

        Map<String, Object> norm = AuditConsultationService.normaliserTransaction(raw);

        assertThat(norm.get("dateEcriture")).isEqualTo("2026-12-28T10:00:00");
        assertThat(norm.get("compteCode")).isEqualTo("6011");
        assertThat(norm.get("refEcriture")).isEqualTo("TX-ABCDEF12");
        assertThat(norm.get("codeJournal")).isEqualTo("—");
    }
}

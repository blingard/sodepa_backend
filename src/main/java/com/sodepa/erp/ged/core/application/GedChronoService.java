package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.infrastructure.entities.GedChronoCompteurEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedTypeDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedChronoCompteurRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Service de validation des masques chronologiques et d'attribution atomique des numéros GED/GEC.
 */
@Service
@RequiredArgsConstructor
public class GedChronoService {

    private static final Pattern SEQ_TOKEN = Pattern.compile("\\{SEQ:0([2-9])d}");
    private static final Pattern ANY_TOKEN = Pattern.compile("\\{[^}]+}");
    private static final Pattern SAFE_LITERAL = Pattern.compile("^[A-Za-z0-9/_-]+$");

    private final GedChronoCompteurRepository compteurRepository;

    public void validatePattern(String pattern) {
        if (pattern == null || pattern.isBlank() || pattern.length() > 120) {
            throw new GedValidationException("Le masque de numérotation chronologique est invalide ou dépasse 120 caractères.");
        }
        String trimmed = pattern.trim();
        Matcher seqMatcher = SEQ_TOKEN.matcher(trimmed);
        if (!seqMatcher.find()) {
            throw new GedValidationException(
                    "Le masque chronologique doit inclure un compteur séquentiel {SEQ:0Nd} (avec N entre 2 et 9).");
        }
        String withoutTokens = ANY_TOKEN.matcher(trimmed).replaceAll("");
        if (!withoutTokens.isEmpty() && !SAFE_LITERAL.matcher(withoutTokens).matches()) {
            throw new GedValidationException("Caractères littéraux non autorisés dans le masque chronologique.");
        }
        Matcher tokenMatcher = ANY_TOKEN.matcher(trimmed);
        while (tokenMatcher.find()) {
            String tok = tokenMatcher.group();
            boolean validToken = "{AAAA}".equals(tok)
                    || "{AA}".equals(tok)
                    || "{MM}".equals(tok)
                    || "{UNITE}".equals(tok)
                    || "{TYPE}".equals(tok)
                    || SEQ_TOKEN.matcher(tok).matches();
            if (!validToken) {
                throw new GedValidationException("Jeton chronologique inconnu : " + tok);
            }
        }
    }

    /**
     * Génère et incrémente atomiquement le prochain numéro chronologique pour {@code (tenant, type, année, unité)}.
     */
    @Transactional
    public String nextChrono(
            String tenantId,
            GedTypeDocumentEntity typeDocument,
            String rawUniteCode,
            LocalDate referenceDate
    ) {
        if (typeDocument == null || typeDocument.getId() == null) {
            throw new GedValidationException("Le type de document est obligatoire pour générer un chrono.");
        }
        validatePattern(typeDocument.getPatternChrono());

        String safeTenant = (tenantId == null || tenantId.isBlank()) ? "default" : tenantId.trim();
        LocalDate date = referenceDate != null ? referenceDate : LocalDate.now();
        int annee = date.getYear();
        String uniteCode = sanitizeCode(rawUniteCode, "GEN");
        String pattern = typeDocument.getPatternChrono().trim();

        // Scope de compteur aligné sur le masque : si {UNITE} n'est pas utilisé, un compteur annuel global au type évite la fragmentation.
        String scopeUnite = pattern.contains("{UNITE}") ? uniteCode : "*";
        String lockKey = (safeTenant + "|" + typeDocument.getId() + "|" + annee + "|" + scopeUnite).intern();

        long nextValue;
        synchronized (lockKey) {
            GedChronoCompteurEntity compteur = compteurRepository
                    .findForUpdate(safeTenant, typeDocument.getId(), annee, scopeUnite)
                    .orElseGet(() -> GedChronoCompteurEntity.builder()
                            .id(UUID.randomUUID())
                            .tenantId(safeTenant)
                            .typeDocument(typeDocument)
                            .annee(annee)
                            .uniteCode(scopeUnite)
                            .dernierNumero(0L)
                            .version(0L)
                            .build());
            nextValue = compteur.getDernierNumero() + 1L;
            compteur.setDernierNumero(nextValue);
            compteurRepository.save(compteur);
        }

        Matcher seqMatcher = SEQ_TOKEN.matcher(pattern);
        if (!seqMatcher.find()) {
            throw new GedValidationException("Jeton {SEQ:0Nd} introuvable.");
        }
        int width = Integer.parseInt(seqMatcher.group(1));
        String formattedSeq = String.format("%0" + width + "d", nextValue);

        String fullYear = String.valueOf(annee);
        String shortYear = fullYear.substring(Math.max(0, fullYear.length() - 2));
        String month = String.format("%02d", date.getMonthValue());
        String typeCode = sanitizeCode(typeDocument.getCode(), "DOC");

        return pattern
                .replace("{AAAA}", fullYear)
                .replace("{AA}", shortYear)
                .replace("{MM}", month)
                .replace("{UNITE}", uniteCode)
                .replace("{TYPE}", typeCode)
                .replace(seqMatcher.group(), formattedSeq);
    }

    private static String sanitizeCode(String raw, String fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String cleaned = raw.trim().toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_-]", "");
        return cleaned.isBlank() ? fallback : cleaned;
    }
}

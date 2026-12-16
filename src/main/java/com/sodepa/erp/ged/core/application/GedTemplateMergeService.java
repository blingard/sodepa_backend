package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.infrastructure.entities.GedTypeDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedTypeDocumentRepository;
import com.sodepa.erp.ged.core.spi.GedBinaryStoragePort;
import com.sodepa.erp.ged.core.domain.GedAccessDeniedException;
import com.sodepa.erp.ged.core.spi.GedDirectoryPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import lombok.RequiredArgsConstructor;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFFooter;
import org.apache.poi.xwpf.usermodel.XWPFHeader;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Moteur sécurisé de fusion de modèles bureautiques Apache POI ({@code .docx} et {@code .xlsx}).
 * <p>
 * Durci contre les zip-bombs ({@link ZipSecureFile}), les runs XML fragmentés sous Word et
 * l'injection de formules CSV/Excel ({@code CWE-1236}).
 * </p>
 */
@Service
@RequiredArgsConstructor
public class GedTemplateMergeService {

    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{\\{([A-Za-z0-9_.-]+)\\}\\}");
    private static final DateTimeFormatter DATE_FR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Set<String> TEMPLATE_EXTENSIONS = Set.of("docx", "xlsx");

    private final GedTypeDocumentRepository typeRepository;
    private final GedMetadataSchemaValidator schemaValidator;
    private final GedChronoService chronoService;
    private final GedDocumentCoreService documentCoreService;
    private final GedBinaryStoragePort storagePort;
    private final GedIdentityPort identityPort;
    private final GedAuditChainService auditChainService;
    private final GedProperties properties;
    private final GedDirectoryPort directoryPort;

    /** Métadonnées numérotées par le serveur quand l'auteur les laisse vides : le chrono du document. */
    private static final Set<String> NUMEROS_AUTOMATIQUES = Set.of("numeroBordereau");

    public record CreateFromTemplateCommand(
            UUID typeDocumentId,
            String typeDocumentCode,
            UUID dossierId,
            String titre,
            String description,
            String posteEmetteurCode,
            String posteSignataireCode,
            ConfidentialityLevel niveauConfidentialite,
            Map<String, Object> metadonnees,
            String typeCibleLien,
            String cibleIdLien,
            String roleLien
    ) {
    }

    @Transactional
    public GedTypeDocumentEntity uploadTypeTemplate(
            UUID typeId,
            String filename,
            InputStream inputStream,
            String clientIp
    ) {
        identityPort.requirePermission("ADMIN_GED_TYPES");
        GedActor actor = identityPort.requireCurrentActor();
        GedTypeDocumentEntity type = typeRepository.findById(typeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Type de document introuvable."));

        GedFileSecurityValidator.ValidatedFilePayload payload = GedFileSecurityValidator.validateAndBuffer(
                filename, inputStream, properties.getStorage().getMaxFileSizeMb());
        if (!TEMPLATE_EXTENSIONS.contains(payload.extension())) {
            throw new GedValidationException("Seuls les modèles bureautiques .docx et .xlsx sont acceptés.");
        }

        validateOoxmlReadable(payload.extension(), payload.contentBytes());

        String objectKey = GedFileSecurityValidator.sanitizeObjectKey(
                "modeles/" + type.getCode() + "/" + UUID.randomUUID() + "_" + payload.sanitizedFilename());
        GedBinaryStoragePort.GedStoredObject stored = storagePort.storeWorkingVersion(
                properties.getStorage().getBucketTravail(),
                objectKey,
                new ByteArrayInputStream(payload.contentBytes()),
                payload.contentBytes().length,
                payload.canonicalMimeType()
        );

        type.setModeleS3Key(stored.objectKey());
        type.setModifieLe(Instant.now());
        GedTypeDocumentEntity saved = typeRepository.save(type);

        auditChainService.record(
                resolveTenant(actor), null, null, "GED_TYPE_TEMPLATE_UPLOADED",
                actor.userId(), actor.username(), firstUnit(actor),
                ConfidentialityLevel.PUBLIC_INTERNE, null, false, true, clientIp,
                Map.of("typeId", saved.getId().toString(), "code", saved.getCode(), "sha256", stored.sha256Hex())
        );
        return saved;
    }

    @Transactional
    public GedDocumentCoreService.DocumentCreationResult createDocumentFromTemplate(
            CreateFromTemplateCommand cmd,
            String clientIp
    ) {
        identityPort.requirePermission("ARCHIVE_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        if (cmd == null || cmd.titre() == null || cmd.titre().isBlank() || cmd.titre().length() > 300) {
            throw new GedValidationException("Le titre du document est obligatoire (max 300 caractères).");
        }

        GedTypeDocumentEntity typeDoc = resolveActiveType(cmd.typeDocumentId(), cmd.typeDocumentCode());
        // Un brouillon : rien n'est obligatoire, mais ce qui est saisi doit avoir le bon format.
        schemaValidator.validateMetadata(typeDoc.getMetadataSchema(), cmd.metadonnees(), false);

        String tenantId = resolveTenant(actor);
        GedIdentityPort.GedPosteEmetteur emetteur = resolvePosteEmetteur(cmd.posteEmetteurCode());
        String uniteEmettrice = emetteur.uniteCode().trim().toUpperCase(Locale.ROOT);
        String signataire = resolveSignataire(cmd.posteSignataireCode(), emetteur);
        LocalDate today = LocalDate.now();
        String chrono = chronoService.nextChrono(tenantId, typeDoc, uniteEmettrice, today);
        Map<String, Object> metadonnees = completerNumeros(typeDoc.getMetadataSchema(), cmd.metadonnees(), chrono);

        Map<String, String> variables = buildMergeVariables(typeDoc, actor, chrono, uniteEmettrice,
                signataire, today, cmd, metadonnees);
        String modeleKey = typeDoc.getModeleS3Key();
        byte[] mergedBytes;
        String ext;

        if (modeleKey != null && !modeleKey.isBlank()) {
            String lowerKey = modeleKey.toLowerCase(Locale.ROOT);
            ext = lowerKey.endsWith(".xlsx") ? "xlsx" : "docx";
            try (InputStream tplStream = storagePort.openStream(properties.getStorage().getBucketTravail(), modeleKey, null)) {
                mergedBytes = "xlsx".equals(ext)
                        ? mergeXlsx(tplStream, variables)
                        : mergeDocx(tplStream, variables);
            } catch (GedValidationException ex) {
                throw ex;
            } catch (Exception ex) {
                throw new IllegalStateException("Impossible de fusionner le modèle bureautique du type " + typeDoc.getCode(), ex);
            }
        } else {
            ext = "docx";
            mergedBytes = generateDefaultSodepaDocx(typeDoc, variables, metadonnees);
        }

        String safeBase = chrono.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (safeBase.length() > 120) {
            safeBase = safeBase.substring(0, 120);
        }
        String outputFilename = safeBase + "." + ext;

        return documentCoreService.creerDocumentAvecChrono(
                new GedDocumentCoreService.CreateDocumentCommand(
                        typeDoc.getId(),
                        typeDoc.getCode(),
                        cmd.dossierId(),
                        cmd.titre().trim(),
                        cmd.description(),
                        uniteEmettrice,
                        cmd.niveauConfidentialite(),
                        metadonnees,
                        cmd.typeCibleLien(),
                        cmd.cibleIdLien(),
                        cmd.roleLien(),
                        "Généré depuis modèle (" + typeDoc.getCode() + ")"
                ),
                chrono,
                typeDoc,
                outputFilename,
                new ByteArrayInputStream(mergedBytes),
                "DOCUMENT_CREATED_FROM_TEMPLATE",
                clientIp
        );
    }

    public byte[] mergeDocx(InputStream templateStream, Map<String, String> variables) throws IOException {
        configureZipBombLimits();
        try (XWPFDocument doc = new XWPFDocument(templateStream);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Map<String, String> normalizedVars = normalizeVariables(variables);

            replaceInParagraphs(doc.getParagraphs(), normalizedVars);
            for (XWPFTable table : doc.getTables()) {
                replaceInTable(table, normalizedVars);
            }
            for (XWPFHeader header : doc.getHeaderList()) {
                replaceInParagraphs(header.getParagraphs(), normalizedVars);
                for (XWPFTable table : header.getTables()) {
                    replaceInTable(table, normalizedVars);
                }
            }
            for (XWPFFooter footer : doc.getFooterList()) {
                replaceInParagraphs(footer.getParagraphs(), normalizedVars);
                for (XWPFTable table : footer.getTables()) {
                    replaceInTable(table, normalizedVars);
                }
            }
            doc.write(out);
            return out.toByteArray();
        }
    }

    public byte[] mergeXlsx(InputStream templateStream, Map<String, String> variables) throws IOException {
        configureZipBombLimits();
        try (XSSFWorkbook workbook = new XSSFWorkbook(templateStream);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Map<String, String> normalizedVars = normalizeVariables(variables);

            for (int s = 0; s < workbook.getNumberOfSheets(); s++) {
                Sheet sheet = workbook.getSheetAt(s);
                for (Row row : sheet) {
                    for (Cell cell : row) {
                        if (cell.getCellType() == CellType.STRING) {
                            String raw = cell.getStringCellValue();
                            if (raw != null && raw.contains("{{")) {
                                String replaced = replacePlaceholders(raw, normalizedVars);
                                cell.setCellValue(neutralizeExcelFormulaInjection(replaced));
                            }
                        }
                    }
                }
            }
            workbook.write(out);
            return out.toByteArray();
        }
    }

    public byte[] generateDefaultSodepaDocx(
            GedTypeDocumentEntity typeDoc,
            Map<String, String> variables,
            Map<String, Object> metadata
    ) {
        try (XWPFDocument doc = new XWPFDocument();
             ByteArrayOutputStream rawOut = new ByteArrayOutputStream()) {
            XWPFParagraph banner = doc.createParagraph();
            XWPFRun bannerRun = banner.createRun();
            bannerRun.setBold(true);
            bannerRun.setFontSize(14);
            bannerRun.setColor("1E3A8A");
            bannerRun.setText("SODEPA — " + typeDoc.getLibelle().toUpperCase(Locale.ROOT));

            XWPFParagraph headerMeta = doc.createParagraph();
            XWPFRun metaRun = headerMeta.createRun();
            metaRun.setFontSize(10);
            metaRun.setText("N° {{CHRONO}}    |    Date : {{DATE_JOUR}}    |    Unité : {{UNITE}}");

            XWPFParagraph subject = doc.createParagraph();
            XWPFRun subjRun = subject.createRun();
            subjRun.setBold(true);
            subjRun.setFontSize(12);
            subjRun.setText("Objet : {{TITRE}}");

            XWPFParagraph body = doc.createParagraph();
            XWPFRun bodyRun = body.createRun();
            bodyRun.setFontSize(11);
            bodyRun.setText("{{DESCRIPTION}}");

            if (metadata != null && !metadata.isEmpty()) {
                XWPFTable table = doc.createTable(metadata.size(), 2);
                int idx = 0;
                for (String key : metadata.keySet()) {
                    XWPFTableRow row = table.getRow(idx++);
                    row.getCell(0).setText(key);
                    row.getCell(1).setText("{{" + key + "}}");
                }
            }

            XWPFParagraph sig = doc.createParagraph();
            XWPFRun sigRun = sig.createRun();
            sigRun.setItalic(true);
            sigRun.setText("Signataire : {{SIGNATAIRE}}");

            doc.write(rawOut);
            return mergeDocx(new ByteArrayInputStream(rawOut.toByteArray()), variables);
        } catch (IOException ex) {
            throw new IllegalStateException("Impossible de générer le document Word SODEPA par défaut.", ex);
        }
    }

    static String neutralizeExcelFormulaInjection(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        char first = value.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
            return "'" + value;
        }
        return value;
    }

    private static void replaceInTable(XWPFTable table, Map<String, String> variables) {
        for (XWPFTableRow row : table.getRows()) {
            for (XWPFTableCell cell : row.getTableCells()) {
                replaceInParagraphs(cell.getParagraphs(), variables);
                for (XWPFTable nested : cell.getTables()) {
                    replaceInTable(nested, variables);
                }
            }
        }
    }

    private static void replaceInParagraphs(List<XWPFParagraph> paragraphs, Map<String, String> variables) {
        if (paragraphs == null) {
            return;
        }
        for (XWPFParagraph paragraph : paragraphs) {
            List<XWPFRun> runs = paragraph.getRuns();
            if (runs == null || runs.isEmpty()) {
                continue;
            }
            StringBuilder combined = new StringBuilder();
            for (XWPFRun run : runs) {
                String txt = run.text();
                if (txt != null) {
                    combined.append(txt);
                }
            }
            String fullText = combined.toString();
            if (!fullText.contains("{{")) {
                continue;
            }

            String replaced = replacePlaceholders(fullText, variables);
            XWPFRun first = runs.get(0);
            for (int t = first.getCTR().sizeOfTArray() - 1; t >= 1; t--) {
                first.getCTR().removeT(t);
            }
            first.setText(replaced, 0);

            for (int i = 1; i < runs.size(); i++) {
                XWPFRun r = runs.get(i);
                for (int t = r.getCTR().sizeOfTArray() - 1; t >= 0; t--) {
                    r.getCTR().removeT(t);
                }
            }
        }
    }

    private static String replacePlaceholders(String input, Map<String, String> variables) {
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(input);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            String replacement = variables.get(key);
            if (replacement == null) {
                replacement = variables.get(key.toUpperCase(Locale.ROOT));
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement != null ? replacement : ""));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static Map<String, String> buildMergeVariables(
            GedTypeDocumentEntity typeDoc,
            GedActor actor,
            String chrono,
            String uniteEmettrice,
            String signataire,
            LocalDate today,
            CreateFromTemplateCommand cmd,
            Map<String, Object> metadonnees
    ) {
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("CHRONO", chrono);
        vars.put("DATE_JOUR", DATE_FR.format(today));
        vars.put("ANNEE", String.valueOf(today.getYear()));
        vars.put("TITRE", sanitizeTextValue(cmd.titre()));
        vars.put("OBJET", sanitizeTextValue(cmd.titre()));
        vars.put("DESCRIPTION", sanitizeTextValue(cmd.description()));
        vars.put("UNITE", sanitizeTextValue(uniteEmettrice));
        vars.put("UNITE_EMETTRICE", sanitizeTextValue(uniteEmettrice));
        vars.put("SIGNATAIRE", sanitizeTextValue(signataire));
        vars.put("AUTEUR", sanitizeTextValue(actor.displayName() != null && !actor.displayName().isBlank()
                ? actor.displayName() : actor.username()));
        vars.put("TYPE_CODE", typeDoc.getCode());
        vars.put("TYPE_LIBELLE", typeDoc.getLibelle());

        if (metadonnees != null) {
            for (Map.Entry<String, Object> entry : metadonnees.entrySet()) {
                if (entry.getKey() == null) {
                    continue;
                }
                String val = sanitizeTextValue(entry.getValue() == null ? "" : String.valueOf(entry.getValue()));
                vars.put(entry.getKey(), val);
                vars.put(entry.getKey().toUpperCase(Locale.ROOT), val);
            }
        }
        return vars;
    }

    private static Map<String, String> normalizeVariables(Map<String, String> raw) {
        Map<String, String> normalized = new LinkedHashMap<>();
        if (raw == null) {
            return normalized;
        }
        for (Map.Entry<String, String> entry : raw.entrySet()) {
            if (entry.getKey() != null) {
                String clean = sanitizeTextValue(entry.getValue());
                normalized.put(entry.getKey(), clean);
                normalized.putIfAbsent(entry.getKey().toUpperCase(Locale.ROOT), clean);
            }
        }
        return normalized;
    }

    private static String sanitizeTextValue(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c >= 0x20 || c == '\n' || c == '\t' || c == '\r') {
                sb.append(c);
            }
        }
        return sb.toString().trim();
    }

    private static void configureZipBombLimits() {
        ZipSecureFile.setMinInflateRatio(0.01d);
        ZipSecureFile.setMaxEntrySize(10L * 1024 * 1024);
        ZipSecureFile.setMaxTextSize(5L * 1024 * 1024);
    }

    private static void validateOoxmlReadable(String ext, byte[] contentBytes) {
        configureZipBombLimits();
        try (ByteArrayInputStream in = new ByteArrayInputStream(contentBytes)) {
            if ("docx".equals(ext)) {
                try (XWPFDocument ignored = new XWPFDocument(in)) {
                    // Validé.
                }
            } else {
                try (XSSFWorkbook ignored = new XSSFWorkbook(in)) {
                    // Validé.
                }
            }
        } catch (Exception ex) {
            throw new GedValidationException("Fichier modèle OOXML corrompu ou non conforme.", ex);
        }
    }

    private GedTypeDocumentEntity resolveActiveType(UUID typeId, String typeCode) {
        GedTypeDocumentEntity type;
        if (typeId != null) {
            type = typeRepository.findById(typeId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Type de document introuvable."));
        } else if (typeCode != null && !typeCode.isBlank()) {
            type = typeRepository.findByCodeIgnoreCase(typeCode.trim())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Type de document introuvable."));
        } else {
            throw new GedValidationException("typeDocumentId ou typeDocumentCode est obligatoire.");
        }
        if (!type.isActif()) {
            throw new GedValidationException("Le type de document '" + type.getCode() + "' est désactivé.");
        }
        return type;
    }

    private String resolveTenant(GedActor actor) {
        if (!properties.getMultiTenant().isEnabled() || actor.tenantId() == null || actor.tenantId().isBlank()) {
            return properties.getMultiTenant().getDefaultTenantId();
        }
        return actor.tenantId();
    }

    /**
     * Poste qui signe : n'importe quel poste ouvert de l'organisation, celui
     * de l'émetteur à défaut. Le document affiche son intitulé.
     */
    private String resolveSignataire(String posteCode, GedIdentityPort.GedPosteEmetteur emetteur) {
        if (posteCode == null || posteCode.isBlank() || posteCode.trim().equalsIgnoreCase(emetteur.posteCode())) {
            return emetteur.posteIntitule();
        }
        return directoryPort.findPosteByCode(posteCode.trim())
                .filter(GedDirectoryPort.GedOrgPoste::active)
                .map(GedDirectoryPort.GedOrgPoste::label)
                .orElseThrow(() -> new GedValidationException("Le poste signataire est inconnu ou fermé."));
    }

    /** Numéros laissés vides par l'auteur, attribués par le serveur : le chrono du document. */
    @SuppressWarnings("unchecked")
    static Map<String, Object> completerNumeros(Map<String, Object> schema, Map<String, Object> saisies, String chrono) {
        Map<String, Object> resultat = new LinkedHashMap<>(saisies == null ? Map.of() : saisies);
        Object proprietes = schema == null ? null : schema.get("properties");
        if (!(proprietes instanceof Map<?, ?> declarees)) {
            return resultat;
        }
        for (String champ : NUMEROS_AUTOMATIQUES) {
            Object valeur = resultat.get(champ);
            if (((Map<String, Object>) declarees).containsKey(champ)
                    && (valeur == null || (valeur instanceof String texte && texte.isBlank()))) {
                resultat.put(champ, chrono);
            }
        }
        return resultat;
    }

    /**
     * Poste au nom duquel le document est émis : l'un de ceux que l'acteur
     * occupe aujourd'hui. Il en donne l'unité émettrice (et le chrono) et le
     * signataire : ni l'un ni l'autre ne se choisissent librement.
     */
    private GedIdentityPort.GedPosteEmetteur resolvePosteEmetteur(String posteCode) {
        List<GedIdentityPort.GedPosteEmetteur> postes = identityPort.postesEmetteurs();
        if (postes.isEmpty()) {
            throw new GedValidationException(
                    "Vous n'occupez aucun poste actif : vous ne pouvez pas émettre de document au nom d'une unité.");
        }
        if (posteCode == null || posteCode.isBlank()) {
            if (postes.size() == 1) {
                return postes.get(0);
            }
            throw new GedValidationException("Choisissez le poste au nom duquel vous émettez ce document.");
        }
        return postes.stream()
                .filter(p -> p.posteCode().equalsIgnoreCase(posteCode.trim()))
                .findFirst()
                .orElseThrow(() -> new GedAccessDeniedException(
                        "Vous n'occupez pas ce poste : vous ne pouvez pas émettre de document en son nom."));
    }

    private static String firstUnit(GedActor actor) {
        return actor.unitCodes().isEmpty() ? null : actor.unitCodes().iterator().next();
    }
}

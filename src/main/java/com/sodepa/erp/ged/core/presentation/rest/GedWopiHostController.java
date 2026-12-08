package com.sodepa.erp.ged.core.presentation.rest;

import com.sodepa.erp.ged.core.application.GedFileSecurityValidator;
import com.sodepa.erp.ged.core.application.GedLockService;
import com.sodepa.erp.ged.core.application.GedWopiHostService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.UUID;

/**
 * Contrôleur MS-WOPI desservant Collabora Online ({@code CheckFileInfo}, {@code GetFile},
 * {@code PutFile}, {@code LOCK}, {@code REFRESH_LOCK}, {@code UNLOCK}, {@code UNLOCK_AND_RELOCK}, {@code GET_LOCK}).
 * <p>
 * Sécurité fail-closed déléguée à {@link GedWopiHostService} (jeton HMAC-SHA256 + preuve RSA MS-WOPI).
 * </p>
 */
@RestController
@RequestMapping("/wopi/files")
@RequiredArgsConstructor
@Tag(name = "GED — Hôte WOPI Collabora", description = "Endpoints MS-WOPI pour l'édition collaborative Collabora Online")
public class GedWopiHostController {

    private final GedWopiHostService wopiHostService;

    @GetMapping("/{fileId}")
    @Operation(summary = "WOPI CheckFileInfo — métadonnées, permissions et filigrane Collabora")
    public ResponseEntity<Map<String, Object>> checkFileInfo(
            @PathVariable UUID fileId,
            @RequestParam(value = "access_token", required = false) String accessToken,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "X-WOPI-Proof", required = false) String wopiProof,
            @RequestHeader(value = "X-WOPI-ProofOld", required = false) String wopiProofOld,
            @RequestHeader(value = "X-WOPI-TimeStamp", required = false) String wopiTimestamp,
            HttpServletRequest request
    ) {
        String token = resolveToken(accessToken, authorization);
        Map<String, Object> info = wopiHostService.checkFileInfo(
                fileId, token, buildFullRequestUrl(request), wopiProof, wopiProofOld, wopiTimestamp);
        return ResponseEntity.ok()
                .header("Cache-Control", "no-store")
                .body(info);
    }

    @PostMapping("/{fileId}")
    @Operation(summary = "WOPI Lock / RefreshLock / Unlock / UnlockAndRelock / GetLock")
    public ResponseEntity<Void> lockOperation(
            @PathVariable UUID fileId,
            @RequestParam(value = "access_token", required = false) String accessToken,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "X-WOPI-Proof", required = false) String wopiProof,
            @RequestHeader(value = "X-WOPI-ProofOld", required = false) String wopiProofOld,
            @RequestHeader(value = "X-WOPI-TimeStamp", required = false) String wopiTimestamp,
            @RequestHeader(value = "X-WOPI-Override", required = false) String wopiOverride,
            @RequestHeader(value = "X-WOPI-Lock", required = false) String wopiLock,
            @RequestHeader(value = "X-WOPI-OldLock", required = false) String wopiOldLock,
            HttpServletRequest request
    ) {
        String token = resolveToken(accessToken, authorization);
        GedLockService.WopiLockResult res = wopiHostService.handleLockOperation(
                fileId,
                token,
                buildFullRequestUrl(request),
                wopiProof,
                wopiProofOld,
                wopiTimestamp,
                wopiOverride,
                wopiLock,
                wopiOldLock,
                request.getRemoteAddr()
        );
        String lockHeader = res.currentLockToken() != null ? res.currentLockToken() : "";
        if (res.conflict()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .header("X-WOPI-Lock", lockHeader)
                    .build();
        }
        return ResponseEntity.ok()
                .header("X-WOPI-Lock", lockHeader)
                .build();
    }

    @GetMapping("/{fileId}/contents")
    @Operation(summary = "WOPI GetFile — téléchargement binaire sécurisé pour Collabora")
    public ResponseEntity<InputStreamResource> getFile(
            @PathVariable UUID fileId,
            @RequestParam(value = "access_token", required = false) String accessToken,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "X-WOPI-Proof", required = false) String wopiProof,
            @RequestHeader(value = "X-WOPI-ProofOld", required = false) String wopiProofOld,
            @RequestHeader(value = "X-WOPI-TimeStamp", required = false) String wopiTimestamp,
            HttpServletRequest request
    ) {
        String token = resolveToken(accessToken, authorization);
        GedWopiHostService.WopiFileDownload dl = wopiHostService.getFile(
                fileId, token, buildFullRequestUrl(request), wopiProof, wopiProofOld, wopiTimestamp);

        String safeName = GedFileSecurityValidator.sanitizeFilename(dl.version().getNomFichier());
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(dl.version().getMimeType()));
        headers.setContentDisposition(ContentDisposition.attachment().filename(safeName).build());
        headers.setContentLength(dl.version().getTailleOctets());
        headers.add("X-Content-Type-Options", "nosniff");
        headers.add("X-WOPI-ItemVersion", dl.version().getNumeroAffiche());
        headers.setCacheControl("no-store");

        return ResponseEntity.ok().headers(headers).body(new InputStreamResource(dl.stream()));
    }

    @PostMapping("/{fileId}/contents")
    @Operation(summary = "WOPI PutFile — enregistrement collaboratif et versioning intelligent MinIO")
    public ResponseEntity<Map<String, Object>> putFile(
            @PathVariable UUID fileId,
            @RequestParam(value = "access_token", required = false) String accessToken,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "X-WOPI-Proof", required = false) String wopiProof,
            @RequestHeader(value = "X-WOPI-ProofOld", required = false) String wopiProofOld,
            @RequestHeader(value = "X-WOPI-TimeStamp", required = false) String wopiTimestamp,
            @RequestHeader(value = "X-WOPI-Lock", required = false) String wopiLock,
            @RequestHeader(value = "X-LOOL-WOPI-IsAutosave", required = false) String loolAutosave,
            @RequestHeader(value = "X-COOL-WOPI-IsAutosave", required = false) String coolAutosave,
            HttpServletRequest request
    ) throws IOException {
        String token = resolveToken(accessToken, authorization);
        boolean isAutosave = "true".equalsIgnoreCase(loolAutosave) || "true".equalsIgnoreCase(coolAutosave);

        try (InputStream bodyStream = request.getInputStream()) {
            GedWopiHostService.WopiPutResult res = wopiHostService.putFile(
                    fileId,
                    token,
                    buildFullRequestUrl(request),
                    wopiProof,
                    wopiProofOld,
                    wopiTimestamp,
                    wopiLock,
                    isAutosave,
                    bodyStream,
                    request.getRemoteAddr()
            );
            if (res.conflict()) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .header("X-WOPI-Lock", res.currentLockToken() != null ? res.currentLockToken() : "")
                        .build();
            }
            return ResponseEntity.ok()
                    .header("X-WOPI-ItemVersion", res.savedVersion().getNumeroAffiche())
                    .body(Map.of("LastModifiedTime", res.savedVersion().getCreeLe().toString()));
        }
    }

    private static String resolveToken(String queryToken, String authorizationHeader) {
        if (queryToken != null && !queryToken.isBlank()) {
            return queryToken.trim();
        }
        if (authorizationHeader != null && authorizationHeader.startsWith("Bearer ")) {
            return authorizationHeader.substring("Bearer ".length()).trim();
        }
        return null;
    }

    private static String buildFullRequestUrl(HttpServletRequest request) {
        StringBuffer url = request.getRequestURL();
        String query = request.getQueryString();
        if (query != null && !query.isBlank()) {
            return url.append('?').append(query).toString();
        }
        return url.toString();
    }
}

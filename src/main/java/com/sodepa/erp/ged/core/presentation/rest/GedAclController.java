package com.sodepa.erp.ged.core.presentation.rest;

import com.sodepa.erp.ged.core.application.GedAclService;
import com.sodepa.erp.ged.core.domain.GedAclTargetType;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.AclResponse;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.GrantAclRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Contrôleur REST de gouvernance des ACL granulaires sur les dossiers et documents GED.
 */
@RestController
@RequestMapping({"/api/ged/acl", "/api/v1/ged/acl"})
@RequiredArgsConstructor
@Tag(name = "GED — Contrôle d'accès ACL", description = "Gestion granulaire ALLOW/DENY sur les dossiers et documents")
public class GedAclController {

    private final GedAclService aclService;

    @GetMapping("/{cibleType}/{cibleId}")
    @PreAuthorize("hasAuthority('MANAGE_GED_ACL')")
    @Operation(summary = "Lister les règles ACL associées à un dossier ou document")
    public ResponseEntity<List<AclResponse>> listAcl(
            @PathVariable GedAclTargetType cibleType,
            @PathVariable UUID cibleId) {
        return ResponseEntity.ok(aclService.listAcl(cibleType, cibleId).stream().map(AclResponse::from).toList());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('MANAGE_GED_ACL')")
    @Operation(summary = "Créer ou mettre à jour une règle ACL (ALLOW ou DENY)")
    public ResponseEntity<AclResponse> upsertAcl(
            @Valid @RequestBody GrantAclRequest req,
            HttpServletRequest httpRequest) {
        var saved = aclService.upsertAcl(
                new GedAclService.GrantAclCommand(
                        req.cibleType(), req.cibleId(), req.principalType(),
                        req.principalId(), req.droit(), req.deny(), req.expireLe()
                ),
                httpRequest.getRemoteAddr()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(AclResponse.from(saved));
    }

    @DeleteMapping("/{aclId}")
    @PreAuthorize("hasAuthority('MANAGE_GED_ACL')")
    @Operation(summary = "Révoquer une règle ACL")
    public ResponseEntity<Void> revokeAcl(@PathVariable UUID aclId, HttpServletRequest httpRequest) {
        aclService.revokeAcl(aclId, httpRequest.getRemoteAddr());
        return ResponseEntity.noContent().build();
    }
}

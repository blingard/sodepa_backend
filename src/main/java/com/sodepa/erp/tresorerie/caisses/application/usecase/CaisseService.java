package com.sodepa.erp.tresorerie.caisses.application.usecase;

import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.tresorerie.caisses.application.outputs.CaisseOutput;
import com.sodepa.erp.tresorerie.caisses.infrastructure.entities.CaisseEntity;
import com.sodepa.erp.tresorerie.caisses.infrastructure.entities.TypeCaisse;
import com.sodepa.erp.tresorerie.caisses.infrastructure.repo.CaisseRepository;
import com.sodepa.erp.tresorerie.caisses.presentation.requests.CaisseRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Service métier de gestion des fiches de caisse SODEPA (M37).
 */
@Service
@RequiredArgsConstructor
public class CaisseService {

    private final CaisseRepository caisseRepository;

    @Transactional(readOnly = true)
    public List<CaisseOutput> lister(String uniteCode, TypeCaisse typeCaisse, Boolean actif) {
        String filtreUnite = (uniteCode == null || uniteCode.isBlank())
                ? ""
                : uniteCode.trim().toUpperCase(Locale.ROOT);
        return caisseRepository.findAllFiltered(filtreUnite, typeCaisse, actif)
                .stream()
                .map(CaisseOutput::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public CaisseOutput obtenir(UUID id) {
        CaisseEntity entity = caisseRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Fiche de caisse introuvable : " + id));
        return CaisseOutput.from(entity);
    }

    @Transactional
    public CaisseOutput creer(CaisseRequest request) {
        String codeNormalise = request.code().trim().toUpperCase(Locale.ROOT);
        if (caisseRepository.existsByCodeIgnoreCase(codeNormalise)) {
            throw new ConflitMetierException("Une fiche de caisse existe déjà avec le code : " + codeNormalise);
        }
        validerCoherenceMontants(request);

        CaisseEntity entity = CaisseEntity.builder()
                .id(UUID.randomUUID())
                .code(codeNormalise)
                .libelle(request.libelle().trim())
                .typeCaisse(request.typeCaisse())
                .uniteOrganisationnelleCode(request.uniteOrganisationnelleCode().trim().toUpperCase(Locale.ROOT))
                .uniteOrganisationnelleNom(trimOrNull(request.uniteOrganisationnelleNom()))
                .compteComptableCode(request.compteComptableCode().trim())
                .devise(normalizeDevise(request.devise()))
                .fondsDeCaisseFcfa(request.fondsDeCaisseFcfa())
                .plafondEncaisseFcfa(request.plafondEncaisseFcfa())
                .plafondDepenseUnitaireFcfa(request.plafondDepenseUnitaireFcfa())
                .soldeActuelFcfa(request.soldeActuelFcfa() != null ? request.soldeActuelFcfa() : request.fondsDeCaisseFcfa())
                .caissierTitulaireNom(request.caissierTitulaireNom().trim())
                .caissierTitulaireMatricule(trimOrNull(request.caissierTitulaireMatricule()))
                .caissierSuppleantNom(trimOrNull(request.caissierSuppleantNom()))
                .caissierSuppleantMatricule(trimOrNull(request.caissierSuppleantMatricule()))
                .regieId(request.regieId())
                .actif(request.actif() == null || request.actif())
                .build();

        return CaisseOutput.from(caisseRepository.save(entity));
    }

    @Transactional
    public CaisseOutput modifier(UUID id, CaisseRequest request) {
        CaisseEntity entity = caisseRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Fiche de caisse introuvable : " + id));

        String codeNormalise = request.code().trim().toUpperCase(Locale.ROOT);
        if (caisseRepository.existsByCodeIgnoreCaseAndIdNot(codeNormalise, id)) {
            throw new ConflitMetierException("Une autre fiche de caisse utilise déjà le code : " + codeNormalise);
        }
        validerCoherenceMontants(request);

        entity.setCode(codeNormalise);
        entity.setLibelle(request.libelle().trim());
        entity.setTypeCaisse(request.typeCaisse());
        entity.setUniteOrganisationnelleCode(request.uniteOrganisationnelleCode().trim().toUpperCase(Locale.ROOT));
        entity.setUniteOrganisationnelleNom(trimOrNull(request.uniteOrganisationnelleNom()));
        entity.setCompteComptableCode(request.compteComptableCode().trim());
        entity.setDevise(normalizeDevise(request.devise()));
        entity.setFondsDeCaisseFcfa(request.fondsDeCaisseFcfa());
        entity.setPlafondEncaisseFcfa(request.plafondEncaisseFcfa());
        entity.setPlafondDepenseUnitaireFcfa(request.plafondDepenseUnitaireFcfa());
        if (request.soldeActuelFcfa() != null) {
            entity.setSoldeActuelFcfa(request.soldeActuelFcfa());
        }
        entity.setCaissierTitulaireNom(request.caissierTitulaireNom().trim());
        entity.setCaissierTitulaireMatricule(trimOrNull(request.caissierTitulaireMatricule()));
        entity.setCaissierSuppleantNom(trimOrNull(request.caissierSuppleantNom()));
        entity.setCaissierSuppleantMatricule(trimOrNull(request.caissierSuppleantMatricule()));
        entity.setRegieId(request.regieId());
        if (request.actif() != null) {
            entity.setActif(request.actif());
        }

        return CaisseOutput.from(caisseRepository.save(entity));
    }

    @Transactional
    public CaisseOutput basculerActif(UUID id, boolean actif) {
        CaisseEntity entity = caisseRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Fiche de caisse introuvable : " + id));
        entity.setActif(actif);
        return CaisseOutput.from(caisseRepository.save(entity));
    }

    private static void validerCoherenceMontants(CaisseRequest request) {
        if (request.plafondEncaisseFcfa().compareTo(BigDecimal.ZERO) > 0
                && request.fondsDeCaisseFcfa().compareTo(request.plafondEncaisseFcfa()) > 0) {
            throw new RequeteInvalideException(
                    "Le fonds de caisse ne peut pas dépasser le plafond d'encaisse autorisé.");
        }
    }

    private static String trimOrNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String normalizeDevise(String value) {
        String trimmed = trimOrNull(value);
        return trimmed == null ? "XAF" : trimmed.toUpperCase(Locale.ROOT);
    }
}

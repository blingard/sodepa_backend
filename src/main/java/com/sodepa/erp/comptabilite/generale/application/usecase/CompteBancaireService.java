package com.sodepa.erp.comptabilite.generale.application.usecase;

import com.sodepa.erp.comptabilite.generale.application.outputs.CompteBancaireOutput;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.BanqueEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.CompteBancaireEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.BanqueRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.CompteBancaireRepository;
import com.sodepa.erp.comptabilite.generale.presentation.requests.CompteBancaireRequest;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Service métier de gestion des comptes bancaires SODEPA (M36).
 */
@Service
@RequiredArgsConstructor
public class CompteBancaireService {

    private final CompteBancaireRepository compteBancaireRepository;
    private final BanqueRepository banqueRepository;

    @Transactional(readOnly = true)
    public List<CompteBancaireOutput> listerParBanque(UUID banqueId) {
        if (!banqueRepository.existsById(banqueId)) {
            throw new RessourceIntrouvableException("Banque introuvable : " + banqueId);
        }
        return compteBancaireRepository.findByBanqueIdOrderByActifDescNumeroCompteAsc(banqueId)
                .stream()
                .map(CompteBancaireOutput::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CompteBancaireOutput> listerTous(String uniteCode, Boolean actif) {
        String filtreUnite = (uniteCode == null || uniteCode.isBlank())
                ? ""
                : uniteCode.trim().toUpperCase(Locale.ROOT);
        return compteBancaireRepository.findAllFiltered(filtreUnite, actif)
                .stream()
                .map(CompteBancaireOutput::from)
                .toList();
    }

    @Transactional
    public CompteBancaireOutput creer(UUID banqueId, CompteBancaireRequest request) {
        BanqueEntity banque = banqueRepository.findById(banqueId)
                .orElseThrow(() -> new RessourceIntrouvableException("Banque introuvable : " + banqueId));

        String numeroNormalise = request.numeroCompte().trim();
        if (compteBancaireRepository.existsByNumeroCompteIgnoreCase(numeroNormalise)) {
            throw new ConflitMetierException("Un compte bancaire existe déjà avec le numéro : " + numeroNormalise);
        }

        CompteBancaireEntity entity = CompteBancaireEntity.builder()
                .id(UUID.randomUUID())
                .banque(banque)
                .numeroCompte(numeroNormalise)
                .ribComplet(trimOrNull(request.ribComplet()))
                .iban(trimOrNull(request.iban()))
                .agence(request.agence().trim())
                .titulaire(request.titulaire().trim())
                .signataires(trimOrNull(request.signataires()))
                .uniteOrganisationnelleCode(normalizeCodeOrNull(request.uniteOrganisationnelleCode()))
                .compteComptableCode(request.compteComptableCode().trim())
                .devise(normalizeDevise(request.devise()))
                .chequiersInfo(trimOrNull(request.chequiersInfo()))
                .actif(request.actif() == null || request.actif())
                .build();

        return CompteBancaireOutput.from(compteBancaireRepository.save(entity));
    }

    @Transactional
    public CompteBancaireOutput modifier(UUID compteId, CompteBancaireRequest request) {
        CompteBancaireEntity entity = compteBancaireRepository.findById(compteId)
                .orElseThrow(() -> new RessourceIntrouvableException("Compte bancaire introuvable : " + compteId));

        String numeroNormalise = request.numeroCompte().trim();
        if (compteBancaireRepository.existsByNumeroCompteIgnoreCaseAndIdNot(numeroNormalise, compteId)) {
            throw new ConflitMetierException("Un autre compte bancaire utilise déjà le numéro : " + numeroNormalise);
        }

        entity.setNumeroCompte(numeroNormalise);
        entity.setRibComplet(trimOrNull(request.ribComplet()));
        entity.setIban(trimOrNull(request.iban()));
        entity.setAgence(request.agence().trim());
        entity.setTitulaire(request.titulaire().trim());
        entity.setSignataires(trimOrNull(request.signataires()));
        entity.setUniteOrganisationnelleCode(normalizeCodeOrNull(request.uniteOrganisationnelleCode()));
        entity.setCompteComptableCode(request.compteComptableCode().trim());
        entity.setDevise(normalizeDevise(request.devise()));
        entity.setChequiersInfo(trimOrNull(request.chequiersInfo()));
        if (request.actif() != null) {
            entity.setActif(request.actif());
        }

        return CompteBancaireOutput.from(compteBancaireRepository.save(entity));
    }

    @Transactional
    public CompteBancaireOutput basculerActif(UUID compteId, boolean actif) {
        CompteBancaireEntity entity = compteBancaireRepository.findById(compteId)
                .orElseThrow(() -> new RessourceIntrouvableException("Compte bancaire introuvable : " + compteId));
        entity.setActif(actif);
        return CompteBancaireOutput.from(compteBancaireRepository.save(entity));
    }

    private static String trimOrNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String normalizeCodeOrNull(String value) {
        String trimmed = trimOrNull(value);
        return trimmed == null ? null : trimmed.toUpperCase(Locale.ROOT);
    }

    private static String normalizeDevise(String value) {
        String trimmed = trimOrNull(value);
        return trimmed == null ? "XAF" : trimmed.toUpperCase(Locale.ROOT);
    }
}

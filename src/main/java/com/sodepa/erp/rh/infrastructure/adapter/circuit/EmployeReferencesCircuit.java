package com.sodepa.erp.rh.infrastructure.adapter.circuit;

import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.rh.infrastructure.entities.StatutActivite;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.workflow.application.creation.FournisseurReferences;
import com.sodepa.erp.workflow.application.creation.OptionReference;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Collaborateurs en fonction, pour les champs de circuit qui en désignent un. */
@Component
@RequiredArgsConstructor
public class EmployeReferencesCircuit implements FournisseurReferences {

    public static final String TYPE = "EMPLOYE";

    private final EmployeRepository employeRepository;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionReference> rechercher(String recherche, int max) {
        String filtre = recherche != null ? recherche.trim().toLowerCase(Locale.ROOT) : "";
        return employeRepository.findByStatutActivite(StatutActivite.EN_FONCTION).stream()
                .sorted(Comparator.comparing(EmployeEntity::getNom, String.CASE_INSENSITIVE_ORDER))
                .filter(e -> filtre.isEmpty()
                        || (e.getMatricule() != null && e.getMatricule().toLowerCase(Locale.ROOT).contains(filtre))
                        || (e.getNom() != null && e.getNom().toLowerCase(Locale.ROOT).contains(filtre))
                        || (e.getPrenom() != null && e.getPrenom().toLowerCase(Locale.ROOT).contains(filtre)))
                .limit(Math.max(1, max))
                .map(EmployeReferencesCircuit::option)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<OptionReference> trouver(String valeur, ReferenceCible.Cle cle) {
        if (valeur == null || valeur.isBlank()) {
            return Optional.empty();
        }
        String texte = valeur.trim();
        if (cle == ReferenceCible.Cle.CODE) {
            return employeRepository.findByMatricule(texte).map(EmployeReferencesCircuit::option);
        }
        return uuid(texte).flatMap(employeRepository::findById).map(EmployeReferencesCircuit::option);
    }

    private static OptionReference option(EmployeEntity e) {
        String nomComplet = ((e.getPrenom() != null ? e.getPrenom() + " " : "") + e.getNom()).trim();
        return new OptionReference(e.getId().toString(), e.getMatricule(), e.getMatricule() + " — " + nomComplet);
    }

    private static Optional<UUID> uuid(String valeur) {
        try {
            return Optional.of(UUID.fromString(valeur));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}

package com.sodepa.erp.user.infrastructure.adapter.circuit;

import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.workflow.application.creation.FournisseurReferences;
import com.sodepa.erp.workflow.application.creation.OptionReference;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Comptes utilisateurs actifs, pour les champs de circuit qui en désignent un. */
@Component
@RequiredArgsConstructor
public class UtilisateurReferencesCircuit implements FournisseurReferences {

    public static final String TYPE = "USER";

    private static final String ACCENTS = "àâäéèêëïîôöùûüç";
    private static final String SANS_ACCENTS = "aaaeeeeiioouuuc";

    private final UserRepository userRepository;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionReference> rechercher(String recherche, int max) {
        String brute = recherche != null ? recherche.trim().toLowerCase(Locale.ROOT) : "";
        String normalise = Normalizer.normalize(brute, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        String motif = "%" + normalise + "%";
        return userRepository.rechercherAnnuaire(motif, ACCENTS, SANS_ACCENTS, PageRequest.of(0, Math.max(1, max)))
                .stream()
                .map(UtilisateurReferencesCircuit::option)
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
            return userRepository.findByUsername(texte).map(UtilisateurReferencesCircuit::option);
        }
        return uuid(texte).flatMap(userRepository::findById).map(UtilisateurReferencesCircuit::option);
    }

    private static OptionReference option(UtilisateurEntity u) {
        return new OptionReference(u.getId().toString(), u.getUsername(),
                u.getPrenom() + " " + u.getNom() + " (" + u.getUsername() + ")");
    }

    private static Optional<UUID> uuid(String valeur) {
        try {
            return Optional.of(UUID.fromString(valeur));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}

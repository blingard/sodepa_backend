package com.sodepa.erp.organigramme.infrastructure.adapter.circuit;

import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutPoste;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.workflow.application.creation.FournisseurReferences;
import com.sodepa.erp.workflow.application.creation.OptionReference;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

/**
 * Postes de l'organigramme, pour les champs de circuit qui en désignent un.
 * La recherche écarte les postes supprimés ; un poste supprimé reste trouvé
 * par sa valeur, pour l'affichage de ce qui a été saisi.
 */
@Component
@RequiredArgsConstructor
public class PostesReferencesCircuit implements FournisseurReferences {

    public static final String TYPE = "POSTE";

    private final PosteRepository posteRepository;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionReference> rechercher(String recherche, int max) {
        String texte = recherche != null ? recherche.trim() : "";
        return posteRepository.rechercherParCodeOuIntitule(texte, StatutPoste.SUPPRIME, PageRequest.of(0, Math.max(1, max)))
                .stream()
                .map(PostesReferencesCircuit::option)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<OptionReference> trouver(String valeur, ReferenceCible.Cle cle) {
        if (valeur == null || valeur.isBlank()) {
            return Optional.empty();
        }
        if (cle == ReferenceCible.Cle.CODE) {
            return posteRepository.findByCodePoste(valeur.trim()).map(PostesReferencesCircuit::option);
        }
        return UnitesReferencesCircuit.uuid(valeur).flatMap(posteRepository::findById).map(PostesReferencesCircuit::option);
    }

    private static OptionReference option(PosteEntity p) {
        return new OptionReference(p.getId().toString(), p.getCodePoste(), p.getCodePoste() + " — " + p.getIntitule());
    }
}

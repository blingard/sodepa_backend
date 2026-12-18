package com.sodepa.erp.workflow.application.creation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.RegleSimple;
import com.sodepa.erp.share.doublons.SignalementDoublon;
import com.sodepa.erp.share.doublons.VerificationCreation;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationContext;
import org.springframework.core.ResolvableType;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * Le contrôle unique des créations faites par une opération sous circuit
 * ({@link com.sodepa.erp.workflow.application.operations.SousCircuit#creation()}) :
 * la règle du type, retrouvée parmi les règles de création déclarées, et le
 * motif de doublon, lu dans le formulaire.
 */
@Service
@RequiredArgsConstructor
public class CreationsSousCircuit {

    /** Champ du formulaire qui porte le motif d'un doublon maintenu. */
    public static final String MOTIF = "motifDoublon";

    private final ApplicationContext contexte;
    private final ControleCreation controle;
    private final ObjectMapper objectMapper;

    /** Refus et doublons, sans rien écrire : c'est la réponse des routes {@code verifier-creation}. */
    public VerificationCreation verifier(String type, Object formulaire) {
        return controle.verifier(regle(type, formulaire), formulaire);
    }

    /** Soumission : refuse ce qui ne peut pas aboutir, demande un motif pour un doublon probable. */
    public SignalementDoublon exiger(String type, Object formulaire) {
        return controle.exiger(regle(type, formulaire), formulaire, motif(formulaire));
    }

    /** Création réelle, à l'approbation : refus et clé bloquante seulement. */
    public void exigerALaCreation(String type, Object formulaire) {
        controle.exigerALaCreation(regle(type, formulaire), formulaire);
    }

    /** Motif de doublon porté par le formulaire ; {@code null} s'il n'en porte pas. */
    @SuppressWarnings("unchecked")
    public String motif(Object formulaire) {
        if (formulaire == null) {
            return null;
        }
        try {
            Object motif = objectMapper.convertValue(formulaire, Map.class).get(MOTIF);
            return motif != null ? motif.toString() : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * La règle de ce type qui contrôle ce formulaire : quand un type a
     * plusieurs formulaires (créer, dupliquer…), celle dont le formulaire est
     * de la classe reçue.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    <F> RegleDeCreation<F> regle(String type, Object formulaire) {
        List<RegleDeCreation> candidates = contexte.getBeansOfType(RegleDeCreation.class).values().stream()
                .filter(r -> type.equals(r.type()))
                .toList();
        if (candidates.isEmpty()) {
            throw new IllegalStateException("Aucune règle de création pour le type " + type);
        }
        if (candidates.size() == 1 || formulaire == null) {
            return candidates.get(0);
        }
        return candidates.stream()
                .filter(r -> {
                    Class<?> classe = formulaireDe(r);
                    return classe != null && classe.isInstance(formulaire);
                })
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Aucune règle de création " + type
                        + " pour le formulaire " + formulaire.getClass().getSimpleName()));
    }

    private static Class<?> formulaireDe(RegleDeCreation<?> regle) {
        if (regle instanceof RegleSimple<?> simple) {
            return simple.formulaire();
        }
        return ResolvableType.forClass(org.springframework.util.ClassUtils.getUserClass(regle))
                .as(RegleDeCreation.class).getGeneric(0).resolve();
    }
}

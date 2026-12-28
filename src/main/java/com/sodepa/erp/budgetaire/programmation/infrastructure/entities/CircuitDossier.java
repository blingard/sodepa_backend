package com.sodepa.erp.budgetaire.programmation.infrastructure.entities;

import com.sodepa.erp.budgetaire.programmation.application.EtatDossier;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Circuit commun au CDMT, au projet de performance et aux propositions
 * budgétaires : brouillon, soumis, validé.
 *
 * <p>
 * Un dossier soumis ne change plus que si le groupe de travail le renvoie, avec
 * un motif ; validé, il est figé pour la campagne.
 * </p>
 */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CircuitDossier {

    @Enumerated(EnumType.STRING)
    @Column(name = "etat", nullable = false, length = 20)
    private EtatDossier etat = EtatDossier.BROUILLON;

    @Column(name = "motif_renvoi", length = 1000)
    private String motifRenvoi;

    @Column(name = "soumis_par", length = 100)
    private String soumisPar;

    @Column(name = "soumis_le")
    private Instant soumisLe;

    @Column(name = "valide_par", length = 100)
    private String validePar;

    @Column(name = "valide_le")
    private Instant valideLe;

    public boolean brouillon() {
        return etat == EtatDossier.BROUILLON;
    }

    public boolean soumis() {
        return etat == EtatDossier.SOUMIS;
    }

    public boolean valide() {
        return etat == EtatDossier.VALIDE;
    }

    /** @param objet « Le CDMT », pour le message */
    public void exigerBrouillon(String objet) {
        if (!brouillon()) {
            throw new ConflitMetierException("DOSSIER_FIGE", objet + (valide() ? " est validé" : " est soumis")
                    + " : il ne change plus, sauf si le groupe de travail le renvoie.");
        }
    }

    public void soumettre(String auteur, Instant le) {
        etat = EtatDossier.SOUMIS;
        soumisPar = auteur;
        soumisLe = le;
        motifRenvoi = null;
    }

    public void valider(String auteur, Instant le, String objet) {
        exigerSoumis(objet);
        if (auteur.equals(soumisPar)) {
            throw new ConflitMetierException("DECISION_PAR_LE_DEMANDEUR",
                    "Vous avez soumis ce dossier : une autre personne le valide.");
        }
        etat = EtatDossier.VALIDE;
        validePar = auteur;
        valideLe = le;
    }

    public void renvoyer(String motif, String objet) {
        exigerSoumis(objet);
        etat = EtatDossier.BROUILLON;
        motifRenvoi = motif;
    }

    private void exigerSoumis(String objet) {
        if (!soumis()) {
            throw new ConflitMetierException("DOSSIER_NON_SOUMIS", objet + (valide() ? " est déjà validé."
                    : " n'est pas soumis."));
        }
    }
}

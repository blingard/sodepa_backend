package com.sodepa.erp.rh.infrastructure.adapter.regles;

import com.sodepa.erp.rh.application.RhService;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.rh.presentation.requests.CreerEmployeRequest;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import org.springframework.beans.factory.ObjectFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Recrutement d'un employé : e-mail du compte libre et valable, échelon de la
 * grille, unité existante (refus sous leur champ). Un employé de même nom,
 * prénom et date de naissance est un doublon probable ; quand le numéro CNPS
 * est saisi, seul un employé sans CNPS ou de même CNPS ressemble encore. Aucune
 * contrainte d'unicité ne couvre ces champs, ni le CNPS : le doublon n'est
 * jamais certain. Le matricule ({@code SDP-AAAA-NNNN}) est attribué à la
 * création réelle.
 */
@Component
public class RegleCreationEmploye implements RegleDeCreation<CreerEmployeRequest> {

    public static final String TYPE = "EMPLOYE";

    private final ObjectFactory<RhService> rh;
    private final EmployeRepository repository;

    /** Le service RH applique cette règle : il n'est résolu qu'à l'usage. */
    public RegleCreationEmploye(ObjectFactory<RhService> rh, EmployeRepository repository) {
        this.rh = rh;
        this.repository = repository;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(CreerEmployeRequest f, Constats constats) {
        rh.getObject().controlerCreationEmploye(f, constats);
    }

    @Override
    public Optional<CleDoublon> cle(CreerEmployeRequest f) {
        if (CleMetier.normaliser(f.getNom()).isEmpty() || CleMetier.normaliser(f.getPrenom()).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(CleDoublon.probable("nom", "nom, prénom et date de naissance",
                CleMetier.de(f.getNom(), f.getPrenom(), f.getDateNaissance(), f.getNumeroCnps())));
    }

    /** La clé porte l'identité puis le CNPS : celui-ci ne départage que s'il est saisi des deux côtés. */
    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        String valeur = cle.valeur();
        int separateur = valeur.lastIndexOf(CleMetier.SEPARATEUR);
        return RegleDeCreation.existants(TYPE,
                repository.memeIdentite(valeur.substring(0, separateur), valeur.substring(separateur + 1)));
    }
}

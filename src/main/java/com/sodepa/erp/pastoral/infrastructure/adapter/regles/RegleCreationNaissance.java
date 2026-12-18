package com.sodepa.erp.pastoral.infrastructure.adapter.regles;

import com.sodepa.erp.pastoral.infrastructure.entities.SexeBovin;
import com.sodepa.erp.pastoral.infrastructure.repo.PastoralBovinRepository;
import com.sodepa.erp.pastoral.infrastructure.repo.PastoralRanchRepository;
import com.sodepa.erp.pastoral.presentation.requests.EnregistrerNaissanceRequest;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Naissance d'un veau : ranch existant et actif, date de naissance passée,
 * mère et père connus du cheptel et de sexe cohérent quand ils sont saisis
 * (refus sous leur champ). Une naissance de la même mère, au même ranch et à
 * la même date est un doublon probable : des jumeaux se confirment par un
 * motif. Sans mère saisie, rien ne distingue deux veaux : pas de clé. Le
 * matricule de boucle (masque {@code pastoral.matricule_masque}, séquence
 * {@code seq_code_bovin}) est attribué à la création réelle.
 */
@Component
@RequiredArgsConstructor
public class RegleCreationNaissance implements RegleDeCreation<EnregistrerNaissanceRequest> {

    public static final String TYPE = "BOVIN_NAISSANCE";

    private final PastoralBovinRepository bovins;
    private final PastoralRanchRepository ranches;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void controler(EnregistrerNaissanceRequest f, Constats constats) {
        if (f.getRanchId() != null) {
            ranches.findById(f.getRanchId()).ifPresentOrElse(ranch -> {
                if (!ranch.isActif()) {
                    constats.refuser("ranchId", "RANCH_INACTIF", "Le ranch " + ranch.getNom() + " est inactif.");
                }
            }, () -> constats.refuser("ranchId", "RANCH_INTROUVABLE", "Le ranch désigné n'existe pas."));
        }
        if (f.getDateNaissance() != null && f.getDateNaissance().isAfter(LocalDate.now())) {
            constats.refuser("dateNaissance", "DATE_NAISSANCE_FUTURE", "La date de naissance ne peut pas être future.");
        }
        parent(f.getMereBoucle(), SexeBovin.FEMELLE, "mereBoucle", "MERE", "La mère", constats);
        parent(f.getPereBoucle(), SexeBovin.MALE, "pereBoucle", "PERE", "Le père", constats);
    }

    private void parent(String boucle, SexeBovin sexe, String champ, String code, String qui, Constats constats) {
        if (boucle == null || boucle.isBlank()) {
            return;
        }
        bovins.findByMatriculeBoucle(boucle.trim()).ifPresentOrElse(b -> {
            if (b.getSexe() != sexe) {
                constats.refuser(champ, code + "_SEXE_INCOHERENT",
                        qui + " désigné(e) (" + b.getMatriculeBoucle() + ") n'est pas " + (sexe == SexeBovin.FEMELLE ? "une femelle." : "un mâle."));
            }
        }, () -> constats.refuser(champ, code + "_INTROUVABLE",
                qui + " de boucle « " + boucle.trim() + " » n'existe pas dans le cheptel."));
    }

    @Override
    public Optional<CleDoublon> cle(EnregistrerNaissanceRequest f) {
        if (f.getRanchId() == null || f.getDateNaissance() == null || CleMetier.normaliser(f.getMereBoucle()).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(CleDoublon.probable("mereBoucle", "naissance de la même mère au même ranch à la même date",
                CleMetier.de(f.getRanchId(), f.getMereBoucle(), f.getDateNaissance())));
    }

    @Override
    public List<Ressemblance> existants(CleDoublon cle) {
        String[] parties = cle.valeur().split("\\" + CleMetier.SEPARATEUR, -1);
        return RegleDeCreation.existants(TYPE, bovins.memeNaissance(parties[0], parties[1], parties[2]));
    }
}

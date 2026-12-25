package com.sodepa.erp.comptabilite.generale.infrastructure.adapter.circuit;

import com.sodepa.erp.comptabilite.generale.application.inputs.LigneInput;
import com.sodepa.erp.comptabilite.generale.application.inputs.SaisieEcritureInput;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.EcritureAdapter;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.CompteRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.JournalRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.TiersRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.regles.RegleCreationEcriture;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import java.util.Optional;
import com.sodepa.erp.utils.Devise;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Écriture comptable de deux lignes (un débit, un crédit) par une étape de
 * circuit : exercice et période ouverts, journal actif et équilibre sont
 * contrôlés par le module, qui attribue le numéro de pièce.
 */
@Component
@RequiredArgsConstructor
public class EcritureCreateurCircuit
        implements CreateurEntite<EcritureCreateurCircuit.CreationEcritureCircuit> {

    public record CreationEcritureCircuit(
            @NotNull UUID journalId,
            @NotNull LocalDate dateComptable,
            @NotBlank @Size(max = 255) String libelle,
            @NotBlank String compteDebitCode,
            @NotBlank String compteCreditCode,
            @NotNull @DecimalMin("0.01") BigDecimal montant,
            UUID tiersId
    ) {
    }

    private final EcritureAdapter ecritureAdapter;
    private final RegleCreationEcriture regleEcriture;
    private final JournalRepository journalRepository;
    private final CompteRepository compteRepository;
    private final TiersRepository tiersRepository;

    @Override
    public String type() {
        return "ECRITURE";
    }

    @Override
    public Class<CreationEcritureCircuit> formulaire() {
        return CreationEcritureCircuit.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return Map.of(
                "journalId", ReferenceCible.parId(JournalReferencesCircuit.TYPE),
                "compteDebitCode", ReferenceCible.parCode(ComptesReferencesCircuit.TYPE),
                "compteCreditCode", ReferenceCible.parCode(ComptesReferencesCircuit.TYPE),
                "tiersId", ReferenceCible.parId(TiersReferencesCircuit.TYPE));
    }

    /** Journal, comptes ou tiers peuvent naître dans le même circuit : les règles sont alors celles de la création. */
    /**
     * Même contrôle que l'API, après celui du formulaire à deux lignes : comptes
     * distincts, et références déjà contrôlées par le moteur avant d'aller plus loin.
     */
    @Override
    public RegleDeCreation<CreationEcritureCircuit> regle() {
        RegleDeCreation<CreationEcritureCircuit> commune = regleEcriture.pour(EcritureCreateurCircuit::saisie);
        return new RegleDeCreation<>() {
            @Override
            public String type() {
                return commune.type();
            }

            @Override
            public void controler(CreationEcritureCircuit f, Constats constats) {
                if (f.compteDebitCode().trim().equalsIgnoreCase(f.compteCreditCode().trim())) {
                    constats.refuser("compteCreditCode", "COMPTES_IDENTIQUES",
                            "Les comptes au débit et au crédit doivent être distincts.");
                    return;
                }
                if (!journalRepository.existsById(f.journalId())
                        || !compteRepository.existsByCode(f.compteDebitCode().trim())
                        || !compteRepository.existsByCode(f.compteCreditCode().trim())
                        || (f.tiersId() != null && !tiersRepository.existsById(f.tiersId()))) {
                    return;
                }
                commune.controler(f, constats);
            }

            @Override
            public Optional<CleDoublon> cle(CreationEcritureCircuit f) {
                return commune.cle(f);
            }

            @Override
            public List<Ressemblance> existants(CleDoublon cle) {
                return commune.existants(cle);
            }
        };
    }

    @Override
    public String creer(CreationEcritureCircuit f, ContexteCreation contexte) {
        return ecritureAdapter.creerDepuisCircuit(saisie(f), contexte.checkerId()).toString();
    }

    private static SaisieEcritureInput saisie(CreationEcritureCircuit f) {
        String libelle = f.libelle().trim();
        return new SaisieEcritureInput(f.journalId(), null, libelle, f.dateComptable(), Devise.XAF, BigDecimal.ONE,
                List.of(
                        new LigneInput(f.compteDebitCode().trim(), f.tiersId(), f.montant(), BigDecimal.ZERO, libelle),
                        new LigneInput(f.compteCreditCode().trim(), f.tiersId(), BigDecimal.ZERO, f.montant(), libelle)));
    }
}

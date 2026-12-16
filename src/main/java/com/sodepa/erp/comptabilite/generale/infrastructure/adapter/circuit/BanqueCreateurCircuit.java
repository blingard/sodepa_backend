package com.sodepa.erp.comptabilite.generale.infrastructure.adapter.circuit;

import com.sodepa.erp.comptabilite.generale.application.inputs.CreateBankInput;
import com.sodepa.erp.comptabilite.generale.infrastructure.adapter.BankAdapter;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.BanqueRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.CompteRepository;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/**
 * Création d'une banque par une étape de circuit : le logo déposé avec la
 * saisie est stocké comme à la soumission, la banque créée comme à
 * l'acceptation d'une demande.
 */
@Component
@RequiredArgsConstructor
public class BanqueCreateurCircuit implements CreateurEntite<CreationBanqueCircuit> {

    public static final String TYPE = "BANQUE";

    /** Champ fichier du formulaire. */
    public static final String CHAMP_LOGO = "logo";

    /** Le compte de trésorerie se choisit dans le plan comptable, par son code. */
    public static final Map<String, ReferenceCible> REFERENCES = Map.of(
            "compteComptableCode", ReferenceCible.parCode(ComptesReferencesCircuit.TYPE));

    private final BanqueRepository banqueRepository;
    private final CompteRepository compteRepository;
    private final BankAdapter bankAdapter;

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public Class<CreationBanqueCircuit> formulaire() {
        return CreationBanqueCircuit.class;
    }

    @Override
    public Map<String, ReferenceCible> references() {
        return REFERENCES;
    }

    /** Mêmes contrôles qu'à la soumission : code libre, compte au plan. */
    @Override
    public void verifier(CreationBanqueCircuit f) {
        if (banqueRepository.findByCode(f.code()).isPresent()) {
            throw new RequeteInvalideException("BANQUE_CODE_EXISTANT",
                    "Le code banque « " + f.code() + " » est déjà utilisé.");
        }
        if (!compteRepository.existsByCode(f.compteComptableCode())) {
            throw new RequeteInvalideException("COMPTE_INTROUVABLE",
                    "Le compte de banque « " + f.compteComptableCode() + " » n'existe pas dans le plan comptable.");
        }
    }

    @Override
    public String creer(CreationBanqueCircuit f, ContexteCreation contexte) {
        MultipartFile logo = contexte.fichier(CHAMP_LOGO).orElse(null);
        CreateBankInput input = new CreateBankInput(f.code(), f.nom(), f.compteComptableCode(), logo);
        return bankAdapter.creerDepuisCircuit(input, contexte.makerId()).toString();
    }
}

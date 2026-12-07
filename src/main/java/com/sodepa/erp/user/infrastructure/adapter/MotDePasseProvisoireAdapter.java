package com.sodepa.erp.user.infrastructure.adapter;

import com.sodepa.erp.authentication.application.ports.KeycloakProvisioningPort;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.share.password.GenerateurMotDePasse;
import com.sodepa.erp.user.application.outputs.MotDePasseProvisoireOutput;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.Permissions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Remise d'un mot de passe provisoire à un compte jamais activé (#219).
 *
 * <p>Le recours quand le courriel de création n'est pas arrivé, ou que le
 * compte n'a pas d'adresse : le recrutement crée le compte à la validation et
 * le mot de passe tiré alors n'est connu de personne. L'administrateur en
 * obtient un nouveau, affiché une seule fois, et le transmet au titulaire.</p>
 *
 * <p>Refusée dès que le compte a défini son mot de passe : la route ne
 * permet pas de prendre la main sur un compte en service. Elle reste un
 * pouvoir sur les comptes pas encore activés, sans second validateur, à
 * l'image de la création qu'elle complète.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MotDePasseProvisoireAdapter {

    private final UserRepository userRepository;
    private final UtilsService utilsService;
    private final KeycloakProvisioningPort keycloakProvisioningPort;
    private final GenerateurMotDePasse generateur;

    /**
     * @param id identifiant ERP du compte
     * @return le nom d'utilisateur et le nouveau mot de passe provisoire
     */
    @Transactional(readOnly = true)
    public MotDePasseProvisoireOutput remettre(UUID id) {
        utilsService.hasPermission(Permissions.INIT_UPDATE_USER);
        UtilisateurEntity compte = userRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Compte introuvable."));
        String iamId = compte.getIam().toString();
        if (!keycloakProvisioningPort.motDePasseADefinir(iamId)) {
            throw new ConflitMetierException("COMPTE_DEJA_ACTIVE",
                    "Ce compte a déjà défini son mot de passe : il n'a plus de mot de passe provisoire.");
        }
        String motDePasse = generateur.generer();
        keycloakProvisioningPort.remettreMotDePasseProvisoire(iamId, motDePasse);
        log.info("Mot de passe provisoire remis pour le compte {} par {}", id, utilsService.getCurrentUserIdOrNull());
        return new MotDePasseProvisoireOutput(compte.getUsername(), motDePasse);
    }
}

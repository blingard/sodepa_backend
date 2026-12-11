package com.sodepa.erp.authentication.infrastructure.adapter;

import com.sodepa.erp.authentication.application.ports.MotDePasseInitial;
import com.sodepa.erp.notification.infrastructure.channel.NotificationChannelResult;
import com.sodepa.erp.notification.infrastructure.channel.email.EmailChannelAdapter;
import com.sodepa.erp.share.password.GenerateurMotDePasse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.util.HtmlUtils;

/**
 * Mot de passe provisoire d'un compte créé par l'ERP : tirage et envoi au
 * titulaire (#219, décision D1).
 *
 * <p>Le courriel part directement par {@link EmailChannelAdapter}, jamais par
 * le service de notifications : celui-ci enregistre le corps des messages en
 * base, où le mot de passe resterait lisible. Il part après la validation de
 * la transaction, pour ne pas annoncer un compte dont la création serait
 * annulée.</p>
 *
 * <p>Sans adresse, ou si l'envoi échoue, le mot de passe n'est connu de
 * personne : l'administrateur en remet un, affiché une seule fois
 * ({@code POST /api/v1/users/{id}/mot-de-passe-provisoire}).</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MotsDePasseProvisoires {

    static final String OBJET = "Votre compte SODEPA ERP";

    private final GenerateurMotDePasse generateur;
    private final EmailChannelAdapter email;

    /** Un mot de passe provisoire neuf, propre au compte. */
    public MotDePasseInitial nouveau() {
        return MotDePasseInitial.provisoire(generateur.generer());
    }

    /**
     * Envoie au titulaire son nom d'utilisateur et son mot de passe provisoire,
     * une fois la transaction courante validée (tout de suite s'il n'y en a pas).
     *
     * @param adresse    adresse du titulaire ; rien n'est envoyé si elle manque
     * @param nomComplet nom affiché dans le courriel
     * @param username   nom d'utilisateur du compte
     * @param motDePasse mot de passe provisoire, en clair
     */
    public void envoyer(String adresse, String nomComplet, String username, String motDePasse) {
        if (adresse == null || adresse.isBlank()) {
            log.info("Compte {} sans adresse : mot de passe provisoire à remettre par un administrateur", username);
            return;
        }
        Runnable envoi = () -> expedier(adresse, nomComplet, username, motDePasse);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    envoi.run();
                }
            });
        } else {
            envoi.run();
        }
    }

    private void expedier(String adresse, String nomComplet, String username, String motDePasse) {
        try {
            NotificationChannelResult resultat = email.sendEmail(adresse, nomComplet, OBJET,
                    texte(nomComplet, username, motDePasse), html(nomComplet, username, motDePasse));
            if (resultat.success()) {
                log.info("Mot de passe provisoire envoyé au titulaire du compte {}", username);
            } else {
                log.warn("Mot de passe provisoire du compte {} non envoyé : {}", username, resultat.errorMessage());
            }
        } catch (RuntimeException e) {
            // Après validation, une exception ne défait plus rien : on la trace.
            log.warn("Mot de passe provisoire du compte {} non envoyé : {}", username, e.getMessage());
        }
    }

    static String texte(String nomComplet, String username, String motDePasse) {
        return "Bonjour " + nomComplet + ",\n\n"
                + "Un compte vous a été ouvert sur l'ERP SODEPA.\n\n"
                + "Nom d'utilisateur : " + username + "\n"
                + "Mot de passe provisoire : " + motDePasse + "\n\n"
                + "À votre première connexion, vous choisirez votre propre mot de passe ; "
                + "le mot de passe provisoire ne servira plus ensuite.\n"
                + "Ne transmettez ce message à personne.\n";
    }

    static String html(String nomComplet, String username, String motDePasse) {
        return "<p>Bonjour " + HtmlUtils.htmlEscape(nomComplet) + ",</p>"
                + "<p>Un compte vous a été ouvert sur l'ERP SODEPA.</p>"
                + "<p>Nom d'utilisateur : <strong>" + HtmlUtils.htmlEscape(username) + "</strong><br>"
                + "Mot de passe provisoire : <code>" + HtmlUtils.htmlEscape(motDePasse) + "</code></p>"
                + "<p>À votre première connexion, vous choisirez votre propre mot de passe ; "
                + "le mot de passe provisoire ne servira plus ensuite.</p>"
                + "<p>Ne transmettez ce message à personne.</p>";
    }
}

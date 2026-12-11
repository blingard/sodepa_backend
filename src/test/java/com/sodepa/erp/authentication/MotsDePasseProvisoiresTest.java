package com.sodepa.erp.authentication;

import com.sodepa.erp.authentication.application.ports.MotDePasseInitial;
import com.sodepa.erp.authentication.infrastructure.adapter.MotsDePasseProvisoires;
import com.sodepa.erp.notification.infrastructure.channel.NotificationChannelResult;
import com.sodepa.erp.notification.infrastructure.channel.email.EmailChannelAdapter;
import com.sodepa.erp.share.password.GenerateurMotDePasse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * #219 : le mot de passe provisoire part au titulaire par courriel, après la
 * validation de la transaction, et jamais vers personne d'autre.
 */
class MotsDePasseProvisoiresTest {

    private final EmailChannelAdapter courriel = mock(EmailChannelAdapter.class);
    private final MotsDePasseProvisoires service = new MotsDePasseProvisoires(new GenerateurMotDePasse(), courriel);

    @AfterEach
    void nettoyer() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("un mot de passe neuf est provisoire et propre à chaque appel")
    void nouveau() {
        MotDePasseInitial a = service.nouveau();
        MotDePasseInitial b = service.nouveau();
        assertTrue(a.provisoire());
        assertNotEquals(a.valeur(), b.valeur());
        assertFalse(a.toString().contains(a.valeur()), "la valeur ne doit pas aller au journal");
    }

    @Test
    @DisplayName("dans une transaction, le courriel attend sa validation")
    void apresValidation() {
        when(courriel.sendEmail(any(), any(), any(), any(), any())).thenReturn(NotificationChannelResult.ok("smtp", "1"));
        TransactionSynchronizationManager.initSynchronization();

        service.envoyer("m.ewane@cabinet-x.cm", "Marie Ewane", "m.ewane", "Prov#Isoire42");
        verifyNoInteractions(courriel);

        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        verify(courriel).sendEmail(eq("m.ewane@cabinet-x.cm"), eq("Marie Ewane"), anyString(),
                contains("Prov#Isoire42"), contains("Prov#Isoire42"));
    }

    @Test
    @DisplayName("transaction annulée : aucun courriel")
    void annulee() {
        TransactionSynchronizationManager.initSynchronization();
        service.envoyer("m.ewane@cabinet-x.cm", "Marie Ewane", "m.ewane", "Prov#Isoire42");
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        verifyNoInteractions(courriel);
    }

    @Test
    @DisplayName("sans adresse : rien n'est envoyé")
    void sansAdresse() {
        service.envoyer(null, "Paul Mbarga", "paul.mbarga", "Prov#Isoire42");
        service.envoyer(" ", "Paul Mbarga", "paul.mbarga", "Prov#Isoire42");
        verifyNoInteractions(courriel);
    }

    @Test
    @DisplayName("un échec d'envoi ne remonte pas : le compte est déjà créé")
    void echecEnvoi() {
        when(courriel.sendEmail(any(), any(), any(), any(), any())).thenThrow(new IllegalStateException("SMTP"));
        assertDoesNotThrow(() -> service.envoyer("m.ewane@cabinet-x.cm", "Marie Ewane", "m.ewane", "Prov#Isoire42"));
    }

    @Test
    @DisplayName("le HTML échappe les valeurs")
    void htmlEchappe() {
        when(courriel.sendEmail(any(), any(), any(), any(), any())).thenReturn(NotificationChannelResult.ok("smtp", "1"));
        service.envoyer("x@y.cm", "<b>Marie</b>", "m.ewane", "a<b&c#D2e");
        verify(courriel).sendEmail(any(), any(), any(), any(),
                argThat(html -> html.contains("&lt;b&gt;Marie") && html.contains("a&lt;b&amp;c#D2e")));
    }
}

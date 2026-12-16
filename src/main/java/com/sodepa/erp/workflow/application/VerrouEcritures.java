package com.sodepa.erp.workflow.application;

import com.sodepa.erp.share.erreurs.ConflitMetierException;
import jakarta.persistence.EntityManagerFactory;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.event.service.spi.EventListenerRegistry;
import org.hibernate.event.spi.EventType;
import org.hibernate.event.spi.PreDeleteEvent;
import org.hibernate.event.spi.PreDeleteEventListener;
import org.hibernate.event.spi.PreInsertEvent;
import org.hibernate.event.spi.PreInsertEventListener;
import org.hibernate.event.spi.PreUpdateEvent;
import org.hibernate.event.spi.PreUpdateEventListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Verrou : une donnée métier ne change, depuis un écran, que par le moteur de
 * workflow, au terme de son circuit.
 *
 * <p>Toute écriture faite pendant une requête HTTP hors d'une décision du
 * moteur ({@link DecisionDuMoteur}) est comparée à la liste des écritures
 * permises : données du moteur lui-même, demandes, traces, notifications,
 * sessions, et ce que {@code sodepa.workflow.verrou.autorises} ajoute. Les
 * traitements automatiques, hors requête, ne sont pas concernés.</p>
 *
 * <p>Trois modes, par {@code sodepa.workflow.verrou.mode} :</p>
 * <ul>
 *   <li>{@code signaler} (défaut) : l'écriture passe, et elle est notée une
 *       fois par route et par objet, pour finir de tout faire passer par le
 *       moteur ;</li>
 *   <li>{@code bloquer} : l'écriture est refusée ;</li>
 *   <li>{@code inactif}.</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VerrouEcritures implements PreInsertEventListener, PreUpdateEventListener, PreDeleteEventListener {

    /** Écritures toujours permises : le moteur, ses demandes, ses traces, et la vie technique de l'application. */
    private static final List<String> PERMIS_PAR_DEFAUT = List.of(
            "com.sodepa.erp.workflow.",
            "com.sodepa.erp.share.MakerCheckerRequestEntity",
            "com.sodepa.erp.notification.",
            "com.sodepa.erp.audit.",
            // Messages, appels et réunions : des échanges entre personnes, pas des données métier.
            "com.sodepa.erp.discussions.",
            "Session", "Audit", "Trace", "Historique", "Journalisation", "Notification", "Outbox",
            "Connexion", "Jeton", "Token", "Brouillon", "Preference", "Sequence");

    private final EntityManagerFactory entityManagerFactory;

    @Value("${sodepa.workflow.verrou.mode:signaler}")
    private String mode;

    @Value("${sodepa.workflow.verrou.autorises:}")
    private List<String> autorisesEnPlus;

    private final Set<String> dejaSignales = ConcurrentHashMap.newKeySet();

    @EventListener(ApplicationReadyEvent.class)
    public void brancher() {
        if ("inactif".equalsIgnoreCase(mode)) {
            log.info("[VERROU] Verrou des écritures inactif");
            return;
        }
        EventListenerRegistry registre = entityManagerFactory.unwrap(SessionFactoryImplementor.class)
                .getServiceRegistry().getService(EventListenerRegistry.class);
        registre.appendListeners(EventType.PRE_INSERT, this);
        registre.appendListeners(EventType.PRE_UPDATE, this);
        registre.appendListeners(EventType.PRE_DELETE, this);
        log.info("[VERROU] Verrou des écritures hors circuit en mode « {} »", mode);
    }

    @Override
    public boolean onPreInsert(PreInsertEvent event) {
        controler(event.getEntity(), "création");
        return false;
    }

    @Override
    public boolean onPreUpdate(PreUpdateEvent event) {
        controler(event.getEntity(), "modification");
        return false;
    }

    @Override
    public boolean onPreDelete(PreDeleteEvent event) {
        controler(event.getEntity(), "suppression");
        return false;
    }

    void controler(Object entite, String action) {
        if (entite == null || DecisionDuMoteur.enCours()) {
            return;
        }
        HttpServletRequest requete = requeteEnCours();
        if (requete == null || permis(entite.getClass().getName())) {
            return;
        }
        String objet = entite.getClass().getSimpleName();
        String route = requete.getMethod() + " " + requete.getRequestURI()
                .replaceAll("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}", "{id}")
                .replaceAll("/\\d+(?=/|$)", "/{n}");
        MetriquesWorkflow.ecritureHorsCircuit(route, objet, action, mode);
        if ("bloquer".equalsIgnoreCase(mode)) {
            throw new ConflitMetierException("ECRITURE_HORS_CIRCUIT",
                    "Cette modification doit passer par un circuit de validation.");
        }
        if (dejaSignales.add(route + "|" + objet + "|" + action)) {
            log.warn("[VERROU] Écriture hors circuit : {} de {} par {}", action, objet, route);
        }
    }

    boolean permis(String classe) {
        String simple = classe.substring(classe.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        return permet(PERMIS_PAR_DEFAUT, classe, simple)
                || (autorisesEnPlus != null && permet(autorisesEnPlus, classe, simple));
    }

    private static boolean permet(List<String> regles, String classe, String simple) {
        for (String regle : regles) {
            if (regle == null || regle.isBlank()) {
                continue;
            }
            String r = regle.trim();
            boolean match = r.contains(".") ? classe.startsWith(r) : simple.contains(r.toLowerCase(Locale.ROOT));
            if (match) {
                return true;
            }
        }
        return false;
    }

    private static HttpServletRequest requeteEnCours() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes a ? a.getRequest() : null;
    }
}

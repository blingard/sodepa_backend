package com.sodepa.erp.tempsreel.infrastructure;

import com.sodepa.erp.authorisation.infrastructure.entities.AffectationProfilUtilisateurEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilFonctionnelEntity;
import com.sodepa.erp.authorisation.infrastructure.entities.ProfilPosteEntity;
import com.sodepa.erp.notification.infrastructure.entities.CanalNotification;
import com.sodepa.erp.notification.infrastructure.entities.NotificationEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.AffectationPosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.DelegationPouvoirEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.DerogationPermissionEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.tempsreel.application.SignauxTempsReel;
import com.sodepa.erp.tempsreel.application.Sujet;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowLanceurEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowTaskEntity;
import jakarta.annotation.PostConstruct;
import jakarta.persistence.EntityManagerFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.event.service.spi.EventListenerRegistry;
import org.hibernate.event.spi.EventType;
import org.hibernate.event.spi.PostCollectionRecreateEvent;
import org.hibernate.event.spi.PostCollectionRecreateEventListener;
import org.hibernate.event.spi.PostCollectionUpdateEvent;
import org.hibernate.event.spi.PostCollectionUpdateEventListener;
import org.hibernate.event.spi.PostDeleteEvent;
import org.hibernate.event.spi.PostDeleteEventListener;
import org.hibernate.event.spi.PostInsertEvent;
import org.hibernate.event.spi.PostInsertEventListener;
import org.hibernate.event.spi.PostUpdateEvent;
import org.hibernate.event.spi.PostUpdateEventListener;
import org.hibernate.persister.entity.EntityPersister;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Traduit ce qui s'enregistre en base en signaux pour les écrans.
 * <p>
 * Une seule écoute, au niveau d'Hibernate : les tâches et les droits changent
 * depuis des dizaines d'endroits, et aucun n'a à penser au temps réel. Elle ne
 * voit pas les mises à jour en masse (JPQL, SQL) : le code qui en fait
 * prévient lui-même.
 * </p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EcouteDesEnregistrements implements PostInsertEventListener, PostUpdateEventListener,
        PostDeleteEventListener, PostCollectionUpdateEventListener, PostCollectionRecreateEventListener {

    /** Tout ce dont dépendent les droits d'un compte, hors du compte lui-même. */
    private static final Set<Class<?>> PORTEURS_DE_DROITS = Set.of(
            AffectationPosteEntity.class, DelegationPouvoirEntity.class, DerogationPermissionEntity.class,
            ProfilPosteEntity.class, ProfilFonctionnelEntity.class, AffectationProfilUtilisateurEntity.class,
            WorkflowDefinitionEntity.class, WorkflowLanceurEntity.class);

    private final transient EntityManagerFactory base;
    private final transient SignauxTempsReel signaux;

    @PostConstruct
    void ecouter() {
        EventListenerRegistry ecoutes = base.unwrap(SessionFactoryImplementor.class).getEventListenerRegistry();
        ecoutes.appendListeners(EventType.POST_INSERT, this);
        ecoutes.appendListeners(EventType.POST_UPDATE, this);
        ecoutes.appendListeners(EventType.POST_DELETE, this);
        ecoutes.appendListeners(EventType.POST_COLLECTION_UPDATE, this);
        ecoutes.appendListeners(EventType.POST_COLLECTION_RECREATE, this);
    }

    @Override
    public void onPostInsert(PostInsertEvent evenement) {
        change(evenement.getEntity());
    }

    @Override
    public void onPostUpdate(PostUpdateEvent evenement) {
        change(evenement.getEntity());
    }

    @Override
    public void onPostDelete(PostDeleteEvent evenement) {
        change(evenement.getEntity());
    }

    /** Permissions d'un poste ou d'un profil : une liste, qui change sans que sa ligne principale change. */
    @Override
    public void onPostUpdateCollection(PostCollectionUpdateEvent evenement) {
        listeChangee(evenement.getAffectedOwnerOrNull());
    }

    @Override
    public void onPostRecreateCollection(PostCollectionRecreateEvent evenement) {
        listeChangee(evenement.getAffectedOwnerOrNull());
    }

    private void listeChangee(Object porteur) {
        if (porteur instanceof PosteEntity || porteur instanceof ProfilFonctionnelEntity) {
            signaux.prevenirTous(Sujet.DROITS);
        }
    }

    private void change(Object entite) {
        if (entite instanceof NotificationEntity notification) {
            if (notification.getCanal() == CanalNotification.IN_APP) {
                signaux.prevenir(Sujet.NOTIFICATIONS, notification.getDestinataireUtilisateurId());
            }
        } else if (entite instanceof WorkflowTaskEntity) {
            signaux.prevenirTous(Sujet.TACHES);
        } else if (entite != null && PORTEURS_DE_DROITS.contains(entite.getClass())) {
            signaux.prevenirTous(Sujet.DROITS);
        }
    }

    /** Le signal attend lui-même la validation de la transaction. */
    @Override
    public boolean requiresPostCommitHandling(EntityPersister persister) {
        return false;
    }
}

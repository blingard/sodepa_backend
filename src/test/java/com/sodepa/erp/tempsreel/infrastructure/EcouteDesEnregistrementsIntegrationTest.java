package com.sodepa.erp.tempsreel.infrastructure;

import com.sodepa.erp.notification.infrastructure.entities.CanalNotification;
import com.sodepa.erp.notification.infrastructure.entities.NotificationEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.CategorieConvention;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeUniteOrganisationnelle;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.support.PostgresIntegrationTest;
import com.sodepa.erp.tempsreel.application.SignauxTempsReel;
import com.sodepa.erp.tempsreel.application.Sujet;
import com.sodepa.erp.utils.Permissions;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@Import(EcouteDesEnregistrements.class)
class EcouteDesEnregistrementsIntegrationTest extends PostgresIntegrationTest {

    @MockitoBean
    private SignauxTempsReel signaux;
    @Autowired
    private EntityManager em;

    @Test
    @DisplayName("une notification de la cloche prévient son destinataire, un e-mail ne prévient personne")
    void notification() {
        UUID awa = UUID.randomUUID();
        em.persist(notification(awa, CanalNotification.EMAIL));
        em.flush();
        verify(signaux, never()).prevenir(any(), any());

        em.persist(notification(awa, CanalNotification.IN_APP));
        em.flush();
        verify(signaux).prevenir(Sujet.NOTIFICATIONS, awa);
    }

    @Test
    @DisplayName("ajouter une permission à un poste annonce un changement de droits")
    void permissionsDUnPoste() {
        UniteOrganisationnelleEntity unite = UniteOrganisationnelleEntity.builder().id(UUID.randomUUID()).code("TR_U")
                .intitule("Unité").typeUnite(TypeUniteOrganisationnelle.DIRECTION).materializedPath("/TR_U")
                .dateCreation(LocalDate.of(2000, 1, 1)).build();
        em.persist(unite);
        PosteEntity poste = PosteEntity.builder().id(UUID.randomUUID()).codePoste("TR_P").intitule("Poste")
                .uniteOrganisationnelle(unite).categorieConvention(CategorieConvention.CADRE_DIRIGEANT)
                .permissions(new HashSet<>()).build();
        em.persist(poste);
        em.flush();
        clearInvocations(signaux);

        poste.getPermissions().add(Permissions.CREATE_EXPRESSION);
        em.flush();
        verify(signaux, atLeastOnce()).prevenirTous(Sujet.DROITS);

        clearInvocations(signaux);
        poste.setIntitule("Autre intitulé");
        em.flush();
        verify(signaux, never()).prevenirTous(any());
    }

    private static NotificationEntity notification(UUID destinataire, CanalNotification canal) {
        return NotificationEntity.builder().canal(canal).destinataireUtilisateurId(destinataire)
                .sujet("Essai").messageCorps("Essai").typeEvenement("ESSAI").build();
    }
}

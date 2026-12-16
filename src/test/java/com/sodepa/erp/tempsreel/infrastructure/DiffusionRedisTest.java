package com.sodepa.erp.tempsreel.infrastructure;

import com.sodepa.erp.tempsreel.application.FluxOuverts;
import com.sodepa.erp.tempsreel.application.Sujet;
import com.sodepa.erp.utils.UserManagementEnginePort;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DiffusionRedisTest {

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final FluxOuverts flux = mock(FluxOuverts.class);
    private final UserManagementEnginePort droits = mock(UserManagementEnginePort.class);
    private final DiffusionRedis diffusion = new DiffusionRedis(redis, mock(RedisConnectionFactory.class), flux, droits);
    private final UUID awa = UUID.randomUUID();
    private final UUID paul = UUID.randomUUID();

    @Test
    @DisplayName("ce qu'un serveur écrit, un autre le lit : sujet et comptes, ou tous")
    void allerRetour() {
        diffusion.recevoir(DiffusionRedis.ecrire(Sujet.NOTIFICATIONS, Set.of(awa, paul)));
        verify(flux).prevenir(Sujet.NOTIFICATIONS, Set.of(awa, paul));

        diffusion.recevoir(DiffusionRedis.ecrire(Sujet.TACHES, Set.of()));
        verify(flux).prevenir(Sujet.TACHES, Set.of());
        verify(droits, never()).evictAuthCache(any());
    }

    @Test
    @DisplayName("les droits gardés en mémoire s'oublient avant que l'écran ne les relise")
    void droitsOubliesDAbord() {
        diffusion.recevoir(DiffusionRedis.ecrire(Sujet.DROITS, Set.of()));
        InOrder ordre = inOrder(droits, flux);
        ordre.verify(droits).evictAuthCache(null);
        ordre.verify(flux).prevenir(Sujet.DROITS, Set.of());
    }

    @Test
    @DisplayName("Redis absent, les écrans branchés ici sont prévenus quand même")
    void sansRedis() {
        when(redis.convertAndSend(anyString(), any())).thenThrow(new RedisConnectionFailureException("absent"));
        diffusion.diffuser(Sujet.NOTIFICATIONS, Set.of(awa));
        verify(flux).prevenir(Sujet.NOTIFICATIONS, Set.of(awa));
    }
}

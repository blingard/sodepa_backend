package com.sodepa.erp.ged.adapters.sodepa;

import com.sodepa.erp.ged.core.spi.GedDistributedLockPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collections;
import java.util.UUID;

/**
 * Adaptateur Redis du verrouillage exclusif GED (accélérateur distribué avec scripts Lua atomiques).
 * <p>
 * Toute indisponibilité Redis journalise un avertissement et bascule sans échec sur la table
 * PostgreSQL {@code ged_verrou}, source de vérité transactionnelle.
 * </p>
 */
@Component
@ConditionalOnBean(StringRedisTemplate.class)
@RequiredArgsConstructor
@Slf4j
public class RedisGedDistributedLockAdapter implements GedDistributedLockPort {

    private static final String KEY_PREFIX = "ged:lock:";

    private static final DefaultRedisScript<Long> REFRESH_SCRIPT = createScript(
            "if redis.call('get', KEYS[1]) == ARGV[1] then " +
                    "return redis.call('pexpire', KEYS[1], tonumber(ARGV[2])) " +
                    "else return 0 end"
    );

    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = createScript(
            "if redis.call('get', KEYS[1]) == ARGV[1] then " +
                    "return redis.call('del', KEYS[1]) " +
                    "else return 0 end"
    );

    private final StringRedisTemplate redisTemplate;

    @Override
    public boolean tryAcquire(UUID documentId, String lockToken, Duration ttl) {
        if (documentId == null || lockToken == null || lockToken.isBlank() || ttl == null) {
            return false;
        }
        try {
            Boolean ok = redisTemplate.opsForValue().setIfAbsent(redisKey(documentId), lockToken, ttl);
            return Boolean.TRUE.equals(ok);
        } catch (RuntimeException ex) {
            log.warn("Repli PostgreSQL pour tryAcquire du verrou GED {} : {}", documentId, ex.getMessage());
            return true;
        }
    }

    @Override
    public boolean refresh(UUID documentId, String lockToken, Duration ttl) {
        if (documentId == null || lockToken == null || lockToken.isBlank() || ttl == null) {
            return false;
        }
        try {
            Long updated = redisTemplate.execute(
                    REFRESH_SCRIPT,
                    Collections.singletonList(redisKey(documentId)),
                    lockToken,
                    String.valueOf(Math.max(1000L, ttl.toMillis()))
            );
            return Long.valueOf(1L).equals(updated);
        } catch (RuntimeException ex) {
            log.warn("Repli PostgreSQL pour refresh du verrou GED {} : {}", documentId, ex.getMessage());
            return true;
        }
    }

    @Override
    public boolean release(UUID documentId, String lockToken) {
        if (documentId == null || lockToken == null || lockToken.isBlank()) {
            return false;
        }
        try {
            Long deleted = redisTemplate.execute(
                    RELEASE_SCRIPT,
                    Collections.singletonList(redisKey(documentId)),
                    lockToken
            );
            return Long.valueOf(1L).equals(deleted);
        } catch (RuntimeException ex) {
            log.warn("Repli PostgreSQL pour release du verrou GED {} : {}", documentId, ex.getMessage());
            return true;
        }
    }

    @Override
    public void forceRelease(UUID documentId) {
        if (documentId == null) {
            return;
        }
        try {
            redisTemplate.delete(redisKey(documentId));
        } catch (RuntimeException ex) {
            log.warn("Repli PostgreSQL pour forceRelease du verrou GED {} : {}", documentId, ex.getMessage());
        }
    }

    private static String redisKey(UUID documentId) {
        return KEY_PREFIX + documentId;
    }

    private static DefaultRedisScript<Long> createScript(String lua) {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptText(lua);
        script.setResultType(Long.class);
        return script;
    }
}

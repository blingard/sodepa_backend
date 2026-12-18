package com.sodepa.erp.fiscalite.infrastructure.adapter.regles;

import com.sodepa.erp.fiscalite.infrastructure.entities.RegimeFiscalEntity;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleSimple;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;

import static com.sodepa.erp.share.doublons.RegleSimple.vide;
import static com.sodepa.erp.share.doublons.RequetesDoublon.colonnes;
import static com.sodepa.erp.share.doublons.RequetesDoublon.parCle;

/**
 * Création d'un régime fiscal, sous circuit. Son code (REEL, SIMPLIFIE…) se
 * saisit, car les tiers et la simulation fiscale le nomment ; il est unique
 * en base : doublon certain. Le taux AIR est borné entre 0 et 100 %.
 */
@Configuration
public class ReglesCreationFiscalite {

    public static final String REGIME_FISCAL = "REGIME_FISCAL";

    private final JdbcTemplate jdbc;

    public ReglesCreationFiscalite(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Bean
    public RegleSimple<RegimeFiscalEntity> regleCreationRegimeFiscal() {
        return new RegleSimple<>(REGIME_FISCAL, RegimeFiscalEntity.class,
                (f, c) -> {
                    obligatoire(c, "code", f.getCode(), "Le code du régime est obligatoire.");
                    obligatoire(c, "libelle", f.getLibelle(), "Le libellé du régime est obligatoire.");
                    if (f.getTauxAirApplicable() == null) {
                        c.refuser("tauxAirApplicable", "CHAMP_OBLIGATOIRE", "Le taux AIR applicable est obligatoire.");
                    } else if (f.getTauxAirApplicable().compareTo(BigDecimal.ZERO) < 0
                            || f.getTauxAirApplicable().compareTo(BigDecimal.valueOf(100)) > 0) {
                        c.refuser("tauxAirApplicable", "VALEUR_INVALIDE", "Le taux AIR applicable doit être compris entre 0 et 100 %.");
                    }
                },
                f -> vide(f.getCode()) ? null : CleDoublon.certaine("code", "code de régime", CleMetier.de(f.getCode())),
                parCle(jdbc, "ref_fiscalite_regimes", "code || ' — ' || libelle", colonnes("code")));
    }

    private static void obligatoire(Constats c, String champ, String valeur, String message) {
        if (vide(valeur)) {
            c.refuser(champ, "CHAMP_OBLIGATOIRE", message);
        }
    }
}

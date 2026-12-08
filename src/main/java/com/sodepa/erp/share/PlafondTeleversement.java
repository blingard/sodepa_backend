package com.sodepa.erp.share;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;

/**
 * Aligne le plafond du contrôle de contenu des fichiers
 * ({@link FileUploadSecurityValidator}) sur la limite d'envoi de Spring.
 *
 * <p>Une seule variable règle les deux, {@code MULTIPART_MAX_FILE_SIZE} : la
 * relever au-delà de 20 Mo laissait Spring accepter un fichier que le contrôle
 * refusait ensuite, car son plafond était écrit en dur (#223).</p>
 */
@Component
public class PlafondTeleversement {

    public PlafondTeleversement(@Value("${spring.servlet.multipart.max-file-size:20MB}") DataSize plafond) {
        FileUploadSecurityValidator.definirPlafond(plafond.toBytes());
    }
}

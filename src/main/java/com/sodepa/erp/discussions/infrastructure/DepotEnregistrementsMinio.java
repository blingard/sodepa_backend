package com.sodepa.erp.discussions.infrastructure;

import com.sodepa.erp.discussions.application.DepotEnregistrements;
import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import io.minio.RemoveObjectArgs;
import io.minio.StatObjectArgs;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.InputStream;

/** L'espace où l'enregistreur dépose. Il n'a accès qu'à celui-là, et seulement pour y écrire. */
@Slf4j
@Component
public class DepotEnregistrementsMinio implements DepotEnregistrements {

    private final MinioClient minio;
    private final String espace;

    public DepotEnregistrementsMinio(MinioClient minio,
                                     @Value("${sodepa.visio.espace-depot:sodepa-visio}") String espace) {
        this.minio = minio;
        this.espace = espace;
    }

    @Override
    public long taille(String cle) {
        try {
            return minio.statObject(StatObjectArgs.builder().bucket(espace).object(cle).build()).size();
        } catch (Exception e) {
            throw new IllegalStateException("Capture introuvable : " + cle, e);
        }
    }

    @Override
    public InputStream ouvrir(String cle) {
        try {
            return minio.getObject(GetObjectArgs.builder().bucket(espace).object(cle).build());
        } catch (Exception e) {
            throw new IllegalStateException("Capture illisible : " + cle, e);
        }
    }

    @Override
    public void supprimer(String cle) {
        try {
            minio.removeObject(RemoveObjectArgs.builder().bucket(espace).object(cle).build());
        } catch (Exception e) {
            log.warn("Capture {} non effacée du dépôt : {}", cle, e.getMessage());
        }
    }
}

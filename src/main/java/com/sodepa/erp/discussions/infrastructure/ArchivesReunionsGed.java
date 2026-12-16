package com.sodepa.erp.discussions.infrastructure;

import com.sodepa.erp.discussions.application.ArchivesReunions;
import com.sodepa.erp.ged.adapters.sodepa.SodepaGedReunionsBridge;
import com.sodepa.erp.ged.adapters.sodepa.SodepaGedReunionsBridge.Lecture;
import com.sodepa.erp.ged.adapters.sodepa.SodepaGedReunionsBridge.Nature;
import com.sodepa.erp.ged.adapters.sodepa.SodepaGedReunionsBridge.Piece;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** La GED de l'ERP, vue des réunions. */
@Component
@RequiredArgsConstructor
public class ArchivesReunionsGed implements ArchivesReunions {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH)
            .withZone(ZoneId.of("Africa/Douala"));

    private final SodepaGedReunionsBridge ged;

    @Override
    public UUID rangerVideo(Dossier dossier, InputStream video, long taille) {
        return ged.ranger(piece(Nature.VIDEO, "Enregistrement", dossier), video, taille);
    }

    @Override
    public UUID rangerTexte(Dossier dossier, byte[] docx) {
        return ged.ranger(piece(Nature.RETRANSCRIPTION, "Retranscription", dossier), new ByteArrayInputStream(docx),
                docx.length);
    }

    private static Piece piece(Nature nature, String quoi, Dossier d) {
        return new Piece(nature, quoi + " — " + d.sujet() + ", " + DATE.format(d.debut()), null, d.enregistrement(),
                d.reunion(), d.organisateur(), d.invites());
    }

    @Override
    public Optional<Fichier> ouvrir(UUID document) {
        return ged.ouvrir(document, null).map(this::fichier);
    }

    @Override
    public Optional<Fichier> relire(UUID document) {
        return ged.relire(document).map(this::fichier);
    }

    private Fichier fichier(Lecture lecture) {
        return new Fichier(lecture.nomFichier(), lecture.mime(), lecture.taille(),
                (debut, longueur) -> ged.flux(lecture, debut, longueur));
    }
}

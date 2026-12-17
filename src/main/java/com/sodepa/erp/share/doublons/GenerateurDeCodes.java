package com.sodepa.erp.share.doublons;

import com.sodepa.erp.share.CodeSequenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.function.LongSupplier;

/**
 * Attribue le code d'une entité au moment où elle est réellement créée, en fin
 * de circuit : {@code PRÉFIXE-AAAA-NNNN}, d'une séquence en base. Une demande
 * rejetée ne consomme donc aucun numéro, et le numéro ne change plus entre la
 * soumission et la création.
 */
@Service
@RequiredArgsConstructor
public class GenerateurDeCodes {

    private final CodeSequenceService sequences;

    /**
     * @param prefixe  préfixe du type (ex. {@code BQ})
     * @param sequence séquence PostgreSQL ({@code seq_code_…})
     * @param existants nombre de fiches déjà présentes : la séquence ne repart jamais en dessous
     */
    public String attribuer(String prefixe, String sequence, LongSupplier existants) {
        return attribuer(prefixe, sequence, existants, LocalDate.now(), 4);
    }

    /**
     * @param date     date qui donne l'année du code
     * @param chiffres nombre minimal de chiffres du rang
     */
    public String attribuer(String prefixe, String sequence, LongSupplier existants, LocalDate date, int chiffres) {
        long rang = CodeSequenceService.nextOrCount(sequences, sequence, existants);
        return String.format("%s-%d-%0" + chiffres + "d", prefixe, (date != null ? date : LocalDate.now()).getYear(), rang);
    }
}

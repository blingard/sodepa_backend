package com.sodepa.erp.budgetaire.commun.export;

import com.sodepa.erp.budgetaire.BudgetaireConfiguration;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.utils.PageRecord;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Liste d'un écran du budget en Excel ou en PDF (CT-BUD-08), avec ses filtres,
 * sa date d'édition et son éditeur : le fichier se lit loin de l'écran qui l'a
 * produit.
 *
 * <p>
 * La liste est relue page après page par l'adaptateur de l'écran : l'export en
 * a l'ordre, le périmètre et l'habilitation, et ne peut pas en montrer davantage.
 * </p>
 */
@Component
@RequiredArgsConstructor
public class ExportListe {

    /** Au-delà, un PDF ne se lit plus et sa mise en page occupe le serveur : un filtre, ou Excel, est demandé. */
    static final int LIGNES_MAX_PDF = 5_000;
    /** Un classeur se trie et se filtre : il porte le budget entier, même détaillé par tâche et par nature (#278). */
    static final int LIGNES_MAX_EXCEL = 25_000;
    private static final int PAGE = 100;
    private static final DateTimeFormatter EDITION = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final CircuitReferentielBudgetaire circuit;
    private final ExportTableaux export;
    private final Clock horloge;

    /**
     * @param nom      début du nom du fichier, sans espace ni accent
     * @param contexte lignes affichées sous le titre : filtres, périmètre
     * @param lecture  lit une page de la liste, telle que l'écran la lit
     */
    public <T> FichierExport exporter(String nom, String titre, FormatExport format, List<Colonne<T>> colonnes,
                                      List<String> contexte, Function<Pageable, PageRecord<T>> lecture) {
        exigerFormat(format);
        return exporter(nom, titre, format, colonnes, contexte, toutes(lecture, format));
    }

    /** Même fichier pour un tableau déjà lu en entier. */
    public <T> FichierExport exporter(String nom, String titre, FormatExport format, List<Colonne<T>> colonnes,
                                      List<String> contexte, List<T> elements) {
        exigerFormat(format);
        List<String> entete = new ArrayList<>(contexte);
        entete.add(elements.size() + " ligne(s) · " + edition());
        return exporter(nom, format, List.of(tableau(titre, entete, colonnes, elements)));
    }

    /** Un seul fichier pour plusieurs tableaux : une feuille chacun en Excel, à la suite en PDF. */
    public FichierExport exporter(String nom, FormatExport format, List<TableauExport> tableaux) {
        exigerFormat(format);
        return new FichierExport(nom + "-" + maintenant().toLocalDate() + "." + format.extension(), format.typeMime(),
                export.produire(tableaux, format));
    }

    public static <T> TableauExport tableau(String titre, List<String> contexte, List<Colonne<T>> colonnes,
                                            List<T> elements) {
        List<List<Object>> lignes = new ArrayList<>();
        for (T element : elements) {
            // Une cellule peut être vide : List.of la refuserait.
            lignes.add(colonnes.stream().map(c -> c.valeur().apply(element)).collect(Collectors.toList()));
        }
        return new TableauExport(titre, contexte, colonnes.stream().map(Colonne::entete).toList(), lignes);
    }

    /** « Édité le 30/11/2026 10:00 par Aline Mbarga ». */
    public String edition() {
        return "Édité le " + EDITION.format(maintenant()) + " par " + circuit.nomDeLEditeur();
    }

    private LocalDateTime maintenant() {
        return LocalDateTime.ofInstant(horloge.instant(), BudgetaireConfiguration.FUSEAU_SODEPA);
    }

    private static void exigerFormat(FormatExport format) {
        if (format == null) {
            throw new RequeteInvalideException("FORMAT_OBLIGATOIRE", "Indiquez le format de l'export : XLSX ou PDF.");
        }
    }

    private static <T> List<T> toutes(Function<Pageable, PageRecord<T>> lecture, FormatExport format) {
        int maximum = format == FormatExport.XLSX ? LIGNES_MAX_EXCEL : LIGNES_MAX_PDF;
        List<T> resultat = new ArrayList<>();
        PageRecord<T> page;
        int numero = 0;
        do {
            page = lecture.apply(PageRequest.of(numero++, PAGE));
            if (page.totalElements() > maximum) {
                throw new RequeteInvalideException("EXPORT_TROP_GRAND", format == FormatExport.XLSX
                        ? "Cette liste compte plus de 25 000 lignes : ajoutez un filtre avant de l'exporter."
                        : "Cette liste compte plus de 5 000 lignes, trop pour un PDF : exportez-la en Excel, ou ajoutez "
                        + "un filtre.");
            }
            resultat.addAll(page.content());
        } while (!page.last());
        return resultat;
    }
}

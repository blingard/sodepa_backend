package com.sodepa.erp.budgetaire.importation.infrastructure.lecture;

import com.sodepa.erp.budgetaire.commun.excel.FeuillesModele;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.NatureBudgetaireEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.repo.NatureBudgetaireRepository;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo.ElementProgrammatiqueRepository;
import com.sodepa.erp.budgetaire.source.infrastructure.entities.SourceFinancementEntity;
import com.sodepa.erp.budgetaire.source.infrastructure.repo.SourceFinancementRepository;
import com.sodepa.erp.budgetaire.structure.infrastructure.repo.StructureBudgetaireRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.CompteEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.CompteRepository;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Modèle d'import du budget (US-BUD-111) : l'onglet Budget à remplir, les
 * référentiels actifs du jour en listes de choix, et une synthèse calculée par
 * Excel, à rapprocher de l'aperçu de l'ERP.
 */
@Component
@RequiredArgsConstructor
public class ModeleBudgetExcel {

    private static final String[] LISEZ_MOI = {
            "Modèle d'import du budget",
            "",
            "Onglet « Budget » : une ligne par combinaison structure × élément × nature.",
            "• Code structure : code de l'unité (onglet « Structures »).",
            "• Code élément : une tâche, ou une activité sans tâche (onglet « Éléments »).",
            "• Code nature : code de la nature, ou son compte comptable s'il n'en porte qu'une (onglet « Natures »).",
            "• Code source : obligatoire pour une dépense, facultatif pour une recette (onglet « Sources »).",
            "• Crédit : entier positif, en FCFA, sans décimale.",
            "• Section : calculée, à ne pas saisir.",
            "",
            "L'exercice se choisit dans l'écran d'import. Une seule erreur bloque tout le fichier ; rien n'est créé "
                    + "avant la validation par un second utilisateur.",
            "Un import ajoute des lignes : une combinaison déjà budgétée est refusée.",
    };

    private final StructureBudgetaireRepository structureRepository;
    private final UniteOrganisationnelleRepository uniteRepository;
    private final ElementProgrammatiqueRepository elementRepository;
    private final NatureBudgetaireRepository natureRepository;
    private final CompteRepository compteRepository;
    private final SourceFinancementRepository sourceRepository;

    public byte[] produire() {
        try (XSSFWorkbook classeur = new XSSFWorkbook(); ByteArrayOutputStream sortie = new ByteArrayOutputStream()) {
            CellStyle entete = FeuillesModele.styleEntete(classeur);
            CellStyle texte = classeur.createCellStyle();
            texte.setDataFormat(classeur.createDataFormat().getFormat("@"));
            CellStyle montant = classeur.createCellStyle();
            montant.setDataFormat(classeur.createDataFormat().getFormat("#,##0"));

            Sheet lisezMoi = classeur.createSheet("Lisez-moi");
            for (int i = 0; i < LISEZ_MOI.length; i++) {
                lisezMoi.createRow(i).createCell(0).setCellValue(LISEZ_MOI[i]);
            }
            lisezMoi.setColumnWidth(0, 120 * 256);

            Sheet budget = classeur.createSheet(LecteurBudgetExcel.ONGLET);
            List<String> titres = new ArrayList<>(LecteurBudgetExcel.COLONNES);
            titres.add("Section (calculée)");
            FeuillesModele.entetes(budget, titres, entete, new int[]{20, 22, 18, 18, 18, 40, 20});
            FeuillesModele.formatTexte(budget, new int[]{0, 1, 2, 3}, texte);
            budget.setDefaultColumnStyle(4, montant);
            for (int r = 1; r <= FeuillesModele.LIGNES_PREPAREES; r++) {
                budget.createRow(r).createCell(6).setCellFormula("IF(C" + (r + 1) + "=\"\",\"\",IFERROR(VLOOKUP(C" + (r + 1)
                        + ",Natures!$A:$C,3,FALSE),\"nature inconnue\"))");
            }

            int structures = referentiel(classeur, "Structures", List.of("Code", "Intitulé"), structures(), entete, texte);
            int elements = referentiel(classeur, "Éléments", List.of("Code", "Libellé"), elements(), entete, texte);
            int natures = referentiel(classeur, "Natures", List.of("Code", "Libellé", "Section", "Sens", "Compte"),
                    natures(), entete, texte);
            int sources = referentiel(classeur, "Sources", List.of("Code", "Libellé"), sources(), entete, texte);
            FeuillesModele.listeDepuisOnglet(budget, 0, "Structures", structures);
            FeuillesModele.listeDepuisOnglet(budget, 1, "Éléments", elements);
            FeuillesModele.listeDepuisOnglet(budget, 2, "Natures", natures);
            FeuillesModele.listeDepuisOnglet(budget, 3, "Sources", sources);
            synthese(classeur, entete, montant);

            classeur.setActiveSheet(1);
            classeur.write(sortie);
            return sortie.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Le modèle d'import du budget n'a pas pu être produit.", e);
        }
    }

    private static int referentiel(XSSFWorkbook classeur, String nom, List<String> titres, List<String[]> valeurs,
                                   CellStyle entete, CellStyle texte) {
        Sheet onglet = classeur.createSheet(nom);
        int[] largeurs = new int[titres.size()];
        Arrays.fill(largeurs, 22);
        largeurs[1] = 60;
        FeuillesModele.entetes(onglet, titres, entete, largeurs);
        int r = 1;
        for (String[] ligne : valeurs) {
            Row row = onglet.createRow(r++);
            for (int c = 0; c < ligne.length; c++) {
                row.createCell(c).setCellValue(ligne[c]);
            }
        }
        FeuillesModele.formatTexte(onglet, new int[]{0}, texte);
        return valeurs.size();
    }

    private static void synthese(XSSFWorkbook classeur, CellStyle entete, CellStyle montant) {
        Sheet onglet = classeur.createSheet("Synthèse");
        FeuillesModele.entetes(onglet, List.of("Section", "Nombre de lignes", "Total (FCFA)"), entete, new int[]{24, 18, 22});
        int derniere = FeuillesModele.LIGNES_PREPAREES + 1;
        int r = 1;
        for (SectionBudgetaire section : SectionBudgetaire.values()) {
            Row row = onglet.createRow(r++);
            row.createCell(0).setCellValue(section.name());
            row.createCell(1).setCellFormula("COUNTIF(Budget!$G$2:$G$" + derniere + ",A" + r + ")");
            row.createCell(2).setCellFormula("SUMIF(Budget!$G$2:$G$" + derniere + ",A" + r + ",Budget!$E$2:$E$" + derniere + ")");
            row.getCell(2).setCellStyle(montant);
        }
    }

    private List<String[]> structures() {
        Map<UUID, UniteOrganisationnelleEntity> unites = uniteRepository.findAll().stream()
                .collect(Collectors.toMap(UniteOrganisationnelleEntity::getId, Function.identity()));
        return tries(structureRepository.findAllByActifTrue().stream().map(s -> unites.get(s.getUniteId()))
                .filter(Objects::nonNull).map(u -> new String[]{u.getCode(), u.getIntitule()}));
    }

    /** Éléments actifs sans subdivision active : les seuls qui portent un crédit. */
    private List<String[]> elements() {
        List<ElementProgrammatiqueEntity> actifs = elementRepository.findAll().stream()
                .filter(ElementProgrammatiqueEntity::isActif).toList();
        Set<UUID> detailles = actifs.stream().map(ElementProgrammatiqueEntity::getParentId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        return tries(actifs.stream().filter(e -> !detailles.contains(e.getId()))
                .map(e -> new String[]{e.getCode(), e.getLibelle()}));
    }

    private List<String[]> natures() {
        List<NatureBudgetaireEntity> actives = natureRepository.findAll().stream().filter(NatureBudgetaireEntity::isActif).toList();
        Map<UUID, String> comptes = compteRepository.findAllById(actives.stream().map(NatureBudgetaireEntity::getCompteId)
                .filter(Objects::nonNull).toList()).stream().collect(Collectors.toMap(CompteEntity::getId, CompteEntity::getCode));
        return tries(actives.stream().map(n -> new String[]{n.getCode(), n.getLibelle(), n.getSection().name(),
                n.getSens().name(), comptes.getOrDefault(n.getCompteId(), "")}));
    }

    private List<String[]> sources() {
        return tries(sourceRepository.findAll().stream().filter(SourceFinancementEntity::isActif)
                .map(s -> new String[]{s.getCode(), s.getLibelle()}));
    }

    private static List<String[]> tries(Stream<String[]> lignes) {
        return lignes.sorted(Comparator.comparing(l -> l[0])).toList();
    }
}

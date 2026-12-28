package com.sodepa.erp.budgetaire.parametre.infrastructure.entities;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Catalogue des seuils et paramètres (spécification budgétaire § 8, F-BUD-028).
 *
 * <p>
 * Le catalogue est fixé par le code, et seules les valeurs se paramètrent :
 * chaque paramètre est lu par un module précis (procédure d'achat, alertes,
 * réallocation…), et un paramètre ajouté depuis l'écran ne serait lu par
 * personne. Les valeurs, elles, vivent en base avec leur date d'effet
 * ({@code budget_parametre_valeur}), et les valeurs initiales y sont semées
 * par le changelog 37.0.
 * </p>
 *
 * <p>
 * Les délais du chronogramme d'élaboration ([PB § 4.2], H-05) n'y figurent
 * pas encore : la procédure ne les chiffre pas, ils viendront avec le lot B5.
 * </p>
 */
public enum CodeParametre {

    // Tranches d'achat : chaque seuil est le montant à partir duquel la procédure s'applique.
    ACHAT_TROIS_PRO_FORMA("Seuil des trois pro forma, bon d'engagement seul", UniteParametre.FCFA,
            DomaineParametre.ACHATS, GroupeOrdonne.SEUILS_ACHAT, "[PM]"),
    ACHAT_BON_COMMANDE("Seuil du bon de commande, fournisseurs agréés", UniteParametre.FCFA,
            DomaineParametre.ACHATS, GroupeOrdonne.SEUILS_ACHAT, "[PM 1.2]"),
    ACHAT_LETTRE_COMMANDE("Seuil de la lettre commande", UniteParametre.FCFA,
            DomaineParametre.ACHATS, GroupeOrdonne.SEUILS_ACHAT, "[PM 1.2]"),
    ACHAT_MARCHE("Seuil du marché", UniteParametre.FCFA,
            DomaineParametre.ACHATS, GroupeOrdonne.SEUILS_ACHAT, "[PM 1.2]"),
    BON_COMMANDE_DELAI_EXECUTION("Délai d'exécution d'un bon de commande", UniteParametre.MOIS,
            DomaineParametre.ACHATS, null, "[PM]"),
    BON_COMMANDE_DELAI_MISE_EN_DEMEURE("Délai de mise en demeure d'un fournisseur", UniteParametre.JOURS,
            DomaineParametre.ACHATS, null, "[PM]"),

    CAISSE_B_PLAFOND_APPROVISIONNEMENT("Plafond d'approvisionnement de la caisse B", UniteParametre.FCFA,
            DomaineParametre.TRESORERIE, null, "[PF]"),

    AVANCE_MISSION_TAUX("Avance de mission", UniteParametre.POURCENT,
            DomaineParametre.MISSIONS, null, "[PSP]"),

    /** Du crédit initial de la ligne source, cumulé sur l'exercice (H-23, à confirmer par Q-23). */
    REALLOCATION_SEUIL_SIMPLE("Seuil de réallocation simple, en part du crédit initial de la ligne source "
            + "cumulée sur l'exercice", UniteParametre.POURCENT, DomaineParametre.BUDGET, null, "[PB III 3 g], H-23"),
    // Table de décision des réallocations (RG-BUD-018) : le plus haut niveau des critères remplis s'applique.
    REALLOCATION_NIVEAU_DEPASSEMENT("Réallocation : niveau au-delà du seuil de réallocation simple",
            UniteParametre.NIVEAU, DomaineParametre.BUDGET, null, "[PB III 3 g], H-22"),
    REALLOCATION_NIVEAU_STRUCTURES("Réallocation : niveau entre deux structures", UniteParametre.NIVEAU,
            DomaineParametre.BUDGET, null, "[PB III 3 g], H-22"),
    REALLOCATION_NIVEAU_INVESTISSEMENT("Réallocation : niveau si une ligne d'investissement est touchée",
            UniteParametre.NIVEAU, DomaineParametre.BUDGET, null, "[PB III 3 g], H-22"),
    REALLOCATION_NIVEAU_DETTE("Réallocation : niveau si l'endettement est touché", UniteParametre.NIVEAU,
            DomaineParametre.BUDGET, null, "[PB III 3 g], H-22"),
    REALLOCATION_NIVEAU_SUBVENTION("Réallocation : niveau si une subvention ou un financement extérieur est touché",
            UniteParametre.NIVEAU, DomaineParametre.BUDGET, null, "[PB III 3 g], H-22"),
    REALLOCATION_NIVEAU_PERFORMANCE("Réallocation : niveau si le plan de performance (PPA) est touché",
            UniteParametre.NIVEAU, DomaineParametre.BUDGET, null, "[PB III 3 g], H-22"),
    REALLOCATION_NIVEAU_EQUILIBRE("Réallocation : niveau si l'équilibre général du budget est touché",
            UniteParametre.NIVEAU, DomaineParametre.BUDGET, null, "[PB III 3 g], H-22"),
    REALLOCATION_DELAI_COMITE("Délai d'avis du comité de réallocation", UniteParametre.JOURS_OUVRES,
            DomaineParametre.BUDGET, null, "Proposition, H-26"),
    /** Au-delà, l'état consolidé signale la ligne : la procédure met en garde contre les modifications répétées. */
    REALLOCATION_ALERTE_REPETITION("Nombre de réallocations d'une même ligne au-delà duquel elle est signalée",
            UniteParametre.NOMBRE, DomaineParametre.BUDGET, null, "[PB III 3 f] (proposition)"),
    ALERTE_CONSOMMATION_PREMIERE("Première alerte de consommation d'une ligne", UniteParametre.POURCENT,
            DomaineParametre.BUDGET, GroupeOrdonne.ALERTES_CONSOMMATION, "[JP] (proposition)"),
    ALERTE_CONSOMMATION_SECONDE("Seconde alerte de consommation d'une ligne", UniteParametre.POURCENT,
            DomaineParametre.BUDGET, GroupeOrdonne.ALERTES_CONSOMMATION, "[JP] (proposition)"),
    /** Une ligne qui a engagé moins que cette part de son crédit au prorata des mois écoulés est à expliquer. */
    ECART_SEUIL_ECONOMIE("Seuil d'économie à expliquer, en part du crédit au prorata des mois écoulés",
            UniteParametre.POURCENT, DomaineParametre.BUDGET, null, "[PB III 2] (proposition)"),
    RAPPORT_MENSUEL_UNITES_JOUR("Jour de remise du rapport mensuel des unités", UniteParametre.JOUR_DU_MOIS,
            DomaineParametre.BUDGET, GroupeOrdonne.RAPPORTS_MENSUELS, "[PB III 2]"),
    RAPPORT_MENSUEL_SODEPA_JOUR("Jour de remise du rapport mensuel de la SODEPA", UniteParametre.JOUR_DU_MOIS,
            DomaineParametre.BUDGET, GroupeOrdonne.RAPPORTS_MENSUELS, "[PB III 2]"),

    ARCHIVAGE_SUPPORTS_COMMANDE("Durée d'archivage des bons de commande, lettres commandes et marchés",
            UniteParametre.ANNEES, DomaineParametre.ARCHIVES, null, "[PM 1.2]");

    /**
     * Paramètres dont les valeurs doivent rester strictement croissantes, à
     * toute date, dans l'ordre de déclaration : une tranche d'achat qui
     * commencerait avant la précédente, ou une seconde alerte plus basse que
     * la première, n'auraient pas de sens.
     */
    public enum GroupeOrdonne {
        SEUILS_ACHAT("Les seuils d'achat"),
        ALERTES_CONSOMMATION("Les alertes de consommation"),
        RAPPORTS_MENSUELS("Les jours de remise des rapports mensuels");

        private final String libelle;

        GroupeOrdonne(String libelle) {
            this.libelle = libelle;
        }

        public String libelle() {
            return libelle;
        }

        /** Les paramètres du groupe, dans l'ordre où leurs valeurs doivent croître. */
        public List<CodeParametre> membres() {
            return Arrays.stream(CodeParametre.values()).filter(c -> c.groupe == this).toList();
        }
    }

    private final String libelle;
    private final UniteParametre unite;
    private final DomaineParametre domaine;
    private final GroupeOrdonne groupe;
    private final String source;

    CodeParametre(String libelle, UniteParametre unite, DomaineParametre domaine, GroupeOrdonne groupe,
                  String source) {
        this.libelle = libelle;
        this.unite = unite;
        this.domaine = domaine;
        this.groupe = groupe;
        this.source = source;
    }

    public String libelle() {
        return libelle;
    }

    public UniteParametre unite() {
        return unite;
    }

    public DomaineParametre domaine() {
        return domaine;
    }

    /** Groupe ordonné du paramètre, ou {@code null}. */
    public GroupeOrdonne groupe() {
        return groupe;
    }

    /** Texte réglementaire d'où vient la valeur initiale (sigles de la spécification § 1). */
    public String source() {
        return source;
    }

    /** Code lu dans une URL, sans tenir compte de la casse. */
    public static Optional<CodeParametre> depuis(String code) {
        if (code == null) {
            return Optional.empty();
        }
        String normalise = code.strip().toUpperCase(Locale.ROOT);
        return Arrays.stream(values()).filter(c -> c.name().equals(normalise)).findFirst();
    }
}

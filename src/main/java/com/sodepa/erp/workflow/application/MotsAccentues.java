package com.sodepa.erp.workflow.application;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Accents que les noms Java ne portent pas, pour les libellés fabriqués
 * depuis les noms de champs : « dateEcheance » → « Date échéance » ; sigles
 * en capitales (« montantTtc » → « Montant TTC »).
 *
 * <p>Chaque mot se déclare une fois, accentué ; sa forme sans accent s'en
 * déduit. Le pluriel en « s » suit le singulier (« pièces »). Les mots dont la
 * forme sans accent a un autre sens (« a » / « à », « ou » / « où »,
 * « côte », « réglé » à côté de « règle », « liquide », « valide »…) n'y
 * figurent pas : le champ porte alors son libellé
 * ({@link com.sodepa.erp.workflow.application.creation.LibelleChamp}).</p>
 *
 * <p>{@code LibellesFormulairesEtapeTest} parcourt tous les formulaires
 * d'étape et échoue sur un mot resté sans accent.</p>
 */
public final class MotsAccentues {

    /** Mots accentués usuels des formulaires, en minuscules. */
    private static final String MOTS = """
            accès accordé activité affecté affectée agréé agrément âge ancienneté année approuvé associé autorisé
            bénéficiaire bétail boîte budgétaire
            catégorie célibataire chèque clé clôture comptabilité concerné conformité contrôle coût créance
            crédit cumulé
            début débit déblocage décès décision déductible définitif définitive délai délégant délégataire
            délégation délégué demandée département dépense dépôt dernière désactivation désignation détail diplôme
            données durée
            échéance échéancier échelle échelon école écart écornage écriture effectué élément élevage
            électronique éligibilité émetteur employé engagé entrée équipe espèce estimé établi établie
            établissement étape état étranger étrangère évaluation événement exécutoire exécution expéditeur
            fréquence
            général générale génisse géographique
            hiérarchie hiérarchique
            identité incompatibilité indemnité intérêt intitulé
            journée justifié
            libellé
            matière médical médicale mère métier modèle
            nationalité née numéro
            opérateur opération opérationnel opérationnelle
            paramètre pâturage père période périodicité pesée pièce première prénom prêt prévision
            prévisionnel prévisionnelle prévu prévue priorité procédure procès propriétaire propriété
            qualité quantité
            rattaché réalisé réalisée réapprovisionnement réception reçu réel réelle référence réforme régie
            régime région règle règlement rémunération résiduel résiduelle résolution résultat rôle
            santé sécurité siège société spécialité spécification spécifique supérieur système
            téléphone température thème trésorerie
            unité
            validée validité véhicule vétérinaire vêlage
            """;

    /** Sigles et abréviations des noms Java, rendus tels qu'on les écrit. */
    private static final Map<String, String> ABREGES = Map.ofEntries(
            Map.entry("ca", "CA"), Map.entry("cipm", "CIPM"), Map.entry("cnps", "CNPS"), Map.entry("daf", "DAF"),
            Map.entry("dg", "DG"), Map.entry("fcfa", "FCFA"), Map.entry("ht", "HT"), Map.entry("iam", "IAM"),
            Map.entry("id", "ID"), Map.entry("mfa", "MFA"), Map.entry("pv", "PV"), Map.entry("rccm", "RCCM"),
            Map.entry("rib", "RIB"), Map.entry("sod", "SoD"), Map.entry("sodepa", "SODEPA"),
            Map.entry("ttc", "TTC"), Map.entry("tva", "TVA"), Map.entry("ref", "réf."),
            Map.entry("approv", "approvisionnement"));


    private static final Map<String, String> PAR_FORME_SANS_ACCENT = Arrays.stream(MOTS.trim().split("\\s+"))
            .filter(mot -> !mot.equals(sansAccent(mot)))
            .collect(Collectors.toUnmodifiableMap(MotsAccentues::sansAccent, Function.identity()));

    private MotsAccentues() {
    }

    /** Mots en minuscules séparés par des espaces, accentués quand le dictionnaire les connaît. */
    public static String accentuer(String mots) {
        return Arrays.stream(mots.split(" ", -1))
                .map(MotsAccentues::accentuerMot)
                .collect(Collectors.joining(" "));
    }

    /** Forme sans accent des mots connus, vers leur forme accentuée. */
    public static Map<String, String> dictionnaire() {
        return PAR_FORME_SANS_ACCENT;
    }

    private static String accentuerMot(String mot) {
        String abrege = ABREGES.get(mot);
        if (abrege != null) {
            return abrege;
        }
        String accentue = PAR_FORME_SANS_ACCENT.get(mot);
        if (accentue != null) {
            return accentue;
        }
        if (mot.length() > 2 && mot.endsWith("s")) {
            String singulier = PAR_FORME_SANS_ACCENT.get(mot.substring(0, mot.length() - 1));
            if (singulier != null) {
                return singulier + "s";
            }
        }
        return mot;
    }

    static String sansAccent(String mot) {
        return Normalizer.normalize(mot, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }
}

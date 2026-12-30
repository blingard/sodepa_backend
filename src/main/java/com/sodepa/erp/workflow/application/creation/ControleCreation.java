package com.sodepa.erp.workflow.application.creation;

import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constat;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.share.doublons.Ressemblance;
import com.sodepa.erp.share.doublons.SignalementDoublon;
import com.sodepa.erp.share.doublons.VerificationCreation;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowOperationEnAttenteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Applique la règle de création d'un type, où que la création naisse : refus
 * certains, puis doublons — en base, dans les demandes en attente, dans les
 * saisies de circuit en attente.
 *
 * <p>Un doublon probable se confirme avec un motif ; un doublon que la base
 * interdit (clé bloquante) ne se force pas. À la création réelle, en fin de
 * circuit, seuls les refus et les clés bloquantes comptent : les valideurs
 * ont déjà tranché la ressemblance.</p>
 */
@Service
@RequiredArgsConstructor
public class ControleCreation {

    /** Identifiant qu'aucune saisie ne porte : rien à exclure. */
    private static final UUID AUCUNE = new UUID(0L, 0L);

    private final MakerCheckerRequestJpaRepo demandes;
    private final WorkflowOperationEnAttenteRepository saisies;

    /** Tous les constats, sans rien écrire : c'est la réponse de la route de vérification. */
    @Transactional(readOnly = true)
    public <F> VerificationCreation verifier(RegleDeCreation<F> regle, F formulaire) {
        return verifier(regle, formulaire, null);
    }

    /**
     * @param saisieExclue saisie de circuit à ne pas compter comme ressemblante : celle qu'on contrôle
     */
    @Transactional(readOnly = true)
    public <F> VerificationCreation verifier(RegleDeCreation<F> regle, F formulaire, UUID saisieExclue) {
        Constats constats = new Constats();
        regle.controler(formulaire, constats);
        List<Constat> liste = new ArrayList<>(constats.liste());
        cleDe(regle, formulaire).ifPresent(cle -> {
            List<Ressemblance> ressemblances = new ArrayList<>(regle.existants(cle));
            ressemblances.addAll(enAttente(regle.type(), cle.valeur(), saisieExclue));
            if (!ressemblances.isEmpty()) {
                liste.add(constatDeDoublon(regle, cle, ressemblances));
            }
        });
        return new VerificationCreation(liste);
    }

    /**
     * Soumission : refuse ce qui ne peut pas aboutir, demande un motif pour un
     * doublon probable.
     *
     * @return ce que la demande garde : sa clé, et le motif avec les ressemblances s'il y en a
     * @throws CreationContesteeException si un refus subsiste, ou si un doublon probable n'a pas de motif
     */
    @Transactional(readOnly = true)
    public <F> SignalementDoublon exiger(RegleDeCreation<F> regle, F formulaire, String motif) {
        return exiger(regle, formulaire, motif, null);
    }

    @Transactional(readOnly = true)
    public <F> SignalementDoublon exiger(RegleDeCreation<F> regle, F formulaire, String motif, UUID saisieExclue) {
        cleDe(regle, formulaire).ifPresent(cle -> demandes.attendreSonTour(regle.type() + '|' + cle.valeur()));
        VerificationCreation verification = verifier(regle, formulaire, saisieExclue);
        boolean motive = motif != null && !motif.isBlank();
        if (verification.refusee() || (verification.doublonProbable() && !motive)) {
            throw new CreationContesteeException(verification);
        }
        String cle = cleDe(regle, formulaire).map(CleDoublon::valeur).orElse(null);
        return verification.doublonProbable()
                ? new SignalementDoublon(cle, motif.strip(), verification.ressemblances())
                : new SignalementDoublon(cle, null, List.of());
    }

    /**
     * Création réelle, en fin de circuit ou à l'acceptation d'une demande :
     * refus certains et clé bloquante seulement.
     */
    @Transactional(readOnly = true)
    public <F> void exigerALaCreation(RegleDeCreation<F> regle, F formulaire) {
        Constats constats = new Constats();
        regle.controler(formulaire, constats);
        List<Constat> liste = new ArrayList<>(constats.liste());
        cleDe(regle, formulaire).filter(CleDoublon::bloquante).ifPresent(cle -> {
            List<Ressemblance> existants = regle.existants(cle);
            if (!existants.isEmpty()) {
                liste.add(constatDeDoublon(regle, cle, existants));
            }
        });
        if (!liste.isEmpty()) {
            throw new CreationContesteeException(new VerificationCreation(liste));
        }
    }

    /** Refus certains seulement : contrôle d'une saisie de circuit, avant le contrôle des doublons. */
    @Transactional(readOnly = true)
    public <F> void exigerSansDoublon(RegleDeCreation<F> regle, F formulaire) {
        Constats constats = new Constats();
        regle.controler(formulaire, constats);
        if (!constats.liste().isEmpty()) {
            throw new CreationContesteeException(new VerificationCreation(constats.liste()));
        }
    }

    private static <F> Optional<CleDoublon> cleDe(RegleDeCreation<F> regle, F formulaire) {
        return regle.cle(formulaire).filter(c -> !CleMetier.estVide(c.valeur()));
    }

    private List<Ressemblance> enAttente(String type, String cle, UUID saisieExclue) {
        List<Ressemblance> resultat = new ArrayList<>();
        for (Object[] ligne : demandes.creationsEnAttenteAvecCle(type, cle)) {
            resultat.add(new Ressemblance(Ressemblance.DEMANDE, type, (String) ligne[0],
                    "Demande de création en attente de validation", uuid(ligne[1])));
        }
        for (Object[] ligne : saisies.creationsEnAttenteAvecCle(type, cle, saisieExclue != null ? saisieExclue : AUCUNE)) {
            resultat.add(new Ressemblance(Ressemblance.SAISIE_CIRCUIT, type, (String) ligne[0],
                    "Saisie d'un circuit en attente de validation", uuid(ligne[1])));
        }
        return resultat;
    }

    private static Constat constatDeDoublon(RegleDeCreation<?> regle, CleDoublon cle, List<Ressemblance> ressemblances) {
        boolean existe = ressemblances.stream().anyMatch(r -> Ressemblance.EXISTANT.equals(r.origine()));
        String ou = existe ? "une fiche existante" : "une création en attente de validation";
        String quoi = cle.libelle().isEmpty() ? "Valeur"
                : Character.toUpperCase(cle.libelle().charAt(0)) + cle.libelle().substring(1);
        if (cle.bloquante()) {
            String message = (existe ? regle.messageExistant(cle) : Optional.<String>empty())
                    .orElse(quoi + " identique à " + ou + " : la création est impossible.");
            return new Constat(cle.champ(), Constat.DOUBLON_CERTAIN, message, true, ressemblances);
        }
        return new Constat(cle.champ(), Constat.DOUBLON_PROBABLE,
                quoi + " identique à " + ou + " : il s'agit peut-être d'un doublon.", false, ressemblances);
    }

    private static UUID uuid(Object valeur) {
        return valeur == null ? null : UUID.fromString(valeur.toString());
    }
}

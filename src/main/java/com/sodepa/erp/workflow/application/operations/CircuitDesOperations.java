package com.sodepa.erp.workflow.application.operations;

import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.DemandeSoumiseException;
import com.sodepa.erp.workflow.application.DecisionDuMoteur;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Intercepte les opérations {@link SousCircuit} : hors du moteur, elles
 * partent en validation au lieu de s'exécuter.
 *
 * <p>Placé avant la transaction de la méthode : la demande s'enregistre dans
 * sa propre transaction, que la réponse « soumise » n'annule pas.</p>
 */
@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
public class CircuitDesOperations {

    private final CatalogueOperations catalogue;
    private final UtilsService utilsService;

    @Around("@annotation(regle)")
    public Object soumettre(ProceedingJoinPoint appel, SousCircuit regle) throws Throwable {
        return soumettre(appel, RegleOperation.de(regle));
    }

    /** Classes où se trouvent les opérations déclarées : les services du socle GED. */
    static final String DECLAREES = "execution(public * com.sodepa.erp.ged.core..*Service.*(..))";

    /**
     * Opérations déclarées hors de leur classe ({@link OperationsDeclarees}) :
     * seul le socle GED en a, dans ses services. Viser plus large ferait
     * envelopper des beans qui ne peuvent pas l'être (classes finales).
     * Les autres méthodes passent.
     */
    @Around(DECLAREES)
    public Object soumettreDeclaree(ProceedingJoinPoint appel) throws Throwable {
        if (!(appel.getSignature() instanceof org.aspectj.lang.reflect.MethodSignature signature)) {
            return appel.proceed();
        }
        java.util.Optional<RegleOperation> regle = catalogue.regleDe(signature.getMethod());
        return regle.isPresent() ? soumettre(appel, regle.get()) : appel.proceed();
    }

    private Object soumettre(ProceedingJoinPoint appel, RegleOperation regle) throws Throwable {
        // Le moteur qui exécute l'opération approuvée, et les traitements automatiques
        // (hors requête d'un écran), passent directement.
        if (DecisionDuMoteur.enCours()
                || org.springframework.web.context.request.RequestContextHolder.getRequestAttributes() == null) {
            return appel.proceed();
        }
        // Les droits de la méthode, vérifiés dès la demande : sans eux, rien ne part en validation.
        utilsService.hasAnyPermission(regle.permission());
        UUID demande = catalogue.soumettre(regle, appel.getArgs());
        throw new DemandeSoumiseException(demande, regle.libelle());
    }
}

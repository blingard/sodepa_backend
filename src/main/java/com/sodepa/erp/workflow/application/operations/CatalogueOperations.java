package com.sodepa.erp.workflow.application.operations;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.DecisionDuMoteur;
import com.sodepa.erp.workflow.application.WorkflowService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Opérations {@link SousCircuit} : leur soumission, puis leur exécution
 * quand le circuit les approuve.
 *
 * <p>Le catalogue est dressé au démarrage. La demande ne garde que le code
 * de l'opération et ses arguments : la méthode à exécuter se retrouve par ce
 * code, jamais par un nom de classe ou de méthode lu dans la demande.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CatalogueOperations {

    static final String CLE_OPERATION = "operation";
    static final String CLE_LIBELLE = "libelle";
    static final String CLE_ARGUMENTS = "arguments";
    /** Type de l'entité créée, pour que les créations suivantes reconnaissent la demande. */
    public static final String CLE_CREATION = "creation";

    /** Opération inscrite : sa règle et la méthode, sur le bean qui l'expose. */
    public record Operation(RegleOperation regle, String bean, Method methode) {
    }

    private final ApplicationContext contexte;
    private final ObjectMapper objectMapper;
    private final MakerCheckerRequestJpaRepo demandes;
    private final PlatformTransactionManager transactions;

    /** Le moteur se sert du catalogue pour les droits du valideur : dépendance circulaire, résolue tard. */
    @org.springframework.beans.factory.annotation.Autowired
    @Lazy
    private WorkflowService workflowService;

    /** Contrôle unique des créations ; ses règles dépendent de beans qui dépendent du catalogue. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @Lazy
    private com.sodepa.erp.workflow.application.creation.CreationsSousCircuit creations;

    private final Map<String, Operation> operations = new ConcurrentHashMap<>();

    /** Règles par méthode, pour l'interception des opérations déclarées. */
    private final Map<String, RegleOperation> parMethode = new ConcurrentHashMap<>();

    @EventListener(ContextRefreshedEvent.class)
    public void inscrire() {
        List<OperationsDeclarees.Declaration> declarations = new ArrayList<>();
        contexte.getBeansOfType(OperationsDeclarees.class).values().forEach(d -> declarations.addAll(d.declarations()));
        java.util.Set<OperationsDeclarees.Declaration> trouvees = new java.util.HashSet<>();
        for (String nom : contexte.getBeanDefinitionNames()) {
            Class<?> type = contexte.getType(nom);
            if (type == null) {
                continue;
            }
            Class<?> classe = org.springframework.util.ClassUtils.getUserClass(type);
            for (Method m : classe.getMethods()) {
                SousCircuit annotation = m.getAnnotation(SousCircuit.class);
                RegleOperation regle = annotation != null ? RegleOperation.de(annotation) : null;
                for (OperationsDeclarees.Declaration d : declarations) {
                    if (regle == null && d.type().isAssignableFrom(classe) && d.methode().equals(m.getName())) {
                        exigerNomUnique(classe, d);
                        regle = d.regle();
                        trouvees.add(d);
                    }
                }
                if (regle != null) {
                    inscrire(nom, m, regle);
                }
            }
        }
        for (OperationsDeclarees.Declaration d : declarations) {
            if (!trouvees.contains(d)) {
                throw new IllegalStateException("Opération déclarée introuvable : "
                        + d.type().getSimpleName() + "." + d.methode());
            }
        }
        log.info("[WORKFLOW] {} opérations soumises à un circuit", operations.size());
    }

    private void inscrire(String bean, Method m, RegleOperation regle) {
        Operation existante = operations.putIfAbsent(regle.operation(), new Operation(regle, bean, m));
        if (existante != null && !existante.bean().equals(bean)) {
            throw new IllegalStateException("Opération sous circuit en double : " + regle.operation());
        }
        parMethode.put(cle(m), regle);
    }

    private static void exigerNomUnique(Class<?> classe, OperationsDeclarees.Declaration d) {
        long homonymes = java.util.Arrays.stream(classe.getMethods()).filter(x -> x.getName().equals(d.methode())).count();
        if (homonymes > 1) {
            throw new IllegalStateException("Opération déclarée ambiguë : " + classe.getSimpleName() + "." + d.methode());
        }
    }

    private static String cle(Method m) {
        return m.getDeclaringClass().getName() + "#" + m.getName() + java.util.Arrays.toString(m.getParameterTypes());
    }

    /** Règle de la méthode appelée, si elle est sous circuit. */
    public Optional<RegleOperation> regleDe(Method m) {
        return Optional.ofNullable(parMethode.get(cle(m)));
    }

    public Optional<Operation> operation(String code) {
        return Optional.ofNullable(code == null ? null : operations.get(code));
    }

    public Map<String, Operation> toutes() {
        return Collections.unmodifiableMap(operations);
    }

    /** Code de l'opération portée par une demande ou par les données d'un circuit. */
    public static Optional<String> codeDe(Map<String, Object> donnees) {
        Object code = donnees == null ? null : donnees.get(CLE_OPERATION);
        return Optional.ofNullable(code == null ? null : code.toString());
    }

    /** Droit du valideur final pour l'opération portée par ces données. */
    public Optional<Permissions> decisionPour(Map<String, Object> donnees) {
        return codeDe(donnees).flatMap(this::operation).map(o -> o.regle().decision());
    }

    /**
     * Enregistre la demande et ouvre son circuit, dans une transaction à part :
     * la réponse « soumise » qui suit ne doit pas l'annuler.
     */
    UUID soumettre(RegleOperation regle, Object[] arguments) {
        String objet = regle.objet() >= 0 && regle.objet() < arguments.length && arguments[regle.objet()] != null
                ? arguments[regle.objet()].toString()
                : UUID.randomUUID().toString();
        String cle = regle.operation() + ":" + objet;
        refuserSiEnAttente(cle);

        // Une création passe par son contrôle unique : refus, doublon à motiver, clé gardée par la demande.
        com.sodepa.erp.share.doublons.SignalementDoublon doublon = regle.creeUneEntite()
                ? creations.exiger(regle.creation(), arguments[regle.formulaire()])
                : null;

        List<Object> valeurs = new ArrayList<>();
        for (int i = 0; i < arguments.length; i++) {
            Object valeur = objectMapper.convertValue(arguments[i], Object.class);
            // Le motif suit la demande, pas les arguments : la création réelle ne le relit pas.
            if (doublon != null && i == regle.formulaire() && valeur instanceof Map<?, ?> m) {
                Map<Object, Object> sansMotif = new LinkedHashMap<>(m);
                sansMotif.remove(com.sodepa.erp.workflow.application.creation.CreationsSousCircuit.MOTIF);
                valeur = sansMotif;
            }
            valeurs.add(valeur);
        }
        Map<String, Object> charge = new LinkedHashMap<>();
        charge.put(CLE_OPERATION, regle.operation());
        charge.put(CLE_LIBELLE, regle.libelle());
        charge.put(CLE_ARGUMENTS, valeurs);
        if (doublon != null) {
            charge.put(CLE_CREATION, regle.creation());
        }

        TransactionTemplate t = new TransactionTemplate(transactions);
        t.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        com.sodepa.erp.workflow.application.MetriquesWorkflow.operationSoumise(regle.operation());
        if (doublon == null) {
            return t.execute(s -> workflowService.submitChange(MakerCheckerEntityName.OPERATION, cle, charge,
                    MakerCheckerOperationType.UPDATE, "WF-" + regle.operation()));
        }
        return t.execute(s -> workflowService.submitChange(MakerCheckerEntityName.OPERATION, cle, charge,
                MakerCheckerOperationType.UPDATE, "WF-" + regle.operation(), doublon));
    }

    private void refuserSiEnAttente(String cle) {
        Instant maintenant = Instant.now();
        boolean enAttente = demandes.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(
                        cle, MakerCheckerEntityName.OPERATION, MakerCheckerStatus.PENDING).stream()
                .anyMatch(d -> d.getExpiredAt() == null || d.getExpiredAt().isAfter(maintenant));
        if (enAttente) {
            throw new ConflitMetierException("DEMANDE_DEJA_EN_ATTENTE",
                    "Une demande sur le même objet attend déjà sa validation.");
        }
    }

    /**
     * Création réelle d'une opération qui crée une entité : refus et clé
     * bloquante, contrôlés de nouveau juste avant d'écrire.
     */
    void exigerALaCreation(RegleOperation regle, Object[] arguments) {
        if (regle.creeUneEntite() && regle.formulaire() < arguments.length) {
            creations.exigerALaCreation(regle.creation(), arguments[regle.formulaire()]);
        }
    }

    /**
     * Exécute l'opération approuvée, avec les arguments de la demande. À
     * appeler par le moteur, sous l'identité de l'auteur.
     */
    public void executer(MakerCheckerRequestEntity demande) {
        Map<String, Object> charge = demande.getPayload();
        Operation op = codeDe(charge).flatMap(this::operation)
                .orElseThrow(() -> new ConflitMetierException("OPERATION_INCONNUE",
                        "Cette opération n'existe plus : la demande ne peut qu'être rejetée."));
        Method m = op.methode();
        Object[] arguments = arguments(op.regle().operation(), m, charge.get(CLE_ARGUMENTS));
        Object bean = contexte.getBean(op.bean());
        DecisionDuMoteur.pendant(() -> {
            try {
                // Par le proxy : transactions et contrôles de la méthode s'appliquent.
                bean.getClass().getMethod(m.getName(), m.getParameterTypes()).invoke(bean, arguments);
            } catch (InvocationTargetException e) {
                if (e.getCause() instanceof RuntimeException r) {
                    throw r;
                }
                throw new IllegalStateException(e.getCause());
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Opération " + op.regle().operation() + " inexécutable", e);
            }
        });
    }

    /**
     * Arguments d'une demande soumise sous une forme antérieure de
     * l'opération, convertis s'il en est déclaré une de ce nombre
     * d'arguments ({@link FormeAnterieureOperation}) ; tels quels sinon.
     */
    private List<?> formeActuelle(String operation, List<?> valeurs) {
        return contexte.getBeansOfType(FormeAnterieureOperation.class).values().stream()
                .filter(f -> f.operation().equals(operation) && f.nombreArguments() == valeurs.size())
                .findFirst()
                .<List<?>>map(f -> {
                    log.info("[WORKFLOW] Demande {} sous sa forme antérieure ({} arguments) : convertie", operation, valeurs.size());
                    return f.convertir(valeurs);
                })
                .orElse(valeurs);
    }

    private Object[] arguments(String operation, Method m, Object brut) {
        List<?> valeurs = brut instanceof List<?> l ? l : List.of();
        if (valeurs.size() != m.getParameterCount()) {
            valeurs = formeActuelle(operation, valeurs);
        }
        if (valeurs.size() != m.getParameterCount()) {
            throw new ConflitMetierException("OPERATION_MODIFIEE",
                    "L'opération a changé depuis la demande : elle ne peut qu'être rejetée.");
        }
        Object[] args = new Object[valeurs.size()];
        for (int i = 0; i < args.length; i++) {
            JavaType type = objectMapper.getTypeFactory().constructType(m.getGenericParameterTypes()[i]);
            args[i] = objectMapper.convertValue(valeurs.get(i), type);
        }
        return args;
    }
}

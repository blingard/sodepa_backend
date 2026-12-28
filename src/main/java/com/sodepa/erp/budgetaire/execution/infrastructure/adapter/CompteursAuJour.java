package com.sodepa.erp.budgetaire.execution.infrastructure.adapter;

import com.sodepa.erp.budgetaire.execution.infrastructure.entities.Compteur;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeMouvement;
import com.sodepa.erp.budgetaire.execution.infrastructure.repo.MouvementBudgetaireRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Compteurs des lignes à la fin d'une période passée, relus dans le journal.
 *
 * <p>
 * La situation d'une ligne ne dit que l'instant présent. Le journal, daté et
 * immuable, redonne l'état du 31 mars en juin : le rapport de mars ne bouge
 * plus, sauf opération enregistrée après coup à une date de mars.
 * </p>
 */
@Component
@RequiredArgsConstructor
public class CompteursAuJour {

    private final MouvementBudgetaireRepository mouvementRepository;

    /** Compteurs d'une ligne : ce que la période a changé, et ce qu'ils valent à sa fin. */
    public record Periode(Map<Compteur, Long> variations, Map<Compteur, Long> soldes) {

        public static final Periode VIDE = new Periode(Map.of(), Map.of());

        public long variation(Compteur compteur) {
            return variations.getOrDefault(compteur, 0L);
        }

        public long solde(Compteur compteur) {
            return soldes.getOrDefault(compteur, 0L);
        }
    }

    /** Les lignes sans mouvement jusqu'à {@code fin} sont absentes. */
    @Transactional(readOnly = true)
    public Map<UUID, Periode> lire(UUID exerciceId, LocalDate debut, LocalDate fin) {
        Map<UUID, Periode> parLigne = new HashMap<>();
        for (Object[] r : mouvementRepository.compteursAuJour(exerciceId, debut, fin)) {
            Periode p = parLigne.computeIfAbsent((UUID) r[0],
                    id -> new Periode(new EnumMap<>(Compteur.class), new EnumMap<>(Compteur.class)));
            Compteur compteur = ((TypeMouvement) r[1]).compteur();
            p.variations().merge(compteur, (Long) r[2], Long::sum);
            p.soldes().merge(compteur, (Long) r[3], Long::sum);
        }
        return parLigne;
    }
}

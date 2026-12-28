package com.sodepa.erp.budgetaire.programmation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo.ElementProgrammatiqueRepository;
import com.sodepa.erp.budgetaire.programmation.application.outputs.DossierOutput;
import com.sodepa.erp.budgetaire.programmation.application.outputs.ProgrammeOutput;
import com.sodepa.erp.budgetaire.programmation.infrastructure.entities.CircuitDossier;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Programmes d'une campagne, leurs activités et leur chef.
 *
 * <p>
 * Le chef de programme est le responsable que porte l'élément dans la
 * nomenclature : il change avec elle, sans habilitation à déplacer.
 * </p>
 */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProgrammesCampagne {

    private final ElementProgrammatiqueRepository elementRepository;
    private final CircuitReferentielBudgetaire circuit;
    private final UtilsService utilsService;

    /** Nomenclature lue une fois, pour nommer et parcourir ses éléments. */
    public record Nomenclature(Map<UUID, ElementProgrammatiqueEntity> parId) {

        public ElementProgrammatiqueEntity de(UUID id) {
            return parId.get(id);
        }

        /** Programmes actifs, dans l'ordre de leur code. */
        public List<ElementProgrammatiqueEntity> programmes() {
            return actifs(NiveauProgrammatique.PROGRAMME, e -> true);
        }

        public List<ElementProgrammatiqueEntity> activites(UUID programmeId) {
            return actifs(NiveauProgrammatique.ACTIVITE, e -> programmeId.equals(programmeDe(e.getId())));
        }

        public UUID programmeDe(UUID elementId) {
            return ascendant(elementId, NiveauProgrammatique.PROGRAMME);
        }

        /** Élément de ce niveau au-dessus, ou l'élément lui-même ; nul s'il est plus haut. */
        public UUID ascendant(UUID elementId, NiveauProgrammatique niveau) {
            for (UUID id = elementId; id != null; id = parId.get(id).getParentId()) {
                if (parId.get(id).getNiveau() == niveau) {
                    return id;
                }
            }
            return null;
        }

        private List<ElementProgrammatiqueEntity> actifs(NiveauProgrammatique niveau,
                                                         Predicate<ElementProgrammatiqueEntity> garder) {
            return parId.values().stream().filter(e -> e.getNiveau() == niveau && e.isActif()).filter(garder)
                    .sorted(Comparator.comparing(ElementProgrammatiqueEntity::getCode)).toList();
        }
    }

    public Nomenclature nomenclature() {
        return new Nomenclature(elementRepository.findAll().stream()
                .collect(Collectors.toMap(ElementProgrammatiqueEntity::getId, Function.identity())));
    }

    public ElementProgrammatiqueEntity programme(UUID programmeId) {
        return elementRepository.findById(programmeId)
                .filter(e -> e.getNiveau() == NiveauProgrammatique.PROGRAMME)
                .orElseThrow(() -> new RessourceIntrouvableException("Ce programme n'existe pas."));
    }

    public boolean estLeChef(ElementProgrammatiqueEntity programme) {
        UUID moi = utilsService.getCurrentUserIdOrNull();
        return moi != null && moi.equals(programme.getResponsableId());
    }

    /** L'utilisateur est le chef d'au moins un programme. */
    public boolean estChefDeProgramme() {
        return nomenclature().programmes().stream().anyMatch(this::estLeChef);
    }

    public void exigerChef(ElementProgrammatiqueEntity programme) {
        if (!estLeChef(programme)) {
            throw new AccesRefuseException("Seul le chef du programme " + programme.getCode() + " le programme.");
        }
    }

    public Map<UUID, ProgrammeOutput> fiches(Collection<ElementProgrammatiqueEntity> programmes) {
        NomsActeurs noms = circuit.noms(programmes.stream().map(ElementProgrammatiqueEntity::getResponsableId)
                .filter(Objects::nonNull).map(UUID::toString));
        return programmes.stream().collect(Collectors.toMap(ElementProgrammatiqueEntity::getId,
                p -> new ProgrammeOutput(p.getId(), p.getCode(), p.getLibelle(), p.getResponsableId() == null ? null
                        : noms.de(p.getResponsableId().toString()))));
    }

    public ProgrammeOutput fiche(ElementProgrammatiqueEntity programme) {
        return fiches(List.of(programme)).get(programme.getId());
    }

    public DossierOutput dossier(CircuitDossier c) {
        NomsActeurs noms = circuit.noms(Stream.of(c.getSoumisPar(), c.getValidePar()));
        return new DossierOutput(c.getEtat(), c.getMotifRenvoi(), noms.de(c.getSoumisPar()), c.getSoumisLe(),
                noms.de(c.getValidePar()), c.getValideLe());
    }
}

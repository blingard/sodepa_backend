package com.sodepa.erp.tresorerie.regies.infrastructure.repo;

import com.sodepa.erp.tresorerie.regies.infrastructure.entities.TresorerieRegieDepenseEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Dépôt Spring Data JPA pour l'accès aux données et la persistance de `TresorerieRegieDepenseRepository`.
 */
@Repository
public interface TresorerieRegieDepenseRepository extends JpaRepository<TresorerieRegieDepenseEntity, UUID> {
    Optional<TresorerieRegieDepenseEntity> findByNumeroPiece(String numeroPiece);
    List<TresorerieRegieDepenseEntity> findByRegieIdAndJustifieFalse(UUID regieId);

    /**
     * Dépenses de la régie au même bénéficiaire (à la casse, aux accents et
     * aux espaces près), de même montant, le même jour : [id, numéro — bénéficiaire].
     *
     * @param montant montant en texte, comparé numériquement
     * @param date    date de la dépense, {@code AAAA-MM-JJ}
     */
    @org.springframework.data.jpa.repository.Query(value = "SELECT CAST(id AS varchar), numero_piece || ' — ' || beneficiaire"
            + " FROM tresorerie_regie_depenses WHERE CAST(regie_id AS varchar) = :regie"
            + " AND sodepa_cle(beneficiaire) = :beneficiaire AND montant_depense_fcfa = CAST(:montant AS numeric)"
            + " AND to_char(date_depense, 'YYYY-MM-DD') = :date", nativeQuery = true)
    List<Object[]> memeDepense(@org.springframework.data.repository.query.Param("regie") String regie,
                               @org.springframework.data.repository.query.Param("beneficiaire") String beneficiaire,
                               @org.springframework.data.repository.query.Param("montant") String montant,
                               @org.springframework.data.repository.query.Param("date") String date);
    Page<TresorerieRegieDepenseEntity> findByRegieId(UUID regieId, Pageable pageable);
}

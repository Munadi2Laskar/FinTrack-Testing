package com.fintrack.repository;

import com.fintrack.model.Transaction;
import com.fintrack.model.TransactionType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    /** Ten most recent transactions, newest date first (ties broken by newest id). */
    List<Transaction> findTop10ByOrderByDateDescIdDesc();

    /** Sum of all amounts of the given type; null when there are no rows. */
    @Query("SELECT SUM(t.amount) FROM Transaction t WHERE t.type = :type")
    BigDecimal sumAmountByType(@Param("type") TransactionType type);

    /** All transactions of one type (used for the spending-by-category chart). */
    List<Transaction> findByType(TransactionType type);

    /** Transactions whose date lies in [from, to], both inclusive (used for the monthly chart). */
    List<Transaction> findByDateBetween(LocalDate from, LocalDate to);
}

package com.mikey.gongsoccer.modules.ledger.repository;

import com.mikey.gongsoccer.modules.ledger.entity.TransactionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransactionRepository extends JpaRepository<TransactionEntity, Long> {
}

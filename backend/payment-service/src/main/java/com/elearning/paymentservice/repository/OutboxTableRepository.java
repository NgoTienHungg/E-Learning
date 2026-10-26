package com.elearning.paymentservice.repository;

import com.elearning.paymentservice.entity.OutboxTable;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface OutboxTableRepository extends JpaRepository<OutboxTable, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from OutboxTable o where o.status = :status order by o.createdAt")
    List<OutboxTable> findPendingForUpdate(@Param("status") String status, Pageable pageable);
}

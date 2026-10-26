package com.elearning.paymentservice.repository;

import com.elearning.paymentservice.entity.OrderSagaState;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderSagaStateRepository extends JpaRepository<OrderSagaState, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from OrderSagaState s where s.sagaId = :id")
    java.util.Optional<OrderSagaState> findByIdForUpdate(@Param("id") String id);
}

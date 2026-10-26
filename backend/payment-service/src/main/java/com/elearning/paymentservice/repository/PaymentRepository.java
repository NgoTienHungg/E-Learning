package com.elearning.paymentservice.repository;

import com.elearning.paymentservice.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, String> {
    boolean existsByPaymentGatewayAndGatewayTransactionId(String paymentGateway, String gatewayTransactionId);

    Optional<Payment> findTopByOrder_IdOrderByCreatedAtDesc(String orderId);
}

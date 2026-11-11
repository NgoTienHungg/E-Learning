package com.elearning.paymentservice.repository;

import com.elearning.paymentservice.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, String> {
    boolean existsByPaymentGatewayAndGatewayTransactionId(String paymentGateway, String gatewayTransactionId);
}

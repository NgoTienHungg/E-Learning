package com.elearning.paymentservice.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "payments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Payment {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false, length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, columnDefinition = "VARCHAR(36)")
    private Order order;

    @Column(name = "payment_gateway", nullable = false, length = 20)
    private String paymentGateway;

    @Column(name = "gateway_transaction_id", length = 255)
    private String gatewayTransactionId;

    @Column(name = "gateway_response_code", length = 100)
    private String gatewayResponseCode;

    @Column(name = "pay_date", length = 100)
    private LocalDateTime payDate;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "raw_response_data", columnDefinition = "TEXT")
    private String rawResponseData;

    @Column(name = "refund_status", length = 30)
    private String refundStatus;

    @Column(name = "refund_response_data", columnDefinition = "TEXT")
    private String refundResponseData;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}

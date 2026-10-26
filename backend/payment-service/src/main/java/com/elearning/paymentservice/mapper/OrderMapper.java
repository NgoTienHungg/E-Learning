package com.elearning.paymentservice.mapper;

import com.elearning.paymentservice.dto.response.CreateOrderResponse;
import com.elearning.paymentservice.dto.response.OrderStatusResponse;
import com.elearning.paymentservice.entity.Order;
import com.elearning.paymentservice.entity.OrderSagaState;
import com.elearning.paymentservice.kafka.dto.OrderSagaCommand;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface OrderMapper {
    @Mapping(target = "orderId", source = "order.id")
    CreateOrderResponse toCreateOrderResponse(Order order, String paymentUrl);

    OrderStatusResponse toOrderStatusResponse(Order order);

    @Mapping(target = "eventType", constant = "COMMAND_ENROLL_COURSE")
    @Mapping(target = "orderId", source = "order.id")
    @Mapping(target = "email", source = "order.studentEmail")
    OrderSagaCommand toSagaCommand(Order order, String activationCode);

    @Mapping(target = "sagaId", source = "order.id")
    @Mapping(target = "status", constant = "PAYMENT_SUCCESS")
    OrderSagaState toSagaState(Order order);
}

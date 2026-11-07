package com.elearning.paymentservice.mapper;

import com.elearning.paymentservice.dto.response.CreateOrderResponse;
import com.elearning.paymentservice.dto.response.OrderStatusResponse;
import com.elearning.paymentservice.entity.Order;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface OrderMapper {
    @Mapping(target = "orderId", source = "order.id")
    CreateOrderResponse toCreateOrderResponse(Order order, String paymentUrl);

    OrderStatusResponse toOrderStatusResponse(Order order);
}

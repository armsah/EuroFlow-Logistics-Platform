package com.euroflow.order.application;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.transaction.annotation.Transactional;

import com.euroflow.events.EventEnvelope;
import com.euroflow.events.EventType;
import com.euroflow.events.OrderCreatedPayload;
import com.euroflow.order.domain.Order;
import com.euroflow.order.domain.OrderRepository;

public class OrderService {

    private final OrderRepository repository;
    private final OrderEventOutbox outbox;

    public OrderService(OrderRepository repository) {
        this(repository, null);
    }

    public OrderService(
            OrderRepository repository,
            OrderEventOutbox outbox) {

        this.repository = repository;
        this.outbox = outbox;
    }

    @Transactional
    public Order createOrder(CreateOrderCommand command) {

        Order order;

        if (command.sku() == null) {

            order = new Order(
                    command.tenantId(),
                    command.customerReference()
            );

        } else {

            if (outbox == null) {
                throw new IllegalStateException(
                        "Product orders require persistent outbox storage");
            }

            order = new Order(
                    command.tenantId(),
                    command.customerReference(),
                    command.sku(),
                    command.quantity()
            );
        }

        Order saved = repository.save(order);

        if (saved.hasProductDetails()) {

            var event = EventEnvelope.create(
                    EventType.ORDER_CREATED,
                    saved.getTenantId(),
                    saved.getId(),
                    saved.getId(),
                    null,
                    "order-service",

                    new OrderCreatedPayload(
                            saved.getId(),
                            saved.getCustomerReference(),
                            saved.getSku(),
                            saved.getQuantity()
                    )
            );

            outbox.append(event);
        }

        return saved;
    }

    @Transactional(readOnly = true)
    public Optional<Order> getOrder(
        UUID orderId,
        UUID tenantId) {

        return repository.findByIdAndTenantId(
            orderId, tenantId);
    }

    @Transactional(readOnly = true)
    public List<Order> getOrders(UUID tenantId) {

        return repository.findAllByTenantId(tenantId);
    }
}

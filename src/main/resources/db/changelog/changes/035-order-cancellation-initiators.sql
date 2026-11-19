--liquibase formatted sql
--changeset sapargo:035-order-cancellation-initiators

ALTER TABLE order_cancellations
    DROP CONSTRAINT uq_order_cancellations_order,
    ADD CONSTRAINT uq_order_cancellations_initiator UNIQUE (order_type, order_id, initiator_id);

--rollback ALTER TABLE order_cancellations DROP CONSTRAINT uq_order_cancellations_initiator, ADD CONSTRAINT uq_order_cancellations_order UNIQUE (order_type, order_id);

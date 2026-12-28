package com.example.logistics.order.repository;

import com.example.logistics.entities.OrderFeeLine;
import com.example.logistics.entities.enums.FeeLineType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface OrderFeeLineRepository extends JpaRepository<OrderFeeLine, Long> {
    List<OrderFeeLine> findByOrderIdOrderById(Long orderId);

    void deleteByOrderId(Long orderId);

    @Query("select f from OrderFeeLine f join fetch f.order where f.order.id in :orderIds and f.lineType = :lineType")
    List<OrderFeeLine> findForOrders(@Param("orderIds") List<Long> orderIds, @Param("lineType") FeeLineType lineType);
}

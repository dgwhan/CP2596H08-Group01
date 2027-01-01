package com.example.logistics.accountant.repository;

import com.example.logistics.entities.PayrollLineItem;
import com.example.logistics.entities.enums.ItemType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface PayrollLineItemRepository extends JpaRepository<PayrollLineItem, Long> {
    @Query(value = """
            select item from PayrollLineItem item
            left join fetch item.order
            left join fetch item.trip
            left join fetch item.incident
            left join fetch item.payPolicy
            where item.payrollLine.id = :lineId
            order by item.id asc
            """, countQuery = "select count(item) from PayrollLineItem item where item.payrollLine.id = :lineId")
    Page<PayrollLineItem> findPayslipItems(@Param("lineId") Long lineId, Pageable pageable);

    @Query("select count(item) from PayrollLineItem item where item.payrollLine.id = :lineId and item.itemType = :type")
    long countByLineIdAndType(@Param("lineId") Long lineId, @Param("type") ItemType type);

    @Query("select count(item) from PayrollLineItem item where item.payrollLine.id = :lineId and item.itemType not in (:excluded)")
    long countByLineIdAndTypeNotIn(@Param("lineId") Long lineId, @Param("excluded") List<ItemType> excluded);

    @Query(value = """
            select item
            from PayrollLineItem item
            left join fetch item.order o
            left join fetch item.payPolicy
            where item.payrollLine.id = :lineId
              and item.itemType = :orderType
              and (:q = '' or lower(o.waybillNo) like :qPattern
                   or lower(o.recipientName) like :qPattern
                   or lower(o.deliveryAddressLine) like :qPattern
                   or cast(o.id as string) like :qPattern)
            order by o.id asc, item.id asc
            """,
            countQuery = """
            select count(item)
            from PayrollLineItem item
            left join item.order o
            where item.payrollLine.id = :lineId
              and item.itemType = :orderType
              and (:q = '' or lower(o.waybillNo) like :qPattern
                   or lower(o.recipientName) like :qPattern
                   or lower(o.deliveryAddressLine) like :qPattern
                   or cast(o.id as string) like :qPattern)
            """)
    Page<PayrollLineItem> findOrderItemsPage(@Param("lineId") Long lineId,
                                             @Param("orderType") ItemType orderType,
                                             @Param("q") String q,
                                             @Param("qPattern") String qPattern,
                                             Pageable pageable);

    @Query(value = """
            select item
            from PayrollLineItem item
            left join fetch item.trip t
            left join fetch item.payPolicy
            where item.payrollLine.id = :lineId
              and item.itemType = :tripType
              and (:q = '' or lower(coalesce(t.tripCode, '')) like :qPattern
                   or lower(coalesce(t.shiftCode, '')) like :qPattern
                   or cast(t.id as string) like :qPattern)
            order by t.tripDate asc, t.id asc, item.id asc
            """,
            countQuery = """
            select count(item)
            from PayrollLineItem item
            left join item.trip t
            where item.payrollLine.id = :lineId
              and item.itemType = :tripType
              and (:q = '' or lower(coalesce(t.tripCode, '')) like :qPattern
                   or lower(coalesce(t.shiftCode, '')) like :qPattern
                   or cast(t.id as string) like :qPattern)
            """)
    Page<PayrollLineItem> findTripItemsPage(@Param("lineId") Long lineId,
                                            @Param("tripType") ItemType tripType,
                                            @Param("q") String q,
                                            @Param("qPattern") String qPattern,
                                            Pageable pageable);

    @Query(value = """
            select item
            from PayrollLineItem item
            left join fetch item.order o
            left join fetch item.trip t
            left join fetch item.incident i
            left join fetch item.payPolicy
            where item.payrollLine.id = :lineId
              and item.itemType not in (:excluded)
              and (:q = '' or lower(cast(item.itemType as string)) like :qPattern
                   or lower(coalesce(o.waybillNo, '')) like :qPattern
                   or lower(coalesce(t.tripCode, '')) like :qPattern)
            order by item.itemType asc, item.id asc
            """,
            countQuery = """
            select count(item)
            from PayrollLineItem item
            left join item.order o
            left join item.trip t
            where item.payrollLine.id = :lineId
              and item.itemType not in (:excluded)
              and (:q = '' or lower(cast(item.itemType as string)) like :qPattern
                   or lower(coalesce(o.waybillNo, '')) like :qPattern
                   or lower(coalesce(t.tripCode, '')) like :qPattern)
            """)
    Page<PayrollLineItem> findOtherItemsPage(@Param("lineId") Long lineId,
                                             @Param("excluded") List<ItemType> excluded,
                                             @Param("q") String q,
                                             @Param("qPattern") String qPattern,
                                             Pageable pageable);

    @Modifying
    @Query("""
            delete from PayrollLineItem item
            where item.payrollLine.id in (select line.id from PayrollLine line where line.period.id = :periodId)
            """)
    void deleteByPeriodId(@Param("periodId") Long periodId);
}
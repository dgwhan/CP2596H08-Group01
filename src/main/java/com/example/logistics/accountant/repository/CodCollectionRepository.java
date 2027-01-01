package com.example.logistics.accountant.repository;

import com.example.logistics.accountant.dto.StaffCodSummary;
import com.example.logistics.accountant.dto.MyCodRow;
import com.example.logistics.entities.CodCollection;
import com.example.logistics.entities.enums.StatementStatus;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.entities.enums.CodStatus;
import com.example.logistics.entities.enums.StatementLineType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import jakarta.persistence.LockModeType;
import java.util.Optional;

@Repository("accountantCodCollectionRepository")
public interface CodCollectionRepository extends JpaRepository<CodCollection, Long> {
    @Query("""
            select new com.example.logistics.accountant.dto.MyCodRow(c.id, o.waybillNo, o.recipientName, c.status,
                c.expectedAmount, c.collectedAmount, c.diffAmount, c.collectedAt)
            from CodCollection c join c.order o
            where c.staff.id = :staffId and c.collectedAt >= :from and c.collectedAt < :until
              and (:status = '' or cast(c.status as string) = :status)
              and (:waybill = '' or locate(lower(:waybill), lower(o.waybillNo)) > 0)
            order by c.collectedAt desc, c.id desc
            """)
    Page<MyCodRow> findMyCod(@Param("staffId") Long staffId, @Param("from") Instant from,
                             @Param("until") Instant until, @Param("status") String status,
                             @Param("waybill") String waybill, Pageable pageable);

    @Query("""
            select new com.example.logistics.accountant.dto.MyCodRow(c.id, o.waybillNo, o.recipientName, c.status,
                c.expectedAmount, c.collectedAmount, c.diffAmount, c.collectedAt)
            from CodCollection c join c.order o where c.id = :id and c.staff.id = :staffId
            """)
    Optional<MyCodRow> findMyCodDetail(@Param("staffId") Long staffId, @Param("id") Long id);

    long countByStaffIdAndStatus(Long staffId, CodStatus status);

    @Query("select coalesce(sum(c.collectedAmount), 0) from CodCollection c where c.staff.id = :staffId and c.status in :statuses")
    BigDecimal sumMyCollected(@Param("staffId") Long staffId, @Param("statuses") List<CodStatus> statuses);

    @Query("""
            select p.fileUrl from DeliveryProof p join p.attempt a join CodCollection c on c.order = a.order
            where c.id = :id and c.staff.id = :staffId and cast(a.result as string) = 'SUCCESS'
              and p.proofType = 'PHOTO' order by p.id desc
            """)
    List<String> findMyProofNames(@Param("staffId") Long staffId, @Param("id") Long id);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CodCollection c where c.order.id = :orderId")
    Optional<CodCollection> findWithLockByOrderId(@Param("orderId") Long orderId);

    @Query("""
            select c from CodCollection c join fetch c.order o
            where o.customer.id = :customerId
              and o.contract.id = :contractId
              and c.status = :remitted
              and c.collectedAt >= :from
              and c.collectedAt < :cutoff
              and o.status = :delivered
              and o.holdFromRecon = false
              and not exists (
                  select l.id from StatementLine l
                  where l.codCollection = c
                    and l.lineType = :codLineType
                    and l.statement.status in :closedStatuses
              )
            order by c.collectedAt, c.id
            """)
    List<CodCollection> findStatementEligibleDelivered(@Param("customerId") Long customerId,
            @Param("contractId") Long contractId, @Param("from") Instant from, @Param("cutoff") Instant cutoff,
            @Param("remitted") CodStatus remitted, @Param("delivered") OrderStatus delivered,
            @Param("closedStatuses") List<StatementStatus> closedStatuses,
            @Param("codLineType") StatementLineType codLineType);

    @Query(value = """
            select c from CodCollection c join fetch c.order o
            where c.remittance.id = :remittanceId
            order by c.collectedAt, c.id
            """,
            countQuery = "select count(c.id) from CodCollection c where c.remittance.id = :remittanceId")
    Page<CodCollection> findByRemittanceId(@Param("remittanceId") Long remittanceId, Pageable pageable);

    /** Locks every pending COD row included in this staff member's remittance cutoff. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select c from CodCollection c
            where c.staff.id = :staffId and c.status = :status
              and c.collectedAt < :before
            order by c.id
            """)
    List<CodCollection> findWithLockByStaffIdAndStatusAndCollectedAtBefore(
            @Param("staffId") Long staffId, @Param("status") CodStatus status, @Param("before") Instant before);

    /** Lists staff with pending COD older than the supplied cutoff. */
    @Query(value = """
            select new com.example.logistics.accountant.dto.StaffCodSummary(
                s.id, s.employeeCode, s.fullName, count(c.id), min(c.collectedAt), sum(c.collectedAmount))
            from CodCollection c join c.staff s
            where c.status = :status
              and c.collectedAt < :before
              and (:keyword = ''
                   or lower(coalesce(s.fullName, '')) like lower(concat('%', :keyword, '%'))
                   or lower(coalesce(s.employeeCode, '')) like lower(concat('%', :keyword, '%')))
            group by s.id, s.employeeCode, s.fullName
            order by case when :sort = 'amount' then sum(c.collectedAmount) end desc,
                     case when :sort = 'staff' then s.employeeCode end asc,
                     min(c.collectedAt), s.employeeCode
            """,
            countQuery = """
            select count(distinct s.id)
            from CodCollection c join c.staff s
            where c.status = :status
              and c.collectedAt < :before
              and (:keyword = ''
                   or lower(coalesce(s.fullName, '')) like lower(concat('%', :keyword, '%'))
                   or lower(coalesce(s.employeeCode, '')) like lower(concat('%', :keyword, '%')))
              and :sort <> ''
            """)
    Page<StaffCodSummary> findStaffHoldingCod(@Param("keyword") String keyword,
                                               @Param("before") java.time.Instant before,
                                               @Param("sort") String sort,
                                               @Param("status") CodStatus status,
                                               Pageable pageable);

    /** Returns a staff member's pending COD rows, optionally filtered by waybill. */
    @Query(value = """
            select c from CodCollection c join fetch c.order o
            where c.staff.id = :staffId
              and c.status = :status
              and c.collectedAt < :before
              and (:waybillNo = '' or lower(o.waybillNo) like lower(concat('%', :waybillNo, '%')))
            order by c.collectedAt, c.id
            """,
            countQuery = """
            select count(c.id) from CodCollection c
            where c.staff.id = :staffId
              and c.status = :status
              and c.collectedAt < :before
              and (:waybillNo = '' or lower(c.order.waybillNo) like lower(concat('%', :waybillNo, '%')))
            """)
    Page<CodCollection> findPendingByStaffAndWaybill(@Param("staffId") Long staffId,
                                                      @Param("status") CodStatus status,
                                                      @Param("waybillNo") String waybillNo,
                                                      @Param("before") java.time.Instant before,
                                                      Pageable pageable);

    /** Counts all pending COD rows through the selected business date. */
    @Query("""
            select count(c.id) from CodCollection c
            where c.staff.id = :staffId
              and c.status = :status
              and c.collectedAt < :before
            """)
    long countPendingThrough(@Param("staffId") Long staffId, @Param("status") CodStatus status,
                             @Param("before") java.time.Instant before);

    /** Counts pending COD rows collected before today (overdue). */
    @Query("""
            select count(c.id) from CodCollection c
            where c.staff.id = :staffId
              and c.status = :status
              and c.collectedAt < :before
              and c.collectedAt < :overdueCutoff
            """)
    long countOverdueThrough(@Param("staffId") Long staffId, @Param("status") CodStatus status,
                             @Param("before") java.time.Instant before,
                             @Param("overdueCutoff") java.time.Instant overdueCutoff);

    /** Sums all pending COD rows through the selected business date, independent of pagination and search. */
    @Query("""
            select coalesce(sum(c.collectedAmount), 0) from CodCollection c
            where c.staff.id = :staffId
              and c.status = :status
              and c.collectedAt < :before
            """)
    BigDecimal sumPending(@Param("staffId") Long staffId, @Param("status") CodStatus status,
                          @Param("before") java.time.Instant before);
}

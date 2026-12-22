package com.example.logistics.fleet.repository;

import com.example.logistics.entities.LeaveRequest;
import com.example.logistics.entities.enums.RequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {

    List<LeaveRequest> findByStaff_IdOrderByFromDateDesc(Long staffId);

    List<LeaveRequest> findByStatusOrderByFromDateAsc(RequestStatus status);

    List<LeaveRequest> findAllByOrderByFromDateDesc();

    // Lấy đơn chờ duyệt thuộc Hub của Dispatcher, đồng thời tải Staff để tránh LazyInitializationException
    @Query("""
            select l
            from LeaveRequest l
            join fetch l.staff s
            left join fetch s.hub
            where s.hub.id = :hubId
              and l.status = :status
            order by l.fromDate asc
            """)
    List<LeaveRequest> findByStaff_Hub_IdAndStatusOrderByFromDateAsc(
            @Param("hubId") Long hubId,
            @Param("status") RequestStatus status
    );

    @Query("""
            select count(l) > 0
            from LeaveRequest l
            where l.staff.id = :staffId
              and l.status = :approvedStatus
              and l.fromDate <= :workDate
              and l.toDate >= :workDate
            """)
    boolean existsApprovedLeaveOnDate(
            @Param("staffId") Long staffId,
            @Param("workDate") LocalDate workDate,
            @Param("approvedStatus") RequestStatus approvedStatus
    );

    @Query("""
            select l
            from LeaveRequest l
            where l.staff.hub.id = :hubId
              and l.status = :status
              and l.fromDate <= :toDate
              and l.toDate >= :fromDate
            order by l.fromDate asc
            """)
    List<LeaveRequest> findOverlappingRequests(
            @Param("hubId") Long hubId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("status") RequestStatus status
    );
}

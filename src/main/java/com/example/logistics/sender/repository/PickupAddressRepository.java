package com.example.logistics.sender.repository;

import com.example.logistics.entities.PickupAddress;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PickupAddressRepository extends JpaRepository<PickupAddress, Long> {
    @EntityGraph(attributePaths = {"ward", "ward.province"})
    List<PickupAddress> findByCustomerIdOrderByIsDefaultDescIdAsc(Long customerId);

    // luôn lọc theo chủ sở hữu: không tin id gửi lên từ form
    @EntityGraph(attributePaths = {"ward", "ward.province"})
    Optional<PickupAddress> findByIdAndCustomerId(Long id, Long customerId);

    @Modifying(flushAutomatically = true)
    @Query("update PickupAddress a set a.isDefault = false where a.customer.id = :customerId and a.isDefault = true")
    void clearDefault(@Param("customerId") Long customerId);

    @Query(value = """
            select exists(select 1 from service_area where ward_id = :wardId
              and network_version_id = (select id from network_version
                  where status <> 'DRAFT' and effective_from <= current_date
                  order by effective_from desc limit 1))
            """, nativeQuery = true)
    boolean isServed(@Param("wardId") Long wardId);
}

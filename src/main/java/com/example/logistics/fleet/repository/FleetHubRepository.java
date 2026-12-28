package com.example.logistics.fleet.repository;

import com.example.logistics.entities.Hub;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FleetHubRepository extends JpaRepository<Hub, Long> {
    List<Hub> findByIsActiveTrueOrderByName();

    /**
     * Trung tâm phân loại (TRANSIT) gần nhất cho xã/phường ngoài vùng phục vụ. Xã/phường không có tọa độ, nên lấy bưu cục
     * phục vụ nhiều xã/phường nhất cùng tỉnh (không có thì cùng vùng giá) rồi theo khoảng cách tuyến trung chuyển.
     */
    @Query(value = """
            with home as (
                select a.hub_id from service_area a join ward_catalog w on w.id = a.ward_id
                where a.network_version_id = :networkId and (w.province_id = :provinceId or w.zone_id = :zoneId)
                group by a.hub_id
                order by count(*) filter (where w.province_id = :provinceId) desc, count(*) desc, a.hub_id
                limit 1)
            select h.* from hub h cross join home
            left join transit_route r on r.network_version_id = :networkId and r.is_active
                 and r.from_hub_id = home.hub_id and r.to_hub_id = h.id
            where h.hub_type = 'TRANSIT' and h.is_active and (h.id = home.hub_id or r.id is not null)
            order by (h.id = home.hub_id) desc, r.distance_km, h.id
            limit 1
            """, nativeQuery = true)
    Optional<Hub> findNearestSortingCenter(@Param("networkId") Long networkId, @Param("provinceId") Long provinceId,
                                           @Param("zoneId") Long zoneId);
}
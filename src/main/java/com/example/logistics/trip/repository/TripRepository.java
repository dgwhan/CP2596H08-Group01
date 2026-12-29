package com.example.logistics.trip.repository;

import com.example.logistics.entities.Trip;
import com.example.logistics.entities.enums.TripStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TripRepository extends JpaRepository<Trip, Long> {

    @EntityGraph(attributePaths = {
            "vehicle", "primaryStaff", "assistantStaff"
    })
    List<Trip> findByHub_IdOrderByTripDateDescIdDesc(Long hubId);

    @EntityGraph(attributePaths = {
            "hub", "vehicle", "primaryStaff", "assistantStaff"
    })
    Optional<Trip> findWithDetailsById(Long id);

    boolean existsByTripCode(String tripCode);

    // Kiểm tra Driver đã được phân công trong ngày và ca
    boolean existsByTripDateAndShiftCodeAndStatusInAndPrimaryStaff_Id(
            LocalDate tripDate,
            String shiftCode,
            Collection<TripStatus> statuses,
            Long driverId
    );

    // Kiểm tra Delivery đã được phân công trong ngày và ca
    boolean existsByTripDateAndShiftCodeAndStatusInAndAssistantStaff_Id(
            LocalDate tripDate,
            String shiftCode,
            Collection<TripStatus> statuses,
            Long deliveryId
    );

    // Kiểm tra Vehicle đã được sử dụng trong ngày và ca
    boolean existsByTripDateAndShiftCodeAndStatusInAndVehicle_Id(
            LocalDate tripDate,
            String shiftCode,
            Collection<TripStatus> statuses,
            Long vehicleId
    );

    // Kiểm tra Driver có Trip đang chờ hoặc đang thực hiện
    boolean existsByTripDateAndShiftCodeAndPrimaryStaff_IdAndStatusInAndPrimaryStaffResponseNot(
            LocalDate tripDate,
            String shiftCode,
            Long driverId,
            Collection<TripStatus> statuses,
            String response
    );

    // Kiểm tra Delivery có Trip đang chờ hoặc đang thực hiện
    boolean existsByTripDateAndShiftCodeAndAssistantStaff_IdAndStatusInAndAssistantStaffResponseNot(
            LocalDate tripDate,
            String shiftCode,
            Long deliveryId,
            Collection<TripStatus> statuses,
            String response
    );

    // Kiểm tra Vehicle có Trip đang chờ hoặc đang thực hiện
    boolean existsByTripDateAndShiftCodeAndVehicle_IdAndStatusInAndPrimaryStaffResponseNotAndAssistantStaffResponseNot(
            LocalDate tripDate,
            String shiftCode,
            Long vehicleId,
            Collection<TripStatus> statuses,
            String primaryResponse,
            String assistantResponse
    );

    // Lấy các Trip được phân công cho Driver hoặc Delivery
    @EntityGraph(attributePaths = {
            "hub", "vehicle", "primaryStaff", "assistantStaff"
    })
    List<Trip> findByPrimaryStaff_IdOrAssistantStaff_IdOrderByTripDateDescIdDesc(
            Long primaryStaffId,
            Long assistantStaffId
    );

}

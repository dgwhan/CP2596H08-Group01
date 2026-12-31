package com.example.logistics.fleet.service;

import com.example.logistics.entities.Hub;
import com.example.logistics.entities.ServiceArea;
import com.example.logistics.entities.Shift;
import com.example.logistics.entities.StaffProfile;
import com.example.logistics.entities.WorkSchedule;
import com.example.logistics.entities.enums.NetworkStatus;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.entities.enums.RequestStatus;
import com.example.logistics.entities.enums.ScheduleStatus;
import com.example.logistics.entities.enums.StaffStatus;
import com.example.logistics.entities.enums.StaffType;
import com.example.logistics.fleet.repository.DriverRepository;
import com.example.logistics.fleet.repository.LeaveRequestRepository;
import com.example.logistics.fleet.repository.ShiftRepository;
import com.example.logistics.fleet.repository.WorkScheduleRepository;
import com.example.logistics.pricing.repository.NetworkVersionRepository;
import com.example.logistics.pricing.repository.ServiceAreaRepository;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ScheduleService {

    private final WorkScheduleRepository scheduleRepository;
    private final ShiftRepository shiftRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final DriverRepository driverRepository;
    private final NetworkVersionRepository networkVersionRepository;
    private final ServiceAreaRepository serviceAreaRepository;
    private final ShipmentOrderRepository shipmentOrderRepository;
    private final EntityManager entityManager;

    @Transactional(readOnly = true)
    public List<WorkSchedule> getSchedules(Long hubId) {
        return scheduleRepository.findByHub_IdOrderByFromDateDesc(hubId);
    }

    @Transactional(readOnly = true)
    public List<WorkSchedule> searchSchedules(
            Long hubId,
            String periodType,
            LocalDate fromDate,
            LocalDate toDate,
            ScheduleStatus status
    ) {
        return scheduleRepository.findByHub_IdOrderByFromDateDesc(hubId)
                .stream()
                .filter(s -> periodType == null || periodType.isBlank()
                        || periodType.equalsIgnoreCase(s.getPeriodType()))
                .filter(s -> fromDate == null || !s.getToDate().isBefore(fromDate))
                .filter(s -> toDate == null || !s.getFromDate().isAfter(toDate))
                .filter(s -> status == null || status.equals(s.getStatus()))
                .toList();
    }

    @Transactional
    public WorkSchedule createSchedule(
            Long hubId,
            String periodType,
            LocalDate fromDate,
            LocalDate toDate
    ) {
        if (hubId == null) {
            throw new IllegalArgumentException("Please select a hub.");
        }

        if (fromDate == null || toDate == null || toDate.isBefore(fromDate)) {
            throw new IllegalArgumentException("Invalid schedule date range.");
        }

        if (!"WEEKLY".equalsIgnoreCase(periodType)
                && !"MONTHLY".equalsIgnoreCase(periodType)) {
            throw new IllegalArgumentException("Period must be WEEKLY or MONTHLY.");
        }

        Hub hub = entityManager.find(Hub.class, hubId);
        if (hub == null) {
            throw new IllegalArgumentException("Hub not found.");
        }

        List<WorkSchedule> existing = scheduleRepository
                .findByHub_IdAndFromDateLessThanEqualAndToDateGreaterThanEqualOrderByFromDateAsc(
                        hubId, toDate, fromDate
                );

        int versionNo = existing.stream()
                .mapToInt(WorkSchedule::getVersionNo)
                .max()
                .orElse(0) + 1;

        WorkSchedule schedule = new WorkSchedule();
        schedule.setHub(hub);
        schedule.setPeriodType(periodType.toUpperCase());
        schedule.setFromDate(fromDate);
        schedule.setToDate(toDate);
        schedule.setVersionNo(versionNo);
        schedule.setStatus(ScheduleStatus.DRAFT);

        return scheduleRepository.save(schedule);
    }

    @Transactional
    public Shift addShift(
            Long scheduleId,
            Long staffId,
            LocalDate workDate,
            String shiftCode,
            LocalTime startTime,
            LocalTime endTime
    ) {
        WorkSchedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Schedule not found."));

        if (schedule.getStatus() != ScheduleStatus.DRAFT) {
            throw new IllegalStateException(
                    "Only draft schedules can be edited."
            );
        }

        if (staffId == null || workDate == null
                || startTime == null || endTime == null) {
            throw new IllegalArgumentException("Please fill in all shift information.");
        }

        if (workDate.isBefore(schedule.getFromDate())
                || workDate.isAfter(schedule.getToDate())) {
            throw new IllegalArgumentException(
                    "Work date must be inside the schedule period."
            );
        }

        if (!startTime.isBefore(endTime)) {
            throw new IllegalArgumentException(
                    "Shift end time must be after start time."
            );
        }

        if (shiftCode == null || shiftCode.isBlank()) {
            throw new IllegalArgumentException("Shift code is required.");
        }

        StaffProfile staff = entityManager.find(StaffProfile.class, staffId);
        if (staff == null) {
            throw new IllegalArgumentException("Staff not found.");
        }

        if (staff.getHub() == null
                || !staff.getHub().getId().equals(schedule.getHub().getId())) {
            throw new IllegalArgumentException(
                    "Staff must belong to the same hub as the schedule."
            );
        }

        if (staff.getStatus() != StaffStatus.ACTIVE) {
            throw new IllegalArgumentException(
                    "Only active staff can be assigned to a shift."
            );
        }

        if (staff.getStaffType() != StaffType.DRIVER
                && staff.getStaffType() != StaffType.DELIVERY) {
            throw new IllegalArgumentException(
                    "Only Driver and Delivery staff can be assigned."
            );
        }

        boolean onApprovedLeave = leaveRequestRepository
                .existsApprovedLeaveOnDate(
                        staffId,
                        workDate,
                        RequestStatus.APPROVED
                );

        if (onApprovedLeave) {
            throw new IllegalArgumentException(
                    "This staff member has an approved leave request on this date."
            );
        }

        boolean overlapping = shiftRepository.existsOverlappingShift(
                staffId,
                workDate,
                startTime,
                endTime,
                ScheduleStatus.CANCELLED,
                null
        );

        if (overlapping) {
            throw new IllegalArgumentException(
                    "This staff member already has an overlapping shift."
            );
        }

        Shift shift = new Shift();

        shift.setId(((Number) entityManager
                .createNativeQuery("SELECT nextval('app_id_seq')")
                .getSingleResult()).longValue());

        shift.setSchedule(schedule);
        shift.setStaff(staff);
        shift.setWorkDate(workDate);
        shift.setShiftCode(shiftCode.trim().toUpperCase());
        shift.setStartTime(startTime);
        shift.setEndTime(endTime);

        return shiftRepository.save(shift);
    }

    @Transactional(readOnly = true)
    public List<Shift> getShifts(Long scheduleId) {
        return shiftRepository
                .findBySchedule_IdOrderByWorkDateAscStartTimeAsc(scheduleId);
    }

    // Smart Schedule: tự động phân nhân viên theo nhu cầu đơn hàng.
    @Transactional
    public AutoGenerateResult autoGenerateShifts(
            Long scheduleId,
            Long hubId,
            String shiftCode,
            LocalTime startTime,
            LocalTime endTime
    ) {
        WorkSchedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Schedule not found."));

        if (schedule.getHub() == null
                || !schedule.getHub().getId().equals(hubId)) {
            throw new IllegalArgumentException("Invalid hub.");
        }

        if (schedule.getStatus() != ScheduleStatus.DRAFT) {
            throw new IllegalStateException(
                    "Only draft schedules can be generated."
            );
        }

        if (shiftCode == null || shiftCode.isBlank()
                || startTime == null || endTime == null
                || !startTime.isBefore(endTime)) {
            throw new IllegalArgumentException("Invalid shift information.");
        }

        String normalizedShiftCode = shiftCode.trim().toUpperCase();

        List<StaffProfile> staffList = driverRepository
                .findByHub_IdAndStatusAndStaffTypeInOrderByEmployeeCodeAsc(
                        hubId,
                        StaffStatus.ACTIVE,
                        List.of(StaffType.DRIVER, StaffType.DELIVERY)
                );

        List<Shift> existingShifts = shiftRepository
                .findBySchedule_IdOrderByWorkDateAscStartTimeAsc(scheduleId);

        List<Shift> newShifts = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        for (LocalDate date = schedule.getFromDate();
             !date.isAfter(schedule.getToDate());
             date = date.plusDays(1)) {

            LocalDate currentDate = date;

            // Đếm số đơn Pickup đã xác nhận trong ngày.
            long pickupDemand = getPickupDemand(
                    hubId, currentDate, warnings
            );

            // Nhân viên đã được phân công trong ngày.
            Set<Long> assignedToday = new HashSet<>();

            existingShifts.stream()
                    .filter(s -> s.getWorkDate().equals(currentDate))
                    .forEach(s -> assignedToday.add(s.getStaff().getId()));

            newShifts.stream()
                    .filter(s -> s.getWorkDate().equals(currentDate))
                    .forEach(s -> assignedToday.add(s.getStaff().getId()));

            for (StaffType type : List.of(
                    StaffType.DRIVER,
                    StaffType.DELIVERY
            )) {

                // Đếm nhân viên trong đúng ngày và ca đang tạo.
                long currentStaffCount = countAssignedStaffByShift(
                        existingShifts,
                        newShifts,
                        currentDate,
                        normalizedShiftCode,
                        type
                );

                // Capacity Driver tính theo cả ngày.
                long currentCapacity = type == StaffType.DRIVER
                        ? calculateCapacity(
                                existingShifts,
                                newShifts,
                                currentDate,
                                StaffType.DRIVER
                        )
                        : 0;

                List<StaffProfile> candidates = staffList.stream()
                        .filter(s -> s.getStaffType() == type)

                        // Driver cần có dailyCapacity hợp lệ.
                        .filter(s -> type == StaffType.DELIVERY
                                || (s.getDailyCapacity() != null
                                && s.getDailyCapacity() > 0))

                        // Không phân một người vào nhiều ca trong ngày.
                        .filter(s -> !assignedToday.contains(s.getId()))

                        // Không phân nhân viên đã được duyệt nghỉ.
                        .filter(s -> !leaveRequestRepository
                                .existsApprovedLeaveOnDate(
                                        s.getId(),
                                        currentDate,
                                        RequestStatus.APPROVED
                                ))

                        // Không phân nhân viên bị trùng thời gian làm việc.
                        .filter(s -> !shiftRepository.existsOverlappingShift(
                                s.getId(),
                                currentDate,
                                startTime,
                                endTime,
                                ScheduleStatus.CANCELLED,
                                null
                        ))

                        // Ưu tiên nhân viên có ít ca hơn.
                        .sorted(Comparator
                                .comparingLong((StaffProfile s) ->
                                        countAssignedShifts(
                                                existingShifts,
                                                newShifts,
                                                s.getId()
                                        ))
                                .thenComparing(
                                        s -> s.getDailyCapacity() == null
                                                ? 0 : s.getDailyCapacity(),
                                        Comparator.reverseOrder()
                                ))
                        .toList();

                for (StaffProfile staff : candidates) {

                    boolean needStaff;

                    if (type == StaffType.DRIVER) {
                        // Mỗi ca tối thiểu 1 Driver.
                        // Bổ sung Driver nếu capacity chưa đáp ứng đơn hàng.
                        needStaff = currentStaffCount < 1
                                || currentCapacity < pickupDemand;
                    } else {
                        // Mỗi ca tối thiểu 1 Delivery.
                        needStaff = currentStaffCount < 1;
                    }

                    if (!needStaff) {
                        break;
                    }

                    Shift shift = new Shift();

                    shift.setId(((Number) entityManager
                            .createNativeQuery("SELECT nextval('app_id_seq')")
                            .getSingleResult()).longValue());

                    shift.setSchedule(schedule);
                    shift.setStaff(staff);
                    shift.setWorkDate(currentDate);
                    shift.setShiftCode(normalizedShiftCode);
                    shift.setStartTime(startTime);
                    shift.setEndTime(endTime);

                    newShifts.add(shift);
                    assignedToday.add(staff.getId());

                    currentStaffCount++;

                    // dailyCapacity tính theo cả ngày, không nhân số ca.
                    if (type == StaffType.DRIVER
                            && staff.getDailyCapacity() != null) {
                        currentCapacity += staff.getDailyCapacity();
                    }
                }

                // Cảnh báo nếu ca chưa đủ nhân viên tối thiểu.
                if (currentStaffCount < 1) {
                    warnings.add(
                            currentDate + " - " + normalizedShiftCode
                                    + " - " + type
                                    + ": No available staff."
                    );
                }

                // Cảnh báo nếu tổng năng lực Driver chưa đủ.
                if (type == StaffType.DRIVER
                        && currentCapacity < pickupDemand) {
                    warnings.add(
                            currentDate + " - DRIVER: capacity "
                                    + currentCapacity + "/" + pickupDemand
                                    + " orders. Not enough Driver capacity."
                    );
                }
            }
        }

        shiftRepository.saveAll(newShifts);

        return new AutoGenerateResult(
                newShifts.size(),
                warnings
        );
    }

    // Đếm số đơn Pickup thuộc Hub theo NetworkVersion đang có hiệu lực.
    private long getPickupDemand(
            Long hubId,
            LocalDate workDate,
            List<String> warnings
    ) {
        var networkVersion = networkVersionRepository
                .findFirstByStatusAndEffectiveFromLessThanEqualOrderByEffectiveFromDescVersionNoDesc(
                        NetworkStatus.PUBLISHED,
                        workDate
                );

        if (networkVersion.isEmpty()) {
            warnings.add(
                    workDate + " - No published network version is effective."
            );
            return 0;
        }

        List<ServiceArea> serviceAreas = serviceAreaRepository
                .findByNetworkVersion_IdAndHub_Id(
                        networkVersion.get().getId(),
                        hubId
                );

        List<Long> wardIds = serviceAreas.stream()
                .map(area -> area.getWard().getId())
                .distinct()
                .toList();

        if (wardIds.isEmpty()) {
            warnings.add(
                    workDate + " - No service area is mapped to this hub."
            );
            return 0;
        }

        return shipmentOrderRepository
                .countByPickupDateAndStatusAndPickupWard_IdIn(
                        workDate,
                        OrderStatus.CONFIRMED,
                        wardIds
                );
    }

    // Tính tổng capacity Driver theo ngày, không tính trùng nhân viên.
    private long calculateCapacity(
            List<Shift> existingShifts,
            List<Shift> newShifts,
            LocalDate date,
            StaffType type
    ) {
        Set<Long> staffIds = new HashSet<>();

        existingShifts.stream()
                .filter(s -> s.getWorkDate().equals(date))
                .filter(s -> s.getStaff().getStaffType() == type)
                .forEach(s -> staffIds.add(s.getStaff().getId()));

        newShifts.stream()
                .filter(s -> s.getWorkDate().equals(date))
                .filter(s -> s.getStaff().getStaffType() == type)
                .forEach(s -> staffIds.add(s.getStaff().getId()));

        return staffIds.stream()
                .map(id -> {
                    StaffProfile staff = newShifts.stream()
                            .filter(s -> s.getStaff().getId().equals(id))
                            .map(Shift::getStaff)
                            .findFirst()
                            .orElseGet(() -> existingShifts.stream()
                                    .filter(s -> s.getStaff().getId().equals(id))
                                    .map(Shift::getStaff)
                                    .findFirst()
                                    .orElse(null));

                    return staff == null || staff.getDailyCapacity() == null
                            ? 0L : staff.getDailyCapacity().longValue();
                })
                .mapToLong(Long::longValue)
                .sum();
    }

    // Đếm nhân viên theo ngày và ca cụ thể.
    private long countAssignedStaffByShift(
            List<Shift> existingShifts,
            List<Shift> newShifts,
            LocalDate date,
            String shiftCode,
            StaffType type
    ) {
        Set<Long> staffIds = new HashSet<>();

        existingShifts.stream()
                .filter(s -> s.getWorkDate().equals(date))
                .filter(s -> s.getShiftCode().equalsIgnoreCase(shiftCode))
                .filter(s -> s.getStaff().getStaffType() == type)
                .forEach(s -> staffIds.add(s.getStaff().getId()));

        newShifts.stream()
                .filter(s -> s.getWorkDate().equals(date))
                .filter(s -> s.getShiftCode().equalsIgnoreCase(shiftCode))
                .filter(s -> s.getStaff().getStaffType() == type)
                .forEach(s -> staffIds.add(s.getStaff().getId()));

        return staffIds.size();
    }

    // Đếm số ca đã phân cho nhân viên để cân bằng lịch làm việc.
    private long countAssignedShifts(
            List<Shift> existingShifts,
            List<Shift> newShifts,
            Long staffId
    ) {
        return existingShifts.stream()
                .filter(s -> s.getStaff().getId().equals(staffId))
                .count()
                + newShifts.stream()
                .filter(s -> s.getStaff().getId().equals(staffId))
                .count();
    }

    public record AutoGenerateResult(
            int createdCount,
            List<String> warnings
    ) {}

    @Transactional
    public WorkSchedule publishSchedule(Long scheduleId, Long hubId) {
        WorkSchedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Schedule not found."));

        if (schedule.getHub() == null
                || !schedule.getHub().getId().equals(hubId)) {
            throw new IllegalArgumentException(
                    "You can only publish schedules of your hub."
            );
        }

        if (schedule.getStatus() != ScheduleStatus.DRAFT) {
            throw new IllegalStateException(
                    "Only draft schedules can be published."
            );
        }

        if (shiftRepository
                .findBySchedule_IdOrderByWorkDateAscStartTimeAsc(scheduleId)
                .isEmpty()) {
            throw new IllegalStateException(
                    "Cannot publish an empty schedule."
            );
        }

        List<StaffingStatus> staffingStatuses =
                getStaffingStatuses(scheduleId);

        List<StaffingStatus> insufficient = staffingStatuses.stream()
                .filter(status -> !status.enoughStaff())
                .toList();

        if (!insufficient.isEmpty()) {
            throw new IllegalStateException(
                    "Cannot publish schedule. Some shifts do not have enough staff."
            );
        }

        schedule.setStatus(ScheduleStatus.PUBLISHED);
        schedule.setPublishedAt(Instant.now());

        return scheduleRepository.save(schedule);
    }

    @Transactional(readOnly = true)
    public List<StaffingStatus> getStaffingStatuses(Long scheduleId) {

        WorkSchedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Schedule not found."));

        List<Shift> shifts = shiftRepository
                .findBySchedule_IdOrderByWorkDateAscStartTimeAsc(scheduleId);

        List<StaffingStatus> results = new ArrayList<>();

        for (LocalDate date = schedule.getFromDate();
             !date.isAfter(schedule.getToDate());
             date = date.plusDays(1)) {

            LocalDate currentDate = date;

            List<String> shiftCodes = shifts.stream()
                    .filter(s -> s.getWorkDate().equals(currentDate))
                    .map(s -> s.getShiftCode().toUpperCase())
                    .distinct()
                    .toList();

            for (String shiftCode : shiftCodes) {

                long driverCount = shifts.stream()
                        .filter(s -> s.getWorkDate().equals(currentDate))
                        .filter(s -> s.getShiftCode().equalsIgnoreCase(shiftCode))
                        .filter(s -> s.getStaff().getStaffType() == StaffType.DRIVER)
                        .count();

                long deliveryCount = shifts.stream()
                        .filter(s -> s.getWorkDate().equals(currentDate))
                        .filter(s -> s.getShiftCode().equalsIgnoreCase(shiftCode))
                        .filter(s -> s.getStaff().getStaffType() == StaffType.DELIVERY)
                        .count();

                results.add(new StaffingStatus(
                        currentDate,
                        shiftCode,
                        driverCount,
                        deliveryCount,
                        1,
                        1,
                        driverCount >= 1 && deliveryCount >= 1
                ));
            }
        }

        return results;
    }

    public record StaffingStatus(
            LocalDate workDate,
            String shiftCode,
            long driverCount,
            long deliveryCount,
            int driverMinimum,
            int deliveryMinimum,
            boolean enoughStaff
    ) {}
}

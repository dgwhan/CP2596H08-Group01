package com.example.logistics.fleet.service;

import com.example.logistics.entities.Hub;
import com.example.logistics.entities.Shift;
import com.example.logistics.entities.StaffProfile;
import com.example.logistics.entities.WorkSchedule;
import com.example.logistics.entities.enums.RequestStatus;
import com.example.logistics.entities.enums.ScheduleStatus;
import com.example.logistics.entities.enums.StaffStatus;
import com.example.logistics.entities.enums.StaffType;
import com.example.logistics.fleet.repository.LeaveRequestRepository;
import com.example.logistics.fleet.repository.ShiftRepository;
import com.example.logistics.fleet.repository.WorkScheduleRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ScheduleService {

    private final WorkScheduleRepository scheduleRepository;
    private final ShiftRepository shiftRepository;
    private final LeaveRequestRepository leaveRequestRepository;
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

        // Generate ID using the existing shared sequence.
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

    private static final int MORNING_DRIVER_MIN = 2;
    private static final int MORNING_DELIVERY_MIN = 2;

    private static final int AFTERNOON_DRIVER_MIN = 2;
    private static final int AFTERNOON_DELIVERY_MIN = 2;

    private static final int NIGHT_DRIVER_MIN = 1;
    private static final int NIGHT_DELIVERY_MIN = 1;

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

            for (String shiftCode : List.of(
                    "MORNING", "AFTERNOON", "NIGHT")) {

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

                int driverMin = switch (shiftCode) {
                    case "MORNING" -> MORNING_DRIVER_MIN;
                    case "AFTERNOON" -> AFTERNOON_DRIVER_MIN;
                    default -> NIGHT_DRIVER_MIN;
                };

                int deliveryMin = switch (shiftCode) {
                    case "MORNING" -> MORNING_DELIVERY_MIN;
                    case "AFTERNOON" -> AFTERNOON_DELIVERY_MIN;
                    default -> NIGHT_DELIVERY_MIN;
                };

                results.add(new StaffingStatus(
                        currentDate,
                        shiftCode,
                        driverCount,
                        deliveryCount,
                        driverMin,
                        deliveryMin,
                        driverCount >= driverMin
                                && deliveryCount >= deliveryMin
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

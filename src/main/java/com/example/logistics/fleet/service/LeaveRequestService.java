package com.example.logistics.fleet.service;

import com.example.logistics.entities.LeaveRequest;
import com.example.logistics.entities.Shift;
import com.example.logistics.entities.StaffProfile;
import com.example.logistics.entities.enums.RequestStatus;
import com.example.logistics.entities.enums.StaffType;
import com.example.logistics.fleet.repository.DispatcherStaffRepository;
import com.example.logistics.fleet.repository.DriverRepository;
import com.example.logistics.fleet.repository.LeaveRequestRepository;
import com.example.logistics.fleet.repository.ShiftRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class LeaveRequestService {

    private final LeaveRequestRepository leaveRequestRepository;
    private final DriverRepository driverRepository;
    private final ShiftRepository shiftRepository;
    private final DispatcherStaffRepository dispatcherStaffRepository;
    private final ScheduleService scheduleService;

    @Transactional(readOnly = true)
    public List<LeaveRequest> getMyRequests(String email) {
        StaffProfile staff = getStaffByEmail(email);

        return leaveRequestRepository
                .findByStaff_IdOrderByFromDateDesc(staff.getId());
    }

    @Transactional
    public void createRequest(
            String email,
            LocalDate fromDate,
            LocalDate toDate,
            String reason
    ) {
        StaffProfile staff = getStaffByEmail(email);

        if (fromDate == null || toDate == null
                || fromDate.isAfter(toDate)) {
            throw new IllegalArgumentException("Invalid leave date range.");
        }

        if (fromDate.isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("Leave date cannot be in the past.");
        }

        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Please enter a leave reason.");
        }

        if (reason.trim().length() > 255) {
            throw new IllegalArgumentException("Leave reason cannot exceed 255 characters.");
        }

        List<LeaveRequest> existing =
                leaveRequestRepository.findByStaff_IdOrderByFromDateDesc(staff.getId());

        boolean duplicated = existing.stream().anyMatch(request ->
                (request.getStatus() == RequestStatus.PENDING
                        || request.getStatus() == RequestStatus.APPROVED)
                        && !fromDate.isAfter(request.getToDate())
                        && !toDate.isBefore(request.getFromDate())
        );

        if (duplicated) {
            throw new IllegalArgumentException(
                    "You already have a pending or approved leave request during this period."
            );
        }

        LeaveRequest request = new LeaveRequest();
        request.setStaff(staff);
        request.setFromDate(fromDate);
        request.setToDate(toDate);
        request.setReason(reason.trim());
        request.setStatus(RequestStatus.PENDING);

        leaveRequestRepository.save(request);
    }

    // Dispatcher chỉ xem đơn chờ duyệt thuộc Hub của mình
    @Transactional(readOnly = true)
    public List<LeaveRequest> getPendingRequests(Long hubId) {
        return leaveRequestRepository
                .findByStaff_Hub_IdAndStatusOrderByFromDateAsc(
                        hubId,
                        RequestStatus.PENDING
                );
    }

    @Transactional(readOnly = true)
    public List<LeaveRequest> getAllRequests(Long hubId) {
        return leaveRequestRepository
                .findOverlappingRequests(
                        hubId,
                        LocalDate.of(2000, 1, 1),
                        LocalDate.of(2100, 12, 31),
                        RequestStatus.PENDING
                );
    }

    @Transactional
    public String approveRequest(Long requestId, String dispatcherEmail) {
        LeaveRequest request = getRequest(requestId);
        StaffProfile dispatcher = getDispatcherByEmail(dispatcherEmail);

        checkDispatcherHub(request, dispatcher);

        if (request.getStatus() != RequestStatus.PENDING) {
            throw new IllegalArgumentException(
                    "This request has already been processed."
            );
        }

        List<Shift> affectedShifts =
                shiftRepository.findByStaff_IdAndWorkDateBetweenOrderByWorkDateAscStartTimeAsc(
                        request.getStaff().getId(),
                        request.getFromDate(),
                        request.getToDate()
                );

        Set<ShiftKey> affectedShiftKeys = affectedShifts.stream()
                .map(shift -> new ShiftKey(
                        shift.getSchedule().getId(),
                        shift.getWorkDate(),
                        shift.getShiftCode()
                ))
                .collect(Collectors.toSet());

        boolean understaffed = affectedShiftKeys.stream().anyMatch(key -> {
            List<ScheduleService.StaffingStatus> statuses =
                    scheduleService.getStaffingStatuses(key.scheduleId());

            return statuses.stream()
                    .filter(status ->
                            status.workDate().equals(key.workDate())
                                    && status.shiftCode().equalsIgnoreCase(key.shiftCode())
                    )
                    .anyMatch(status -> {
                        long drivers = status.driverCount();
                        long deliveries = status.deliveryCount();

                        if (request.getStaff().getStaffType() == StaffType.DRIVER) {
                            drivers--;
                        } else if (request.getStaff().getStaffType() == StaffType.DELIVERY) {
                            deliveries--;
                        }

                        return drivers < status.driverMinimum()
                                || deliveries < status.deliveryMinimum();
                    });
        });

        if (understaffed) {
            throw new IllegalArgumentException(
                    "Cannot approve this leave request because staffing would fall below the minimum for one or more shifts."
            );
        }

        request.setStatus(RequestStatus.APPROVED);
        request.setDecidedBy(dispatcher.getUser());

        leaveRequestRepository.save(request);

        return "Leave request approved successfully.";
    }

    @Transactional
    public void rejectRequest(Long requestId, String dispatcherEmail) {
        LeaveRequest request = getRequest(requestId);
        StaffProfile dispatcher = getDispatcherByEmail(dispatcherEmail);

        checkDispatcherHub(request, dispatcher);

        if (request.getStatus() != RequestStatus.PENDING) {
            throw new IllegalArgumentException(
                    "This request has already been processed."
            );
        }

        request.setStatus(RequestStatus.REJECTED);
        request.setDecidedBy(dispatcher.getUser());

        leaveRequestRepository.save(request);
    }

    private StaffProfile getStaffByEmail(String email) {
        return driverRepository.findByUserEmail(email)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No staff profile is linked to this account."
                ));
    }

    private StaffProfile getDispatcherByEmail(String email) {
        return dispatcherStaffRepository.findByLoginEmail(email)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Dispatcher profile not found."
                ));
    }

    // Kiểm tra Dispatcher và nhân viên có cùng Hub
    private void checkDispatcherHub(
            LeaveRequest request,
            StaffProfile dispatcher
    ) {
        if (dispatcher == null || dispatcher.getUser() == null) {
            throw new IllegalArgumentException("Invalid dispatcher account.");
        }

        if (dispatcher.getHub() == null
                || request.getStaff().getHub() == null
                || !dispatcher.getHub().getId()
                        .equals(request.getStaff().getHub().getId())) {
            throw new IllegalArgumentException(
                    "You cannot process leave requests from another hub."
            );
        }
    }

    private LeaveRequest getRequest(Long requestId) {
        return leaveRequestRepository.findById(requestId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Leave request not found."
                ));
    }

    private record ShiftKey(
            Long scheduleId,
            LocalDate workDate,
            String shiftCode
    ) {}
}

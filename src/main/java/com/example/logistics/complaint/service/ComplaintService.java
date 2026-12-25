package com.example.logistics.complaint.service;

import com.example.logistics.auth.repository.UserAccountRepository;
import com.example.logistics.common.audit.AuditService;
import com.example.logistics.common.util.Forms;
import com.example.logistics.complaint.dto.ComplaintForm;
import com.example.logistics.complaint.dto.ComplaintView;
import com.example.logistics.complaint.repository.CompensationRepository;
import com.example.logistics.complaint.repository.ComplaintEvidenceRepository;
import com.example.logistics.complaint.repository.ComplaintHistoryRepository;
import com.example.logistics.complaint.repository.ComplaintRepository;
import com.example.logistics.entities.Compensation;
import com.example.logistics.entities.Complaint;
import com.example.logistics.entities.ComplaintEvidence;
import com.example.logistics.entities.ComplaintHistory;
import com.example.logistics.entities.Customer;
import com.example.logistics.entities.OrderStatusHistory;
import com.example.logistics.entities.ShipmentOrder;
import com.example.logistics.entities.UserAccount;
import com.example.logistics.entities.enums.CompensationMethod;
import com.example.logistics.entities.enums.CompensationStatus;
import com.example.logistics.entities.enums.ComplaintAction;
import com.example.logistics.entities.enums.ComplaintStatus;
import com.example.logistics.entities.enums.ComplaintType;
import com.example.logistics.entities.enums.OrderStatus;
import com.example.logistics.order.repository.OrderStatusHistoryRepository;
import com.example.logistics.sender.service.DocumentStore;
import com.example.logistics.sender.service.SenderService;
import com.example.logistics.tracking.repository.ShipmentOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** SND-4: Sender tạo khiếu nại, Admin giải quyết một lần. */
@Service
@RequiredArgsConstructor
public class ComplaintService {
    public static final int MAX_FILES = 3;
    // đơn không có hợp đồng: dùng mức mặc định của contract.complaint_deadline_days
    private static final int DEFAULT_DEADLINE_DAYS = 7;
    private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
    // KARGO chưa nhận đơn nên chưa có gì để khiếu nại
    private static final Set<OrderStatus> NOT_ACCEPTED = EnumSet.of(
            OrderStatus.DRAFT, OrderStatus.PENDING, OrderStatus.REJECTED, OrderStatus.CANCELLED);

    private final ComplaintRepository complaints;
    private final ComplaintEvidenceRepository evidence;
    private final ComplaintHistoryRepository history;
    private final CompensationRepository compensations;
    private final ShipmentOrderRepository orders;
    private final OrderStatusHistoryRepository orderHistory;
    private final SenderService senders;
    private final UserAccountRepository users;
    private final DocumentStore documents;
    private final AuditService audit;
    private final ApplicationEventPublisher events;

    /** Lý do đơn không khiếu nại được, null là được. */
    @Transactional(readOnly = true)
    public String problem(ShipmentOrder o) {
        if (NOT_ACCEPTED.contains(o.getStatus())) return "KARGO has not accepted this order, so there is nothing to complain about.";
        if (o.getStatus() != OrderStatus.DELIVERED) return null; // chưa giao thì không giới hạn thời gian
        Instant deliveredAt = orderHistory
                .findFirstByOrderIdAndToStatusOrderByIdDesc(o.getId(), OrderStatus.DELIVERED)
                .map(OrderStatusHistory::getChangedAt).orElse(o.getUpdatedAt());
        // đơn truyền vào có thể đã rời session, nên không đọc hợp đồng lazy từ nó
        int days = o.getContract() == null ? DEFAULT_DEADLINE_DAYS : orders.complaintDeadlineDays(o.getId());
        LocalDate deadline = LocalDate.ofInstant(deliveredAt, VN).plusDays(days);
        return LocalDate.now(VN).isAfter(deadline)
                ? "The " + days + "-day complaint period of this order has ended." : null;
    }

    @Transactional
    public String submit(String email, String waybillNo, ComplaintForm form, List<MultipartFile> uploads) {
        Customer sender = senders.current(email);
        // khóa đơn: hai lần gửi cùng lúc không tạo trùng loại
        ShipmentOrder o = orders.lockByWaybillNo(waybillNo)
                .filter(x -> x.getCustomer().getId().equals(sender.getId()))
                .orElseThrow(() -> new IllegalArgumentException("Order not found."));
        String problem = problem(o);
        if (problem != null) throw new IllegalStateException(problem);
        if (complaints.existsByOrderIdAndComplaintTypeAndStatus(o.getId(), form.getType(), ComplaintStatus.OPEN)) {
            throw new IllegalStateException("This order already has an open complaint of this type.");
        }
        // ô chọn tệp để trống vẫn gửi lên một tệp rỗng
        List<MultipartFile> files = uploads == null ? List.of()
                : uploads.stream().filter(f -> !f.isEmpty()).toList();
        if (files.size() > MAX_FILES) throw new IllegalArgumentException("Attach at most " + MAX_FILES + " files.");

        UserAccount actor = user(email);
        Complaint c = new Complaint();
        c.setOrder(o);
        c.setCreatedBy(actor);
        c.setComplaintNo(complaints.nextComplaintNo());
        c.setComplaintType(form.getType());
        c.setDescription(form.getDescription().trim());
        c.setClaimAmount(form.getClaimAmount());
        c.setStatus(ComplaintStatus.OPEN);
        complaints.save(c);
        for (MultipartFile f : files) {
            String name = documents.save(f);
            ComplaintEvidence e = new ComplaintEvidence();
            e.setComplaint(c);
            e.setFileUrl(name);
            e.setFileType(name.substring(name.lastIndexOf('.') + 1));
            evidence.save(e);
        }
        record(c, actor, ComplaintAction.CREATED, "Submitted");
        if (c.getComplaintType() == ComplaintType.COD_MISMATCH) orders.setHoldFromRecon(o.getId(), true);
        return c.getComplaintNo();
    }

    @Transactional
    public void accept(String adminEmail, String complaintNo, BigDecimal amount) {
        Complaint c = open(complaintNo);
        if (amount == null || amount.signum() < 0 || amount.stripTrailingZeros().scale() > 0) {
            throw new IllegalArgumentException("Enter the approved amount as a whole number in VND.");
        }
        if (amount.compareTo(c.getClaimAmount()) > 0) {
            throw new IllegalArgumentException("The approved amount cannot be more than the claim.");
        }
        UserAccount admin = user(adminEmail);
        if (amount.signum() > 0) {
            Compensation comp = new Compensation();
            comp.setComplaint(c);
            comp.setApprovedBy(admin);
            comp.setMethod(CompensationMethod.DISCOUNT); // Accountant hạch toán bằng điều chỉnh giảm
            comp.setAmount(amount);
            comp.setStatus(CompensationStatus.APPROVED); // ISSUED khi đã hạch toán
            compensations.save(comp);
        }
        resolve(c, admin, ComplaintStatus.RESOLVED,
                String.format(Locale.US, "Accepted, compensation %,.0f VND", amount));
    }

    @Transactional
    public void reject(String adminEmail, String complaintNo, String reason) {
        resolve(open(complaintNo), user(adminEmail), ComplaintStatus.REJECTED, Forms.required(reason, 255, "Reason"));
    }

    @Transactional(readOnly = true)
    public ComplaintView view(Complaint c) {
        ComplaintHistory done = history
                .findFirstByComplaintIdAndComplaintAction(c.getId(), ComplaintAction.RESOLVED).orElse(null);
        return new ComplaintView(c, evidence.findByComplaintIdOrderById(c.getId()),
                LocalDateTime.ofInstant(c.getCreatedAt(), VN),
                done == null ? null : LocalDateTime.ofInstant(done.getCreatedAt(), VN),
                compensations.findByComplaintId(c.getId()).map(Compensation::getAmount).orElse(BigDecimal.ZERO),
                c.getStatus() == ComplaintStatus.REJECTED && done != null ? done.getNote() : null);
    }

    private void resolve(Complaint c, UserAccount admin, ComplaintStatus result, String note) {
        c.setStatus(result);
        record(c, admin, ComplaintAction.RESOLVED, note);
        if (c.getComplaintType() == ComplaintType.COD_MISMATCH) orders.setHoldFromRecon(c.getOrder().getId(), false);
        audit.record(admin, "COMPLAINT", c.getId(), result == ComplaintStatus.RESOLVED ? "ACCEPT" : "REJECT",
                Map.of("status", ComplaintStatus.OPEN), Map.of("status", result, "note", note));
        events.publishEvent(new ComplaintResolved(c.getOrder().getCustomer().getEmail(), c.getComplaintNo(),
                result == ComplaintStatus.REJECTED ? "Rejected. " + note : note));
    }

    private Complaint open(String complaintNo) {
        Complaint c = complaints.lockByComplaintNo(complaintNo)
                .orElseThrow(() -> new IllegalArgumentException("Complaint not found."));
        if (c.getStatus() != ComplaintStatus.OPEN) {
            throw new IllegalStateException("Complaint " + complaintNo + " was already resolved.");
        }
        return c;
    }

    private void record(Complaint c, UserAccount actor, ComplaintAction action, String note) {
        ComplaintHistory h = new ComplaintHistory();
        h.setComplaint(c);
        h.setActor(actor);
        h.setComplaintAction(action);
        h.setNote(note);
        h.setCreatedAt(Instant.now());
        history.save(h);
    }

    private UserAccount user(String email) {
        return users.findByEmailIgnoreCase(email).orElseThrow();
    }
}

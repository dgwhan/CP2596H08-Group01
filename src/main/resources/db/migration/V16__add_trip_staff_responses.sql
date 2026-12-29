-- Module: Điều phối - Phân công nhân viên cho chuyến xe (SCRUM-102)
-- Mục đích:Lưu trạng thái phản hồi riêng của Driver và Delivery đối với chuyến xe được Dispatcher phân công.

ALTER TABLE trip
    ADD COLUMN primary_staff_response varchar(20)
        NOT NULL DEFAULT 'PENDING',
    ADD COLUMN assistant_staff_response varchar(20)
        NOT NULL DEFAULT 'PENDING',
    ADD COLUMN primary_staff_reject_reason varchar(255),
    ADD COLUMN assistant_staff_reject_reason varchar(255);

-- Giữ trạng thái xác nhận cho các chuyến xe đã tồn tại.
UPDATE trip
SET primary_staff_response = 'ACCEPTED',
    assistant_staff_response = 'ACCEPTED'
WHERE status IN ('ASSIGNED', 'IN_PROGRESS', 'COMPLETED');

-- Chỉ cho phép các trạng thái phản hồi hợp lệ.
ALTER TABLE trip
    ADD CONSTRAINT ck_trip_primary_staff_response
        CHECK (primary_staff_response IN ('PENDING', 'ACCEPTED', 'REJECTED')),
    ADD CONSTRAINT ck_trip_assistant_staff_response
        CHECK (assistant_staff_response IN ('PENDING', 'ACCEPTED', 'REJECTED'));

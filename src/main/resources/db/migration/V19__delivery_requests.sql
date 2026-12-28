-- SND-3, EXE-4: Sender yêu cầu giao lại, sửa người nhận hoặc hoàn sớm khi KARGO đang giữ hàng
ALTER TYPE change_type ADD VALUE IF NOT EXISTS 'REDELIVER';
ALTER TYPE change_type ADD VALUE IF NOT EXISTS 'RETURN';
-- mỗi đơn chỉ một yêu cầu chờ duyệt, kể cả khi gửi hai lần cùng lúc
CREATE UNIQUE INDEX uq_order_change_request_pending ON order_change_request (order_id) WHERE status = 'PENDING';

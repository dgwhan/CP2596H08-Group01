-- SND-1: mỗi loại yêu cầu chỉ có một yêu cầu Chờ xác minh tại một thời điểm.
-- Kiểm tra ở service không chặn được hai request gửi cùng lúc, nên chặn thêm ở database.
UPDATE change_request c
SET status = 'CANCELLED', review_note = 'Duplicate request', updated_at = now()
WHERE c.status = 'PENDING'
  AND EXISTS (SELECT 1 FROM change_request o
              WHERE o.customer_id = c.customer_id AND o.entity_type = c.entity_type
                AND o.status = 'PENDING' AND o.id < c.id);

CREATE UNIQUE INDEX uq_change_request_pending ON change_request (customer_id, entity_type)
    WHERE status = 'PENDING';

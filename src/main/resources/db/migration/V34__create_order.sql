-- SND-2: tạo đơn hàng.

-- Mã vận đơn KG + 10 chữ số, cấp trong cùng transaction tạo đơn.
CREATE SEQUENCE waybill_no_seq;

-- Sender không có hợp đồng tạo đơn theo bảng giá công khai (SND-1).
ALTER TABLE shipment_order ALTER COLUMN contract_id DROP NOT NULL;

-- Đơn Nháp lưu được khi chưa tính được phí; gửi cho KARGO thì bắt buộc có bảng giá.
ALTER TABLE shipment_order ALTER COLUMN price_table_id DROP NOT NULL;
ALTER TABLE shipment_order ADD CONSTRAINT ck_shipment_order_priced
    CHECK (price_table_id IS NOT NULL OR status IN ('DRAFT', 'CANCELLED'));

-- Yêu cầu vận chuyển: hàng dễ vỡ (phụ phí FRAGILE).
ALTER TABLE shipment_order ADD COLUMN is_fragile boolean NOT NULL DEFAULT false;

-- SND-1 / ACC-1: bảng giá công khai cho Sender không có hợp đồng.
-- Bảng áp dụng = bảng công khai ACTIVE đang trong hiệu lực, effective_from mới nhất.
ALTER TABLE price_table ADD COLUMN is_public boolean NOT NULL DEFAULT false;

UPDATE price_table SET is_public = true WHERE code = 'PT-2026-STD';

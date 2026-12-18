-- Seed V15 ghi phụ phí phần trăm dạng phân số (0.08) trong khi code tính theo số phần trăm (8 = 8%),
-- nên phí bị thấp đi 100 lần. Đơn đã tạo giữ nguyên phí đã chụp trong order_fee_line.
-- Bảng giá đã phát hành bị trigger V18 khóa; chỉ mở khóa trong transaction này.
SELECT set_config('app.bypass_price_guard', 'true', true);

UPDATE surcharge s
SET value = v.new_value, updated_at = now()
FROM price_table t,
     (VALUES ('PT-2026-STD', 'FUEL',    0.08,  8.0),
             ('PT-2026-STD', 'COD_FEE', 0.015, 1.5),
             ('PT-2026-VIP', 'FUEL',    0.05,  5.0),
             ('PT-2026-VIP', 'COD_FEE', 0.01,  1.0)) AS v (table_code, code, old_value, new_value)
WHERE t.id = s.price_table_id
  AND t.code = v.table_code
  AND s.code = v.code
  AND s.calc_type = 'PERCENT'
  AND s.value = v.old_value; -- mức đã được sửa tay thì giữ nguyên

SELECT set_config('app.bypass_price_guard', 'false', true);

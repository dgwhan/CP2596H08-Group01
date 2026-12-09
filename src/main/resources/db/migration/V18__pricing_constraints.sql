-- =====================================================================
-- V18__pricing_constraints.sql  (PostgreSQL)
-- Phase ACC-1: tạo bảng giá nháp, nhập đơn giá theo vùng đi, vùng đến,
-- dịch vụ, bậc cân.
-- Bổ sung ràng buộc cho price_table, price_rate, surcharge (V5):
--   1. Đơn giá phải lớn hơn 0.
--   2. Bậc cân không chồng nhau trong cùng (bảng giá, vùng đi, vùng đến, dịch vụ).
--   3. Chỉ sửa đơn giá và phụ phí khi bảng giá còn DRAFT.
--   4. Bảng giá chỉ đổi trạng thái DRAFT -> ACTIVE -> EXPIRED.
-- Yêu cầu: PostgreSQL có extension btree_gist (hỗ trợ kiểu enum).
-- =====================================================================

CREATE EXTENSION IF NOT EXISTS btree_gist;

-- 1. Kiểm tra tính hợp lệ của đơn giá
ALTER TABLE price_rate DROP CONSTRAINT IF EXISTS ck_price_rate_price;
ALTER TABLE price_rate ADD CONSTRAINT ck_price_rate_price
    CHECK (base_price > 0 AND (extra_price_per_kg IS NULL OR extra_price_per_kg >= 0));

-- 2. Chống chồng lấn bậc cân bằng khoảng nửa mở [from, to)
ALTER TABLE price_rate DROP CONSTRAINT IF EXISTS ex_price_rate_weight_overlap;
ALTER TABLE price_rate ADD CONSTRAINT ex_price_rate_weight_overlap
    EXCLUDE USING gist (
        price_table_id WITH =,
        from_zone_id WITH =,
        to_zone_id WITH =,
        service_type WITH =,
        numrange(weight_from_kg, weight_to_kg, '[)') WITH &&
    );

-- 3. Khóa các bảng con (price_rate, surcharge) khi bảng cha không còn DRAFT (hỗ trợ Session Bypass)
CREATE OR REPLACE FUNCTION fn_assert_price_table_draft(p_price_table_id bigint) RETURNS void AS $$
DECLARE
    v_status price_status;
BEGIN
    -- Cho phép DBA mở khóa tạm thời trong 1 transaction cục bộ để sửa lỗi khẩn cấp (hotfix)
    IF current_setting('app.bypass_price_guard', true) = 'true' THEN
        RETURN;
    END IF;

    SELECT status INTO v_status FROM price_table WHERE id = p_price_table_id;
    IF v_status IS DISTINCT FROM 'DRAFT' THEN
        RAISE EXCEPTION 'Price table % is not in DRAFT status and cannot be modified; clone it into a new version instead', p_price_table_id
            USING ERRCODE = 'check_violation';
    END IF;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION fn_guard_price_children() RETURNS trigger AS $$
BEGIN
    -- Kiểm tra bảng giá cũ trước khi sửa hoặc xóa
    IF TG_OP IN ('UPDATE', 'DELETE') THEN
        PERFORM fn_assert_price_table_draft(OLD.price_table_id);
    END IF;
    -- Kiểm tra bảng giá mới trước khi thêm hoặc cập nhật
    IF TG_OP IN ('INSERT', 'UPDATE') THEN
        PERFORM fn_assert_price_table_draft(NEW.price_table_id);
    END IF;
    RETURN COALESCE(NEW, OLD);
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_price_rate_guard ON price_rate;
CREATE TRIGGER trg_price_rate_guard
    BEFORE INSERT OR UPDATE OR DELETE ON price_rate
    FOR EACH ROW EXECUTE FUNCTION fn_guard_price_children();

DROP TRIGGER IF EXISTS trg_surcharge_guard ON surcharge;
CREATE TRIGGER trg_surcharge_guard
    BEFORE INSERT OR UPDATE OR DELETE ON surcharge
    FOR EACH ROW EXECUTE FUNCTION fn_guard_price_children();

-- 4. Quản lý máy trạng thái vòng đời bảng giá (hỗ trợ Session Bypass)
CREATE OR REPLACE FUNCTION fn_guard_price_table() RETURNS trigger AS $$
BEGIN
    -- Cho phép DBA mở khóa tạm thời trong 1 transaction cục bộ để sửa lỗi khẩn cấp (hotfix)
    IF current_setting('app.bypass_price_guard', true) = 'true' THEN
        RETURN COALESCE(NEW, OLD);
    END IF;

    -- Cấm xóa bảng giá đã phát hành
    IF TG_OP = 'DELETE' THEN
        IF OLD.status <> 'DRAFT' THEN
            RAISE EXCEPTION 'Cannot delete a published price table (status: %)', OLD.status
                USING ERRCODE = 'check_violation';
        END IF;
        RETURN OLD;
    END IF;

    -- Trường hợp giữ nguyên trạng thái: cấm sửa các thông tin lõi nếu không phải bản nháp
    IF OLD.status = NEW.status THEN
        IF OLD.status <> 'DRAFT'
           AND (NEW.code, NEW.effective_from, NEW.volumetric_divisor)
               IS DISTINCT FROM (OLD.code, OLD.effective_from, OLD.volumetric_divisor) THEN
            RAISE EXCEPTION 'Cannot modify code, effective_from, or volumetric_divisor of a published price table'
                USING ERRCODE = 'check_violation';
        END IF;
    -- Trường hợp đổi trạng thái: chỉ cho phép đi theo luồng DRAFT -> ACTIVE -> EXPIRED
    ELSIF NOT ((OLD.status = 'DRAFT'  AND NEW.status = 'ACTIVE')
            OR (OLD.status = 'ACTIVE' AND NEW.status = 'EXPIRED')) THEN
        RAISE EXCEPTION 'Invalid price table status transition: % -> %', OLD.status, NEW.status
            USING ERRCODE = 'check_violation';
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_price_table_guard ON price_table;
CREATE TRIGGER trg_price_table_guard
    BEFORE UPDATE OR DELETE ON price_table
    FOR EACH ROW EXECUTE FUNCTION fn_guard_price_table();
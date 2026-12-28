-- SND-4: khiếu nại sai COD, mã khiếu nại tự tăng, ngày tạo.
ALTER TYPE complaint_type ADD VALUE IF NOT EXISTS 'COD_MISMATCH';
CREATE SEQUENCE complaint_no_seq;
ALTER TABLE complaint ADD COLUMN created_at timestamptz NOT NULL DEFAULT now();

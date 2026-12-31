-- EXE-1, EXE-2, EXE-4: hiện trường tự tạo sự cố cho DSP-4, cần biết lúc phát sinh
ALTER TABLE incident ADD COLUMN created_at timestamptz NOT NULL DEFAULT now();

-- SND-2: đơn Nháp. Để riêng một file vì giá trị enum mới chỉ dùng được sau khi commit.
ALTER TYPE order_status ADD VALUE IF NOT EXISTS 'DRAFT' BEFORE 'PENDING';

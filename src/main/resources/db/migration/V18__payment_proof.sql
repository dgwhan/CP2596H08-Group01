-- ACC-3: chứng từ chuyển khoản do Sender gửi, chỉ thành payment khi Accountant xác nhận đã nhận tiền
CREATE TABLE payment_proof (
    id           bigint         PRIMARY KEY,
    invoice_id   bigint         NOT NULL REFERENCES invoice (id),
    submitted_by bigint         NOT NULL REFERENCES user_account (id),
    reviewed_by  bigint         REFERENCES user_account (id),
    amount       numeric(18,2)  NOT NULL CHECK (amount > 0),
    paid_on      date           NOT NULL,
    reference_no varchar(50)    NOT NULL,
    document_url varchar(500)   NOT NULL,
    status       request_status NOT NULL,
    review_note  varchar(255),
    created_at   timestamptz    NOT NULL,
    updated_at   timestamptz    NOT NULL
);
CREATE INDEX ix_payment_proof_invoice ON payment_proof (invoice_id);
-- mỗi hóa đơn chỉ một chứng từ đang chờ, kể cả khi gửi hai lần cùng lúc
CREATE UNIQUE INDEX uq_payment_proof_pending ON payment_proof (invoice_id) WHERE status = 'PENDING';

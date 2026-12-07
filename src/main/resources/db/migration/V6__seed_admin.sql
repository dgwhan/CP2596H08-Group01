CREATE EXTENSION IF NOT EXISTS pgcrypto;

INSERT INTO role (code, name) VALUES
  ('ADMIN', 'Admin'), ('SENDER', 'Sender'), ('DISPATCHER', 'Dispatcher'),
  ('DRIVER', 'Driver'), ('DELIVERYPERSON', 'Delivery person'), ('ACCOUNTANT', 'Accountant');

INSERT INTO user_account (id, role_id, email, password_hash)
SELECT 1, id, 'admin@kargo.vn', crypt('Admin@123', gen_salt('bf', 10))
FROM role WHERE code = 'ADMIN';
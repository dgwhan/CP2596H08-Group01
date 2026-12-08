ALTER TABLE user_account ADD COLUMN must_change_password boolean NOT NULL DEFAULT false;
ALTER TABLE customer ADD COLUMN representative_name varchar(150),
                     ADD COLUMN contact_name varchar(150);
CREATE SEQUENCE app_id_seq START 1000;
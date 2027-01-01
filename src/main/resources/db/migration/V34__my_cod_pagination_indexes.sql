-- Staff collection history and pending balance summaries.
CREATE INDEX ix_cod_collection_staff_collected_id
    ON cod_collection (staff_id, collected_at DESC, id DESC);
CREATE INDEX ix_cod_collection_staff_status
    ON cod_collection (staff_id, status);

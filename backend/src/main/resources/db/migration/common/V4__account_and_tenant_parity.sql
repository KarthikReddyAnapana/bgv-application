ALTER TABLE users ADD COLUMN IF NOT EXISTS ps_number VARCHAR(50);
ALTER TABLE bgv_requests ADD COLUMN IF NOT EXISTS organization_id VARCHAR(36);
ALTER TABLE bgv_requests ADD COLUMN IF NOT EXISTS created_by_user_id VARCHAR(36);
ALTER TABLE bgv_request_history ADD COLUMN IF NOT EXISTS organization_id VARCHAR(36);
ALTER TABLE bgv_request_history ADD COLUMN IF NOT EXISTS actor_user_id VARCHAR(36);
ALTER TABLE bgv_request_history ADD COLUMN IF NOT EXISTS interim_date VARCHAR(10);
ALTER TABLE bgv_request_history ADD COLUMN IF NOT EXISTS interim_status VARCHAR(100);
ALTER TABLE bgv_request_history ADD COLUMN IF NOT EXISTS final_bgv_date VARCHAR(10);
ALTER TABLE bgv_request_history ADD COLUMN IF NOT EXISTS final_bgv_status VARCHAR(100);

CREATE UNIQUE INDEX IF NOT EXISTS idx_users_email_unique ON users(email);
CREATE UNIQUE INDEX IF NOT EXISTS idx_users_ps_number_unique ON users(ps_number);
CREATE UNIQUE INDEX IF NOT EXISTS idx_bgv_requests_candidate_unique ON bgv_requests(candidate_id);
CREATE UNIQUE INDEX IF NOT EXISTS idx_bgv_requests_resource_ps_unique ON bgv_requests(resource_ps_no);
CREATE INDEX IF NOT EXISTS idx_bgv_requests_organization ON bgv_requests(organization_id);
CREATE INDEX IF NOT EXISTS idx_bgv_history_organization ON bgv_request_history(organization_id);

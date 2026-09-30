-- V17: Create tbl_tasks table for Multi-Agent Supervisor & State Persistence
CREATE TABLE IF NOT EXISTS tbl_tasks (
    task_id VARCHAR(64) PRIMARY KEY,
    user_request TEXT NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    current_agent VARCHAR(32) NOT NULL DEFAULT 'planner',
    retry_count INTEGER NOT NULL DEFAULT 0,
    last_error TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_tbl_tasks_status ON tbl_tasks(status);

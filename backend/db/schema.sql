-- Social Screentime PostgreSQL Schema (MVP v1)
-- Server-authoritative shared-budget accounting (ADR-002)

CREATE TABLE IF NOT EXISTS users (
  id UUID PRIMARY KEY,
  google_sub TEXT UNIQUE,
  display_name TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS groups (
  id UUID PRIMARY KEY,
  name TEXT NOT NULL,
  invite_code TEXT UNIQUE NOT NULL,
  iana_timezone TEXT NOT NULL,
  pending_timezone TEXT,
  pending_timezone_after_date DATE,
  daily_allowance_seconds INTEGER NOT NULL CHECK (daily_allowance_seconds > 0),
  created_by UUID NOT NULL REFERENCES users(id),
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS group_members (
  id UUID PRIMARY KEY,
  group_id UUID NOT NULL REFERENCES groups(id) ON DELETE CASCADE,
  user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  role TEXT NOT NULL CHECK (role IN ('ADMIN', 'MEMBER')),
  joined_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  left_at TIMESTAMPTZ,
  share_usage_consent BOOLEAN NOT NULL DEFAULT FALSE,
  UNIQUE (group_id, user_id)
);

CREATE TABLE IF NOT EXISTS daily_periods (
  id UUID PRIMARY KEY,
  group_id UUID NOT NULL REFERENCES groups(id) ON DELETE CASCADE,
  period_date DATE NOT NULL,
  iana_timezone TEXT NOT NULL,
  daily_allowance_seconds INTEGER NOT NULL CHECK (daily_allowance_seconds > 0),
  consumed_seconds INTEGER NOT NULL DEFAULT 0,
  is_exhausted BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  UNIQUE (group_id, period_date)
);

CREATE TABLE IF NOT EXISTS usage_events (
  id UUID PRIMARY KEY,
  event_id UUID UNIQUE NOT NULL,
  group_id UUID NOT NULL REFERENCES groups(id) ON DELETE CASCADE,
  member_id UUID NOT NULL REFERENCES group_members(id) ON DELETE CASCADE,
  app_id TEXT NOT NULL CHECK (app_id = 'com.instagram.android'),
  started_at TIMESTAMPTZ NOT NULL,
  effective_started_at TIMESTAMPTZ NOT NULL,
  duration_seconds INTEGER NOT NULL CHECK (duration_seconds BETWEEN 1 AND 300),
  period_date DATE NOT NULL,
  is_offline_reconciliation BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_usage_events_group_period
  ON usage_events (group_id, period_date);

CREATE TABLE IF NOT EXISTS tracking_health (
  id UUID PRIMARY KEY,
  group_id UUID NOT NULL REFERENCES groups(id) ON DELETE CASCADE,
  member_id UUID NOT NULL REFERENCES group_members(id) ON DELETE CASCADE,
  status TEXT NOT NULL CHECK (
    status IN ('ACTIVE', 'DELAYED', 'PERMISSION_REVOKED', 'UNAVAILABLE', 'EXHAUSTED')
  ),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  UNIQUE (group_id, member_id)
);

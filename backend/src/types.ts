export type TrackingHealth =
  | 'ACTIVE'
  | 'DELAYED'
  | 'PERMISSION_REVOKED'
  | 'UNAVAILABLE'
  | 'EXHAUSTED';

export const VALID_TRACKING_HEALTH = new Set<TrackingHealth>([
  'ACTIVE',
  'DELAYED',
  'PERMISSION_REVOKED',
  'UNAVAILABLE',
  'EXHAUSTED',
]);

export const INSTAGRAM_APP_ID = 'com.instagram.android';

export interface AuthUser {
  userId: string;
  displayName: string;
}

export interface Group {
  id: string;
  name: string;
  inviteCode: string;
  ianaTimezone: string;
  pendingTimezone: string | null;
  pendingTimezoneAfterDate: string | null;
  dailyAllowanceSeconds: number;
  createdBy: string;
  createdAt: Date;
}

export interface GroupMember {
  id: string;
  groupId: string;
  userId: string;
  displayName: string;
  role: 'ADMIN' | 'MEMBER';
  joinedAt: Date;
  leftAt: Date | null;
  shareUsageConsent: boolean;
}

export interface DailyPeriod {
  id: string;
  groupId: string;
  periodDate: string;
  ianaTimezone: string;
  dailyAllowanceSeconds: number;
  consumedSeconds: number;
  isExhausted: boolean;
}

export interface UsageEventInput {
  event_id: string;
  group_id: string;
  app_id: string;
  started_at: string;
  duration_seconds: number;
  is_offline_reconciliation?: boolean;
}

export interface RejectedEvent {
  event_id: string;
  reason: string;
}

export interface GroupStateSummary {
  group_id: string;
  period_date: string;
  daily_allowance_seconds: number;
  consumed_seconds: number;
  remaining_seconds: number;
  is_exhausted: boolean;
}

export interface MemberState {
  member_id: string;
  display_name: string;
  consumed_seconds: number;
  tracking_health: TrackingHealth;
}

export type ProposalStatus = 'PENDING' | 'APPROVED' | 'REJECTED';
export type VoteChoice = 'YES' | 'NO';

export interface GroupEditProposalResponse {
  proposal_id: string;
  proposed_by_member_id: string;
  proposed_by_name: string;
  name: string | null;
  daily_allowance_seconds: number | null;
  iana_timezone: string | null;
  status: ProposalStatus;
  yes_votes: number;
  no_votes: number;
  votes_required: number;
  my_vote: VoteChoice | null;
  created_at: string;
}

export interface NudgeItem {
  nudge_id: string;
  from_member_id: string;
  from_name: string;
  to_member_id: string;
  to_name: string;
  message: string;
  created_at: string;
}

export interface GroupStateResponse {
  group_id: string;
  name: string;
  invite_code: string;
  iana_timezone: string;
  period_date: string;
  resets_at_utc: string;
  daily_allowance_seconds: number;
  consumed_seconds: number;
  remaining_seconds: number;
  is_exhausted: boolean;
  streak_days: number;
  active_proposal: GroupEditProposalResponse | null;
  recent_nudges: NudgeItem[];
  members: MemberState[];
}

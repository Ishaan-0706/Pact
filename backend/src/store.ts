import crypto from 'node:crypto';
import { EventEmitter } from 'node:events';
import {
  getNextResetUtc,
  getPeriodDateInTimezone,
  isValidIanaTimezone,
} from './timezone.ts';
import {
  INSTAGRAM_APP_ID,
  VALID_TRACKING_HEALTH,
  type AuthUser,
  type DailyPeriod,
  type Group,
  type GroupEditProposalResponse,
  type GroupMember,
  type GroupStateResponse,
  type GroupStateSummary,
  type NudgeItem,
  type ProposalStatus,
  type RejectedEvent,
  type TrackingHealth,
  type UsageEventInput,
  type VoteChoice,
} from './types.ts';

const MAX_FUTURE_SKEW_MS = 60_000;
const MAX_PAST_AGE_MS = 7 * 86_400_000;

export class HttpError extends Error {
  status: number;

  constructor(status: number, message: string) {
    super(message);
    this.status = status;
  }
}

interface StoredUsageEvent {
  eventId: string;
  groupId: string;
  memberId: string;
  periodDate: string;
  durationSeconds: number;
  effectiveStartedAt: Date;
}

interface StoredProposal {
  id: string;
  groupId: string;
  proposedByMemberId: string;
  proposedByName: string;
  name: string | null;
  dailyAllowanceSeconds: number | null;
  ianaTimezone: string | null;
  status: ProposalStatus;
  votes: Map<string, VoteChoice>;
  createdAt: Date;
}

export class BudgetStore {
  readonly events = new EventEmitter();
  private readonly now: () => Date;
  private readonly groups = new Map<string, Group>();
  private readonly inviteIndex = new Map<string, string>();
  private readonly membersByGroup = new Map<string, Map<string, GroupMember>>();
  private readonly periods = new Map<string, DailyPeriod>();
  private readonly seenEventIds = new Set<string>();
  private readonly usageEvents: StoredUsageEvent[] = [];
  private readonly memberPeriodConsumed = new Map<string, number>();
  private readonly memberHealth = new Map<string, TrackingHealth>();
  private readonly proposalsByGroup = new Map<string, StoredProposal[]>();
  private readonly nudgesByGroup = new Map<string, NudgeItem[]>();
  private readonly groupLocks = new Map<string, Promise<unknown>>();

  constructor(now: () => Date = () => new Date()) {
    this.now = now;
  }

  private async withGroupLock<T>(groupId: string, fn: () => Promise<T> | T): Promise<T> {
    const prev = this.groupLocks.get(groupId) ?? Promise.resolve();
    const next = prev.then(() => fn());
    const settled = next.catch(() => {});
    this.groupLocks.set(groupId, settled);
    try {
      return await next;
    } finally {
      if (this.groupLocks.get(groupId) === settled) {
        this.groupLocks.delete(groupId);
      }
    }
  }

  private periodKey(groupId: string, periodDate: string): string {
    return `${groupId}:${periodDate}`;
  }

  private memberPeriodKey(groupId: string, periodDate: string, memberId: string): string {
    return `${groupId}:${periodDate}:${memberId}`;
  }

  private healthKey(groupId: string, memberId: string): string {
    return `${groupId}:${memberId}`;
  }

  private getOrCreatePeriod(group: Group, periodDate: string): DailyPeriod {
    const key = this.periodKey(group.id, periodDate);
    let period = this.periods.get(key);
    if (!period) {
      period = {
        id: crypto.randomUUID(),
        groupId: group.id,
        periodDate,
        ianaTimezone: group.ianaTimezone,
        dailyAllowanceSeconds: group.dailyAllowanceSeconds,
        consumedSeconds: 0,
        isExhausted: false,
      };
      this.periods.set(key, period);
    }
    return period;
  }

  private resolveCurrentPeriod(group: Group, now: Date): DailyPeriod {
    if (group.pendingTimezone && group.pendingTimezoneAfterDate) {
      const currentDateInOldTz = getPeriodDateInTimezone(now, group.ianaTimezone);
      if (currentDateInOldTz > group.pendingTimezoneAfterDate) {
        group.ianaTimezone = group.pendingTimezone;
        group.pendingTimezone = null;
        group.pendingTimezoneAfterDate = null;
      }
    }
    const periodDate = getPeriodDateInTimezone(now, group.ianaTimezone);
    return this.getOrCreatePeriod(group, periodDate);
  }

  private requireGroup(groupId: string): Group {
    const group = this.groups.get(groupId);
    if (!group) throw new HttpError(404, 'Group not found');
    return group;
  }

  private requireMember(groupId: string, userId: string): GroupMember {
    const members = this.membersByGroup.get(groupId);
    const member = members?.get(userId);
    if (!member) throw new HttpError(403, 'Not a member of this group');
    return member;
  }

  private formatProposal(
    proposal: StoredProposal,
    activeMemberCount: number,
    viewerMemberId?: string,
  ): GroupEditProposalResponse {
    let yesVotes = 0;
    let noVotes = 0;
    for (const v of proposal.votes.values()) {
      if (v === 'YES') yesVotes++;
      else noVotes++;
    }
    return {
      proposal_id: proposal.id,
      proposed_by_member_id: proposal.proposedByMemberId,
      proposed_by_name: proposal.proposedByName,
      name: proposal.name,
      daily_allowance_seconds: proposal.dailyAllowanceSeconds,
      iana_timezone: proposal.ianaTimezone,
      status: proposal.status,
      yes_votes: yesVotes,
      no_votes: noVotes,
      votes_required: Math.floor(Math.max(1, activeMemberCount) / 2) + 1,
      my_vote: viewerMemberId ? (proposal.votes.get(viewerMemberId) ?? null) : null,
      created_at: proposal.createdAt.toISOString().replace('.000Z', 'Z'),
    };
  }

  private resolveProposalIfReady(
    group: Group,
    period: DailyPeriod,
    proposal: StoredProposal,
    activeMemberCount: number,
  ): void {
    const required = Math.floor(Math.max(1, activeMemberCount) / 2) + 1;
    let yesVotes = 0;
    let noVotes = 0;
    for (const v of proposal.votes.values()) {
      if (v === 'YES') yesVotes++;
      else noVotes++;
    }

    if (yesVotes >= required) {
      proposal.status = 'APPROVED';
      if (proposal.name !== null) group.name = proposal.name;
      if (proposal.dailyAllowanceSeconds !== null) {
        group.dailyAllowanceSeconds = proposal.dailyAllowanceSeconds;
        period.dailyAllowanceSeconds = proposal.dailyAllowanceSeconds;
        period.isExhausted = period.dailyAllowanceSeconds - period.consumedSeconds <= 0;
      }
      if (proposal.ianaTimezone !== null) {
        group.pendingTimezone = proposal.ianaTimezone;
        group.pendingTimezoneAfterDate = period.periodDate;
      }
    } else if (noVotes > activeMemberCount - required) {
      proposal.status = 'REJECTED';
    }
  }

  private computeStreakDays(groupId: string, currentPeriod: DailyPeriod): number {
    if (currentPeriod.isExhausted) return 0;
    let streak = 1;
    const cursor = new Date(`${currentPeriod.periodDate}T12:00:00Z`);
    while (true) {
      cursor.setUTCDate(cursor.getUTCDate() - 1);
      const prevDate = cursor.toISOString().slice(0, 10);
      const prev = this.periods.get(this.periodKey(groupId, prevDate));
      if (!prev || prev.isExhausted) break;
      streak++;
    }
    return streak;
  }

  private buildGroupState(
    group: Group,
    period: DailyPeriod,
    viewerMemberId?: string,
  ): GroupStateResponse {
    const membersMap = this.membersByGroup.get(group.id) ?? new Map<string, GroupMember>();
    const activeMembers = Array.from(membersMap.values()).filter((m) => m.leftAt === null);
    const remaining = period.dailyAllowanceSeconds - period.consumedSeconds;
    const members = activeMembers.map((m) => ({
      member_id: m.id,
      display_name: m.displayName,
      consumed_seconds: m.shareUsageConsent
        ? (this.memberPeriodConsumed.get(
            this.memberPeriodKey(group.id, period.periodDate, m.id),
          ) ?? 0)
        : 0,
      tracking_health:
        this.memberHealth.get(this.healthKey(group.id, m.id)) ?? ('ACTIVE' as TrackingHealth),
    }));

    const pending = (this.proposalsByGroup.get(group.id) ?? []).find(
      (p) => p.status === 'PENDING',
    );

    return {
      group_id: group.id,
      name: group.name,
      invite_code: group.inviteCode,
      iana_timezone: period.ianaTimezone,
      period_date: period.periodDate,
      resets_at_utc: getNextResetUtc(period.periodDate, period.ianaTimezone),
      daily_allowance_seconds: period.dailyAllowanceSeconds,
      consumed_seconds: period.consumedSeconds,
      remaining_seconds: remaining,
      is_exhausted: period.isExhausted,
      streak_days: this.computeStreakDays(group.id, period),
      active_proposal: pending
        ? this.formatProposal(pending, activeMembers.length, viewerMemberId)
        : null,
      recent_nudges: (this.nudgesByGroup.get(group.id) ?? []).slice(-10).reverse(),
      members,
    };
  }

  async createGroup(
    user: AuthUser,
    input: {
      name: string;
      iana_timezone: string;
      daily_allowance_seconds: number;
      share_usage_consent: boolean;
    },
  ): Promise<{
    group_id: string;
    invite_code: string;
    period_date: string;
    remaining_seconds: number;
  }> {
    if (!input.name || typeof input.name !== 'string' || !input.name.trim()) {
      throw new HttpError(400, 'Group name is required');
    }
    if (!isValidIanaTimezone(input.iana_timezone)) {
      throw new HttpError(400, 'Invalid IANA timezone');
    }
    if (
      !Number.isInteger(input.daily_allowance_seconds) ||
      input.daily_allowance_seconds <= 0
    ) {
      throw new HttpError(400, 'daily_allowance_seconds must be a positive integer');
    }
    if (input.share_usage_consent !== true) {
      throw new HttpError(400, 'Explicit usage-sharing consent is required');
    }

    const now = this.now();
    const groupId = crypto.randomUUID();
    const inviteCode = crypto.randomBytes(4).toString('hex').toUpperCase();

    const group: Group = {
      id: groupId,
      name: input.name.trim(),
      inviteCode,
      ianaTimezone: input.iana_timezone,
      pendingTimezone: null,
      pendingTimezoneAfterDate: null,
      dailyAllowanceSeconds: input.daily_allowance_seconds,
      createdBy: user.userId,
      createdAt: now,
    };

    const member: GroupMember = {
      id: crypto.randomUUID(),
      groupId,
      userId: user.userId,
      displayName: user.displayName,
      role: 'ADMIN',
      joinedAt: now,
      leftAt: null,
      shareUsageConsent: true,
    };

    this.groups.set(groupId, group);
    this.inviteIndex.set(inviteCode, groupId);
    this.membersByGroup.set(groupId, new Map([[user.userId, member]]));
    this.memberHealth.set(this.healthKey(groupId, member.id), 'ACTIVE');

    const period = this.resolveCurrentPeriod(group, now);
    return {
      group_id: groupId,
      invite_code: inviteCode,
      period_date: period.periodDate,
      remaining_seconds: period.dailyAllowanceSeconds - period.consumedSeconds,
    };
  }

  async joinGroup(
    user: AuthUser,
    input: { invite_code: string; share_usage_consent: boolean },
  ): Promise<{ group_id: string; member_id: string; joined_at: string }> {
    if (!input.invite_code || typeof input.invite_code !== 'string') {
      throw new HttpError(400, 'invite_code is required');
    }
    if (input.share_usage_consent !== true) {
      throw new HttpError(400, 'Explicit usage-sharing consent is required');
    }

    const groupId = this.inviteIndex.get(input.invite_code.trim().toUpperCase());
    if (!groupId) throw new HttpError(404, 'Invalid invite code');

    return this.withGroupLock(groupId, () => {
      this.requireGroup(groupId);
      const members = this.membersByGroup.get(groupId)!;
      const existing = members.get(user.userId);
      const now = this.now();

      if (existing && existing.leftAt === null) {
        return {
          group_id: groupId,
          member_id: existing.id,
          joined_at: existing.joinedAt.toISOString().replace('.000Z', 'Z'),
        };
      }

      const member: GroupMember = {
        id: existing?.id ?? crypto.randomUUID(),
        groupId,
        userId: user.userId,
        displayName: user.displayName,
        role: existing?.role ?? 'MEMBER',
        joinedAt: now,
        leftAt: null,
        shareUsageConsent: true,
      };
      members.set(user.userId, member);
      this.memberHealth.set(this.healthKey(groupId, member.id), 'ACTIVE');

      return {
        group_id: groupId,
        member_id: member.id,
        joined_at: now.toISOString().replace('.000Z', 'Z'),
      };
    });
  }

  async leaveGroup(user: AuthUser, groupId: string): Promise<void> {
    return this.withGroupLock(groupId, () => {
      this.requireGroup(groupId);
      const member = this.requireMember(groupId, user.userId);
      member.leftAt = this.now();
    });
  }

  async ingestUsageEvents(
    user: AuthUser,
    events: UsageEventInput[],
  ): Promise<{
    accepted_event_ids: string[];
    duplicate_event_ids: string[];
    rejected_events: RejectedEvent[];
    group_state: GroupStateSummary;
  }> {
    if (!Array.isArray(events) || events.length === 0) {
      throw new HttpError(400, 'events must be a non-empty array');
    }

    const primaryGroupId = events[0].group_id;
    if (!primaryGroupId || events.some((e) => e.group_id !== primaryGroupId)) {
      throw new HttpError(400, 'All events in a batch must target the same valid group_id');
    }

    return this.withGroupLock(primaryGroupId, () => {
      const group = this.requireGroup(primaryGroupId);
      const member = this.requireMember(primaryGroupId, user.userId);
      if (member.leftAt !== null) {
        throw new HttpError(403, 'Not an active member of this group');
      }
      const now = this.now();
      const nowMs = now.getTime();

      const currentPeriod = this.resolveCurrentPeriod(group, now);
      const accepted: string[] = [];
      const duplicates: string[] = [];
      const rejected: RejectedEvent[] = [];

      for (const ev of events) {
        if (!ev.event_id || typeof ev.event_id !== 'string') {
          rejected.push({ event_id: String(ev.event_id ?? ''), reason: 'INVALID_EVENT_ID' });
          continue;
        }
        if (this.seenEventIds.has(ev.event_id)) {
          duplicates.push(ev.event_id);
          continue;
        }
        if (ev.app_id !== INSTAGRAM_APP_ID) {
          rejected.push({ event_id: ev.event_id, reason: 'INVALID_APP_ID' });
          continue;
        }
        if (
          !Number.isInteger(ev.duration_seconds) ||
          ev.duration_seconds < 1 ||
          ev.duration_seconds > 300
        ) {
          rejected.push({ event_id: ev.event_id, reason: 'INVALID_DURATION' });
          continue;
        }

        const startedMs = Date.parse(ev.started_at);
        if (Number.isNaN(startedMs)) {
          rejected.push({ event_id: ev.event_id, reason: 'INVALID_TIMESTAMP' });
          continue;
        }
        if (startedMs > nowMs + MAX_FUTURE_SKEW_MS) {
          rejected.push({ event_id: ev.event_id, reason: 'CLOCK_SKEW_TOO_FAR_FUTURE' });
          continue;
        }
        if (startedMs < nowMs - MAX_PAST_AGE_MS) {
          rejected.push({ event_id: ev.event_id, reason: 'EVENT_TOO_OLD' });
          continue;
        }

        // Clamp minor future clock skew to server `now`.
        const effectiveStartedAt = startedMs > nowMs ? now : new Date(startedMs);

        if (
          effectiveStartedAt < member.joinedAt ||
          (member.leftAt !== null && effectiveStartedAt > member.leftAt)
        ) {
          rejected.push({ event_id: ev.event_id, reason: 'OUTSIDE_MEMBERSHIP_WINDOW' });
          continue;
        }

        const eventPeriodDate = getPeriodDateInTimezone(effectiveStartedAt, group.ianaTimezone);
        const period = this.getOrCreatePeriod(group, eventPeriodDate);

        this.seenEventIds.add(ev.event_id);
        this.usageEvents.push({
          eventId: ev.event_id,
          groupId: group.id,
          memberId: member.id,
          periodDate: eventPeriodDate,
          durationSeconds: ev.duration_seconds,
          effectiveStartedAt,
        });

        period.consumedSeconds += ev.duration_seconds;
        period.isExhausted = period.dailyAllowanceSeconds - period.consumedSeconds <= 0;

        const mpKey = this.memberPeriodKey(group.id, eventPeriodDate, member.id);
        this.memberPeriodConsumed.set(
          mpKey,
          (this.memberPeriodConsumed.get(mpKey) ?? 0) + ev.duration_seconds,
        );

        accepted.push(ev.event_id);
      }

      if (accepted.length > 0) {
        this.events.emit('group_state_updated', this.buildGroupState(group, currentPeriod));
      }

      const remaining = currentPeriod.dailyAllowanceSeconds - currentPeriod.consumedSeconds;
      return {
        accepted_event_ids: accepted,
        duplicate_event_ids: duplicates,
        rejected_events: rejected,
        group_state: {
          group_id: group.id,
          period_date: currentPeriod.periodDate,
          daily_allowance_seconds: currentPeriod.dailyAllowanceSeconds,
          consumed_seconds: currentPeriod.consumedSeconds,
          remaining_seconds: remaining,
          is_exhausted: currentPeriod.isExhausted,
        },
      };
    });
  }

  async getGroupState(user: AuthUser, groupId: string): Promise<GroupStateResponse> {
    return this.withGroupLock(groupId, () => {
      const group = this.requireGroup(groupId);
      const member = this.requireMember(groupId, user.userId);
      if (member.leftAt !== null) {
        throw new HttpError(403, 'Not an active member of this group');
      }
      const period = this.resolveCurrentPeriod(group, this.now());
      return this.buildGroupState(group, period, member.id);
    });
  }

  async createProposal(
    user: AuthUser,
    groupId: string,
    input: {
      name?: string;
      daily_allowance_seconds?: number;
      iana_timezone?: string;
    },
  ): Promise<GroupEditProposalResponse> {
    const hasName = input.name !== undefined;
    const hasAllowance = input.daily_allowance_seconds !== undefined;
    const hasTz = input.iana_timezone !== undefined;
    if (!hasName && !hasAllowance && !hasTz) {
      throw new HttpError(400, 'At least one field to change is required');
    }
    const cleanName = hasName ? (typeof input.name === 'string' ? input.name.trim() : '') : null;
    if (hasName && !cleanName) {
      throw new HttpError(400, 'Group name must be non-empty');
    }
    if (
      hasAllowance &&
      (!Number.isInteger(input.daily_allowance_seconds) || input.daily_allowance_seconds! <= 0)
    ) {
      throw new HttpError(400, 'daily_allowance_seconds must be a positive integer');
    }
    if (hasTz && !isValidIanaTimezone(input.iana_timezone!)) {
      throw new HttpError(400, 'Invalid IANA timezone');
    }

    return this.withGroupLock(groupId, () => {
      const group = this.requireGroup(groupId);
      const member = this.requireMember(groupId, user.userId);
      if (member.leftAt !== null) {
        throw new HttpError(403, 'Not an active member of this group');
      }

      const list = this.proposalsByGroup.get(groupId) ?? [];
      if (list.some((p) => p.status === 'PENDING')) {
        throw new HttpError(409, 'A group edit proposal is already pending');
      }

      const activeCount = Array.from(
        (this.membersByGroup.get(groupId) ?? new Map<string, GroupMember>()).values(),
      ).filter((m) => m.leftAt === null).length;

      const proposal: StoredProposal = {
        id: crypto.randomUUID(),
        groupId,
        proposedByMemberId: member.id,
        proposedByName: member.displayName,
        name: cleanName,
        dailyAllowanceSeconds: hasAllowance ? input.daily_allowance_seconds! : null,
        ianaTimezone: hasTz ? input.iana_timezone! : null,
        status: 'PENDING',
        votes: new Map([[member.id, 'YES']]),
        createdAt: this.now(),
      };
      list.push(proposal);
      this.proposalsByGroup.set(groupId, list);

      const period = this.resolveCurrentPeriod(group, this.now());
      this.resolveProposalIfReady(group, period, proposal, activeCount);
      this.events.emit('group_state_updated', this.buildGroupState(group, period));
      return this.formatProposal(proposal, activeCount, member.id);
    });
  }

  async voteOnProposal(
    user: AuthUser,
    groupId: string,
    proposalId: string,
    vote: VoteChoice,
  ): Promise<{ proposal: GroupEditProposalResponse; group_state: GroupStateResponse }> {
    if (vote !== 'YES' && vote !== 'NO') {
      throw new HttpError(400, 'vote must be YES or NO');
    }

    return this.withGroupLock(groupId, () => {
      const group = this.requireGroup(groupId);
      const member = this.requireMember(groupId, user.userId);
      if (member.leftAt !== null) {
        throw new HttpError(403, 'Not an active member of this group');
      }

      const proposal = (this.proposalsByGroup.get(groupId) ?? []).find(
        (p) => p.id === proposalId,
      );
      if (!proposal) throw new HttpError(404, 'Proposal not found');
      if (proposal.status !== 'PENDING') {
        throw new HttpError(409, 'Proposal is already resolved');
      }
      if (proposal.votes.has(member.id)) {
        throw new HttpError(409, 'Member has already voted on this proposal');
      }

      const activeCount = Array.from(
        (this.membersByGroup.get(groupId) ?? new Map<string, GroupMember>()).values(),
      ).filter((m) => m.leftAt === null).length;

      proposal.votes.set(member.id, vote);
      const period = this.resolveCurrentPeriod(group, this.now());
      this.resolveProposalIfReady(group, period, proposal, activeCount);
      this.events.emit('group_state_updated', this.buildGroupState(group, period));
      return {
        proposal: this.formatProposal(proposal, activeCount, member.id),
        group_state: this.buildGroupState(group, period, member.id),
      };
    });
  }

  async reportHealth(
    user: AuthUser,
    groupId: string,
    trackingHealth: TrackingHealth,
  ): Promise<void> {
    if (!VALID_TRACKING_HEALTH.has(trackingHealth)) {
      throw new HttpError(400, 'Invalid tracking_health');
    }

    return this.withGroupLock(groupId, () => {
      const group = this.requireGroup(groupId);
      const member = this.requireMember(groupId, user.userId);
      if (member.leftAt !== null) {
        throw new HttpError(403, 'Not an active member of this group');
      }
      this.memberHealth.set(this.healthKey(groupId, member.id), trackingHealth);
      const period = this.resolveCurrentPeriod(group, this.now());
      this.events.emit('group_state_updated', this.buildGroupState(group, period));
    });
  }

  async scheduleTimezoneChange(
    user: AuthUser,
    groupId: string,
    ianaTimezone: string,
  ): Promise<{ active_timezone: string; pending_timezone: string }> {
    if (!isValidIanaTimezone(ianaTimezone)) {
      throw new HttpError(400, 'Invalid IANA timezone');
    }

    return this.withGroupLock(groupId, () => {
      const group = this.requireGroup(groupId);
      const member = this.requireMember(groupId, user.userId);
      if (member.leftAt !== null || member.role !== 'ADMIN') {
        throw new HttpError(403, 'Admin role required to change group timezone');
      }

      const currentPeriod = this.resolveCurrentPeriod(group, this.now());
      group.pendingTimezone = ianaTimezone;
      group.pendingTimezoneAfterDate = currentPeriod.periodDate;

      return {
        active_timezone: group.ianaTimezone,
        pending_timezone: group.pendingTimezone,
      };
    });
  }

  async sendNudge(
    user: AuthUser,
    groupId: string,
    toMemberId: string,
    message: string,
  ): Promise<NudgeItem> {
    const clean = typeof message === 'string' ? message.trim() : '';
    if (!clean || clean.length > 140) {
      throw new HttpError(400, 'Nudge message must be 1..140 characters');
    }
    if (!toMemberId || typeof toMemberId !== 'string') {
      throw new HttpError(400, 'to_member_id is required');
    }

    return this.withGroupLock(groupId, () => {
      const group = this.requireGroup(groupId);
      const sender = this.requireMember(groupId, user.userId);
      if (sender.leftAt !== null) {
        throw new HttpError(403, 'Not an active member of this group');
      }
      const members = Array.from(
        (this.membersByGroup.get(groupId) ?? new Map<string, GroupMember>()).values(),
      );
      const target = members.find((m) => m.id === toMemberId && m.leftAt === null);
      if (!target) {
        throw new HttpError(404, 'Target member not found in group');
      }

      const nudge: NudgeItem = {
        nudge_id: crypto.randomUUID(),
        from_member_id: sender.id,
        from_name: sender.displayName,
        to_member_id: target.id,
        to_name: target.displayName,
        message: clean,
        created_at: this.now().toISOString().replace('.000Z', 'Z'),
      };
      const list = this.nudgesByGroup.get(groupId) ?? [];
      list.push(nudge);
      if (list.length > 20) list.shift();
      this.nudgesByGroup.set(groupId, list);

      const period = this.resolveCurrentPeriod(group, this.now());
      this.events.emit('group_state_updated', this.buildGroupState(group, period));
      return nudge;
    });
  }
}

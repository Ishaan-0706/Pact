/** Checks whether a string is a valid IANA timezone identifier. */
export function isValidIanaTimezone(tz: string): boolean {
  if (typeof tz !== 'string' || tz.length === 0) return false;
  try {
    Intl.DateTimeFormat(undefined, { timeZone: tz });
    return true;
  } catch {
    return false;
  }
}

/** Formats a UTC Date as YYYY-MM-DD in the given IANA timezone. */
export function getPeriodDateInTimezone(date: Date, ianaTimezone: string): string {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: ianaTimezone,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).formatToParts(date);

  const year = parts.find((p) => p.type === 'year')!.value;
  const month = parts.find((p) => p.type === 'month')!.value;
  const day = parts.find((p) => p.type === 'day')!.value;
  return `${year}-${month}-${day}`;
}

/**
 * Returns the UTC ISO-8601 timestamp (YYYY-MM-DDTHH:mm:ssZ) for the next
 * midnight boundary following `periodDate` (YYYY-MM-DD) in `ianaTimezone`.
 */
export function getNextResetUtc(periodDate: string, ianaTimezone: string): string {
  const [y, m, d] = periodDate.split('-').map(Number);
  const nextMidnightUtcGuess = Date.UTC(y, m - 1, d + 1, 0, 0, 0);

  // Determine the timezone's local wall-clock parts at our UTC guess, then shift by the difference.
  const getWallClockMs = (utcMs: number): number => {
    const parts = new Intl.DateTimeFormat('en-CA', {
      timeZone: ianaTimezone,
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
      hour: '2-digit',
      minute: '2-digit',
      second: '2-digit',
      hour12: false,
    }).formatToParts(new Date(utcMs));
    const val = (type: string) => Number(parts.find((p) => p.type === type)!.value);
    const hour = val('hour') === 24 ? 0 : val('hour');
    return Date.UTC(val('year'), val('month') - 1, val('day'), hour, val('minute'), val('second'));
  };

  let candidate = nextMidnightUtcGuess;
  // Two iterations converge even across DST transitions.
  for (let i = 0; i < 2; i++) {
    const offsetMs = getWallClockMs(candidate) - candidate;
    candidate = nextMidnightUtcGuess - offsetMs;
  }

  return new Date(candidate).toISOString().replace('.000Z', 'Z');
}

import { describe, expect, it } from 'vitest';
import { formatCuisine, formatOpeningHoursForDate } from './format';

describe('formatCuisine', () => {
  it('formats snake_case and semicolon-delimited cuisines cleanly', () => {
    expect(formatCuisine('coffee_shop')).toBe('Coffee Shop');
    expect(formatCuisine('italian;pizza')).toBe('Italian · Pizza');
    expect(formatCuisine('german;regional;brewery', 2)).toBe('German · Regional');
    expect(formatCuisine('  ')).toBeNull();
    expect(formatCuisine(null)).toBeNull();
  });
});

describe('formatOpeningHoursForDate', () => {
  const multiDay = 'We-Th 15:00-21:00; Fr-Sa 12:00-22:00; Su 12:00-21:00; Mo-Tu off';

  it('extracts selected weekday hours and detects closed days', () => {
    // 2026-12-23 is Wednesday, 2026-12-22 is Tuesday
    expect(formatOpeningHoursForDate(multiDay, '2026-12-23')).toEqual({
      label: 'Wed: 15:00–21:00',
      isClosed: false,
    });
    expect(formatOpeningHoursForDate(multiDay, '2026-12-22')).toEqual({
      label: 'Closed Tue',
      isClosed: true,
    });
  });

  it('handles wrap-around weekday ranges like We-Mo', () => {
    // 2026-12-24 Thu, 2026-12-27 Sun, 2026-12-28 Mon, 2026-12-22 Tue
    expect(formatOpeningHoursForDate('We-Mo 17:00+', '2026-12-24')).toEqual({
      label: 'Thu: 17:00+',
      isClosed: false,
    });
    expect(formatOpeningHoursForDate('We-Mo 17:00+', '2026-12-27')).toEqual({
      label: 'Sun: 17:00+',
      isClosed: false,
    });
    expect(formatOpeningHoursForDate('We-Mo 17:00+', '2026-12-28')).toEqual({
      label: 'Mon: 17:00+',
      isClosed: false,
    });
    expect(formatOpeningHoursForDate('We-Mo 17:00+', '2026-12-22')).toBeNull();
  });

  it('handles comma-separated days and split time intervals', () => {
    expect(
      formatOpeningHoursForDate('Tu,Th,Fr,Su 11:00-14:00,17:00-21:00', '2026-12-24'),
    ).toEqual({
      label: 'Thu: 11:00–14:00, 17:00–21:00',
      isClosed: false,
    });
  });

  it('handles PH public holiday rules and 24/7', () => {
    expect(
      formatOpeningHoursForDate('Mo-Su,PH 12:00-22:00', '2026-12-25', true),
    ).toEqual({
      label: 'Holiday: 12:00–22:00',
      isClosed: false,
    });
    expect(formatOpeningHoursForDate('24/7', '2026-12-25')).toEqual({
      label: 'Open 24/7',
      isClosed: false,
    });
  });

  it('returns null safely on unparseable strings', () => {
    expect(formatOpeningHoursForDate('by appointment only', '2026-12-25')).toBeNull();
    expect(formatOpeningHoursForDate(null, '2026-12-25')).toBeNull();
  });
});

import assert from 'node:assert/strict';
import test from 'node:test';
import { addDays, addReading, currentStreak, dayKey } from '../src/services/readingStats.js';

const start = new Date(2026, 0, 1, 21);
const empty = { total: 0, days: {} };
const readFor = (count, stats = empty, from = start) => {
  for (let i = 0; i < count; i++) stats = addReading(stats, 60, addDays(from, i));
  return stats;
};

test('streak keeps counting past the 60 days that are stored', () => {
  const stats = readFor(75);
  assert.equal(currentStreak(stats, addDays(start, 74)), 75);
  assert.equal(currentStreak(stats, addDays(start, 75)), 75); // hôm nay chưa đọc
  assert.equal(Object.keys(stats.days).length, 60);
  assert.equal(stats.total, 75 * 60);
  assert.ok(JSON.stringify(stats).length < 2048);
});

test('reading again the same day does not extend the streak, a missed day resets it', () => {
  const stats = addReading(readFor(3), 60, addDays(start, 2));
  assert.equal(currentStreak(stats, addDays(start, 2)), 3);
  assert.equal(currentStreak(stats, addDays(start, 4)), 0);
  assert.equal(currentStreak(addReading(stats, 60, addDays(start, 4)), addDays(start, 4)), 1);
});

test('older saved data without a streak carries on from its days', () => {
  const { total, days } = readFor(60);
  const old = { total, days };
  assert.equal(currentStreak(old, addDays(start, 59)), 60);
  assert.equal(currentStreak(addReading(old, 60, addDays(start, 60)), addDays(start, 60)), 61);
});

test('a clock moved back falls back to the stored days', () => {
  const stats = readFor(5);
  assert.equal(currentStreak(stats, addDays(start, 2)), 3);
  assert.equal(dayKey(start), '2026-01-01');
});

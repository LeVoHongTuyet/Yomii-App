import test from 'node:test';
import assert from 'node:assert/strict';
import { chapterLabel, groupNewChapters, nextSince, routeForNotification } from '../src/services/newChapters.js';

const item = (storyId, chapterNumber, publishedAt, extra = {}) => ({
  storyId, storyTitle: 'Truyện ' + storyId, chapterId: storyId * 100 + chapterNumber, chapterNumber,
  chapterTitle: 'Mở đầu ' + chapterNumber, publishedAt, ...extra,
});

test('one notification per story, newest story first, naming the latest chapter', () => {
  const groups = groupNewChapters([item(1, 4, 10), item(1, 5, 20), item(2, 1, 30)]);
  assert.deepEqual(groups.map((g) => g.storyId), [2, 1]);
  assert.equal(groups[1].title, 'Truyện 1');
  assert.equal(groups[1].body, '2 chương mới, mới nhất: Chương 5 - Mở đầu 5');
  assert.equal(groups[1].chapterId, 105);
  assert.equal(groups[0].body, 'Chương 1 - Mở đầu 1');
});

test('at most a few notifications after a long time away', () => {
  const many = [1, 2, 3, 4, 5].map((id) => item(id, 1, id));
  assert.equal(groupNewChapters(many).length, 3);
  assert.deepEqual(groupNewChapters([]), []);
});

test('chapter labels avoid repeating the word "Chương"', () => {
  assert.equal(chapterLabel({ chapterNumber: 3, chapterTitle: 'Chương 3: Gặp lại' }), 'Chương 3: Gặp lại');
  assert.equal(chapterLabel({ chapterNumber: 3, chapterTitle: '  ' }), 'Chương 3');
});

test('the next check starts after the newest chapter seen and never goes back', () => {
  assert.equal(nextSince([item(1, 1, 50), item(1, 2, 70)], 40), 70);
  assert.equal(nextSince([], 40), 40);
});

test('tapping a notification opens the story', () => {
  assert.equal(routeForNotification({ storyId: 12 }), '/story/12');
  assert.equal(routeForNotification({ storyId: 'x' }), null);
  assert.equal(routeForNotification(undefined), null);
});

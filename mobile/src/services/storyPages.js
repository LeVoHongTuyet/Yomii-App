export function mergeStoryPages(current, incoming) {
  const byId = new Map(current.map(story => [story.id, story]));
  for (const story of incoming) byId.set(story.id, story);
  return [...byId.values()];
}

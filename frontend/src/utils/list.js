/** id が重複しないように後ろへつなげる（既にある id のものは足さない）. */
export function appendUnique(items, more) {
  const seen = new Set(items.map((c) => c.id))
  return [...items, ...more.filter((c) => !seen.has(c.id))]
}

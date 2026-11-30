// The fee history across levels, one row per month a change starts: newest first. A month after the current one is
// "upcoming" (scheduled, not charged yet).
export function feeHistoryByMonth(levels, thisMonth) {
  const byMonth = new Map()
  for (const level of levels) {
    for (const fee of level.history) {
      if (!byMonth.has(fee.validFrom)) {
        byMonth.set(fee.validFrom, [])
      }
      byMonth.get(fee.validFrom).push({ levelId: level.levelId, name: level.name, amountCents: fee.amountCents })
    }
  }
  return [...byMonth.entries()]
    .sort(([first], [second]) => second.localeCompare(first))
    .map(([validFrom, entries]) => ({ validFrom: validFrom, isUpcoming: validFrom > thisMonth, entries: entries }))
}

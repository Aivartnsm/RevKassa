import { REPORT_GROUPS } from '@/utils/receipts'

// The chart shows this many of the largest, as in the treasurer's sheet
export const CHART_NAMES = 10

const YEAR_MONTH = /^\d{4}-(0[1-9]|1[0-2])$/
const WITHOUT_BAR = '1'

const shareFormat = new Intl.NumberFormat('et-EE', { style: 'percent', minimumFractionDigits: 1, maximumFractionDigits: 1 })

// The choices kept in the address. Anything unknown there counts as not chosen; month '' = the newest one
export function filtersFromQuery(query) {
  return {
    month: YEAR_MONTH.test(query.month) ? query.month : '',
    source: Object.keys(REPORT_GROUPS).includes(query.source) ? query.source : '',
    withoutBar: query.withoutBar === WITHOUT_BAR
  }
}

export function queryFromFilters(filters) {
  return withoutEmpty({ month: filters.month, source: filters.source, withoutBar: filters.withoutBar ? WITHOUT_BAR : '' })
}

export function incomeParams(filters) {
  return withoutEmpty({ month: filters.month, source: filters.source, withoutBar: filters.withoutBar })
}

// The months to choose from, newest first; the chosen one stays in the list even if nothing was settled in it
export function monthOptions(months, chosenMonth) {
  return [...new Set([...months, chosenMonth])].sort().reverse()
}

// The largest sums with the width of their bars in percent. Corrections (0 € and minus) have no bar
export function chartBars(claimNames) {
  const largest = claimNames.filter(name => name.settledCents > 0)
    .sort((first, second) => second.settledCents - first.settledCents)
    .slice(0, CHART_NAMES)
  return largest.map(name => ({ ...name, width: name.settledCents * 100 / largest[0].settledCents }))
}

// 0.25 → "25,0%"
export function shareText(share) {
  return shareFormat.format(share)
}

// "2026-12" → "12-2026", the sheet's mark of a claim
export function claimMonthText(month) {
  const [year, monthNumber] = month.split('-')
  return monthNumber + '-' + year
}

function withoutEmpty(params) {
  return Object.fromEntries(Object.entries(params).filter(([, value]) => value))
}

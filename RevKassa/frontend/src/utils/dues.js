import { formatDate, formatEuro } from '@/utils/format'

const NO_END = '9999-12-31'

// "28 × 15 €, 27 × 30 €": whole euros without cents, the smallest amount first
export function duesSummary(rows) {
  const countByAmount = new Map()
  rows.forEach(row => countByAmount.set(row.amountCents, (countByAmount.get(row.amountCents) || 0) + 1))
  return [...countByAmount.entries()]
    .sort(([first], [second]) => first - second)
    .map(([amountCents, count]) => count + ' × ' + formatEuro(amountCents).replace(',00', ''))
    .join(', ')
}

export function duesTotalCents(rows) {
  return rows.reduce((total, row) => total + row.amountCents, 0)
}

// Why a member pays nothing.
export function duesReasonText(row) {
  if (row.reason === 'DISCIPLINED') {
    return 'Juhtsitud'
  }
  return row.exemptUntil === NO_END ? 'Vabastatud tähtajatult' : 'Vabastatud kuni ' + formatDate(row.exemptUntil)
}

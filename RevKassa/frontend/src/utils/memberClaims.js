import { isOverdue } from '@/utils/claims'
import { formatDate, formatEuro, formatMonth } from '@/utils/format'

// What a member still owes one city (an item of GET /api/me/claims) as rows to show: claims in the order payments cover
// them, then the bar by month. The rows add up to the debt: claims with a negative amount are a row of their own.
export function openRows(cityClaims, today) {
  const rows = [...cityClaims.claims.map(claim => claimRow(claim, today)), ...cityClaims.barMonths.map(barRow)]
  if (cityClaims.creditCents !== 0) {
    rows.push({ key: 'credit', title: 'Miinusega nõuded', meta: 'Vähendavad võlga', amountCents: -cityClaims.creditCents, isLate: false })
  }
  return rows
}

function claimRow(claim, today) {
  const isLate = isOverdue(claim, today)
  return {
    key: 'claim-' + claim.claimId,
    title: claim.description,
    meta: 'Tähtaeg ' + formatDate(claim.dueDate) + (isLate ? ' · üle tähtaja' : '') + partText(claim),
    amountCents: claim.remainingCents,
    isLate: isLate
  }
}

// The bar has no due date
function barRow(barMonth) {
  return {
    key: 'bar-' + barMonth.month,
    title: 'Baar · ' + formatMonth(barMonth.month, 'long'),
    meta: 'Ostud baarist' + partText(barMonth),
    amountCents: barMonth.remainingCents,
    isLate: false
  }
}

function partText(row) {
  return row.remainingCents === row.amountCents ? '' : ' · osaliselt tasutud, kokku ' + formatEuro(row.amountCents)
}

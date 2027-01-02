import { formatEuro, plural } from '@/utils/format'

// "+1", "−2", "0"
export function signedCount(difference) {
  return difference > 0 ? '+' + difference : String(difference).replace('-', '−')
}

export function differenceClass(difference) {
  if (difference === null || difference === 0) {
    return 'text-muted'
  }
  return difference < 0 ? 'text-debt' : 'text-prepaid'
}

// "14 toodet loetud, 2 erinevust · kassas 0,50 € puudu"; '' when nothing was counted
export function reportCountsText(report) {
  const parts = []
  if (report.productsCounted !== null) {
    parts.push(plural(report.productsCounted, 'toode', 'toodet') + ' loetud' + differingText(report.productsDiffering))
  }
  if (report.cashDifferenceCents !== null) {
    parts.push(report.cashDifferenceCents === 0
      ? 'kassa klappis'
      : 'kassas ' + formatEuro(Math.abs(report.cashDifferenceCents)) + (report.cashDifferenceCents < 0 ? ' puudu' : ' üle'))
  }
  return parts.join(' · ')
}

// The bottles of the counted products only, so that the three numbers belong together
export function countTotals(lines) {
  const counted = lines.filter(line => line.countedQty !== null)
  return {
    expectedQty: counted.reduce((sum, line) => sum + line.expectedQty, 0),
    countedQty: counted.reduce((sum, line) => sum + line.countedQty, 0),
    difference: counted.reduce((sum, line) => sum + line.difference, 0)
  }
}

// null: a report from before the counts were kept
function differingText(productsDiffering) {
  if (productsDiffering === null) {
    return ''
  }
  return productsDiffering === 0 ? ', kõik klappis' : ', ' + plural(productsDiffering, 'erinevus', 'erinevust')
}

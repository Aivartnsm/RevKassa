import { formatEuro } from '@/utils/format'
import { MAIN_UNIT_LABELS } from '@/utils/memberTreasurer'

// Money here has the treasurer's sign, as in the sheet: positive = debt, negative = prepaid

export function owedClass(owedCents) {
  return { 'text-debt': owedCents > 0, 'text-prepaid': owedCents < 0 }
}

// "Võlg 30,00 €", "Ettemaks 12,00 €" or "Saldo 0,00 €"
export function owedText(owedCents) {
  if (owedCents === 0) {
    return 'Saldo ' + formatEuro(0)
  }
  return (owedCents > 0 ? 'Võlg ' : 'Ettemaks ') + formatEuro(Math.abs(owedCents))
}

// Shown in place of the claims when nothing is open, worded as in the sheet
export function nothingOpenText(owedCents) {
  return 'Sellel liikmel võlgnevused puuduvad (' + (owedCents < 0 ? 'ettemaks: ' : 'saldo: ') + formatEuro(Math.abs(owedCents)) + ').'
}

// "2026-12" → "Baar 12-2026", as the treasurer writes it
export function barMonthText(month) {
  const [year, monthNumber] = month.split('-')
  return 'Baar ' + monthNumber + '-' + year
}

// "Tegevkonvent · Tartu", "Vilistlaskogu"; the convent matters only in the active unit
export function unitText(debt) {
  const convent = debt.mainUnit === 'ACTIVE' ? debt.conventCityName : null
  return [MAIN_UNIT_LABELS[debt.mainUnit], convent].filter(Boolean).join(' · ')
}

export function debtName(debt) {
  return debt.registerName || debt.memberName
}

// A member id in the address ("?member=3"); null when there is none or it is not a number
export function memberIdFromQuery(value) {
  return /^\d+$/.test(String(value)) ? Number(value) : null
}

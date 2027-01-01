import { addMonths, currentMonth } from '@/utils/dateRanges'
import { centsToEuroInput, formatDate, formatEuro, formatMonth, plural } from '@/utils/format'
import { claimMonthText } from '@/utils/monthlyIncome'

// As the server's limit for one take-over
export const MAX_TAKEN_ROWS = 1000

const UNKNOWN_PAYER = 'Maksja teadmata'
const BAR_MONTH_CHOICES = 12

// ---- the rows of a comparison ----
// kind CLAIM or RECEIPT; row = only in the sheet, id = only in the app, both = changed

// The version is in it: a row corrected in the app after the comparison has to be chosen again
export function rowKey(row) {
  return [row.kind, row.row, row.id, row.version].join(':')
}

// A new or changed row needs its member in the app; deleting does not
export function canTake(row) {
  return row.row === null || row.memberKnown
}

export function rowPlace(row) {
  const kind = row.kind === 'CLAIM' ? 'Nõue' : 'Laekumine'
  return row.row === null ? kind : kind + ' · tabelis rida ' + row.row
}

// What the row is after it is taken over, and what the app has now where that differs (old, otherwise null)
export function rowCells(row) {
  return {
    name: cellOf(row, 'name', name => name || UNKNOWN_PAYER),
    amount: cellOf(row, 'amountCents', formatEuro),
    description: cellOf(row, 'description', textOrDash),
    date: cellOf(row, 'date', date => date ? formatDate(date) : '–'),
    source: cellOf(row, 'source', textOrDash)
  }
}

// An empty cell of the sheet does not empty the app's
function cellOf(row, field, format) {
  const sheetValue = row.sheet ? row.sheet[field] : null
  const appValue = row.app ? row.app[field] : null
  const isChanged = row.sheet !== null && row.app !== null && sheetValue !== null && keyOf(sheetValue) !== keyOf(appValue)
  return { text: format(sheetValue === null ? appValue : sheetValue), old: isChanged ? format(appValue) : null }
}

function textOrDash(text) {
  return text || '–'
}

// ---- choosing ----

export function allRows(check) {
  return [...check.onlyInSheet, ...check.changed, ...check.onlyInApp]
}

export function chosenRows(check, chosenKeys) {
  return allRows(check).filter(row => chosenKeys.includes(rowKey(row)))
}

// After the same file was compared again: the chosen differences that are still there as they were
export function keepChosen(chosenKeys, check) {
  return chosenRows(check, chosenKeys).filter(canTake).map(rowKey)
}

// cityIds: { rowKey: cityId }, where the admin changed the offered city
export function takeOverRequest(check, chosenKeys, cityIds) {
  return {
    fileHash: check.fileHash,
    rows: chosenRows(check, chosenKeys).map(row => ({
      kind: row.kind,
      row: row.row,
      id: row.id,
      version: row.version,
      cityId: row.id === null ? cityIds[rowKey(row)] || null : null
    }))
  }
}

// "lisada 2, muuta 1, kustutada 3"; words: for adding, changing and deleting
export function countsOfRows(rows, words) {
  const counts = [rows.filter(row => row.id === null), rows.filter(row => row.id !== null && row.row !== null), rows.filter(row => row.row === null)]
  return counts.map((found, index) => found.length > 0 && words[index] + ' ' + found.length).filter(Boolean).join(', ')
}

// ---- balances, months and the bar, for SheetDifferencesTable ----

export function balanceRows(balances) {
  return balances.map(balance => ({
    label: balance.name,
    place: (balance.memberId === null ? 'pole rakenduses · ' : '') + 'vahe ' + formatEuro(balance.appCents - balance.sheetCents),
    sheet: owedText(balance.sheetCents),
    app: owedText(balance.appCents)
  }))
}

// Positive = a debt, as in the sheet
function owedText(cents) {
  if (cents === 0) {
    return formatEuro(0)
  }
  return cents > 0 ? 'võlg ' + formatEuro(cents) : 'ettemaks ' + formatEuro(-cents)
}

// Only what differs in the month
export function monthRows(months) {
  return months.flatMap(month => [
    ['Tasutud nõuded', formatEuro(month.sheetSettledCents), formatEuro(month.appSettledCents)],
    ['Tasutud nõuete arv', String(month.sheetSettledCount), String(month.appSettledCount)],
    ['Laekumised', formatEuro(month.sheetReceivedCents), formatEuro(month.appReceivedCents)]
  ].filter(([, sheet, app]) => sheet !== app)
    .map(([label, sheet, app]) => ({ label: label, place: formatMonth(month.month, 'long'), sheet: sheet, app: app })))
}

export function barRows(barMonths) {
  return barMonths.map(bar => ({
    label: bar.name, place: 'Baar ' + claimMonthText(bar.month), sheet: formatEuro(bar.sheetCents), app: formatEuro(bar.appCents)
  }))
}

// ---- for pasting into the sheet ----

// The columns of "Nõuded" and "Laekumised" from the first one: name, amount, text, date, source, transaction type, note
export function pasteText(rows) {
  return rows.map(({ app }) => [
    pasteCell(app.name), centsToEuroInput(app.amountCents), pasteCell(app.description), app.date ? formatDate(app.date) : '', pasteCell(app.source),
    pasteCell(app.transactionType), pasteCell(app.note)
  ].join('\t')).join('\n')
}

// For "Nõuded": one claim a member, dated on the last day of the month. Without a register name there is no one to write it on
export function barPasteText(barMonths) {
  return barMonths.filter(bar => bar.registerName).map(bar => [
    pasteCell(bar.registerName), centsToEuroInput(bar.amountCents), 'Baar ' + claimMonthText(bar.month), formatDate(lastDayOf(bar.month))
  ].join('\t')).join('\n')
}

// A tab or line break would move the rest to other cells; the apostrophe keeps a text from being read as a formula
function pasteCell(text) {
  const line = (text || '').replace(/\s+/g, ' ').trim()
  return /^[=+\-@'"]/.test(line) ? '\'' + line : line
}

function lastDayOf(month) {
  const [year, monthNumber] = month.split('-').map(Number)
  return new Date(Date.UTC(year, monthNumber, 0)).toISOString().slice(0, 10)
}

// Newest first. The month that is not over yet is left out: its sum still grows
export function finishedMonths(now = new Date()) {
  const month = currentMonth(now)
  return Array.from({ length: BAR_MONTH_CHOICES }, (_, index) => addMonths(month, -1 - index))
}

// ---- earlier comparisons ----

// "2 ainult tabelis, 1 muudetud"
export function summaryText(summary) {
  return [
    summary.onlyInSheetCount > 0 && summary.onlyInSheetCount + ' ainult tabelis',
    summary.onlyInAppCount > 0 && summary.onlyInAppCount + ' ainult rakenduses',
    summary.changedCount > 0 && summary.changedCount + ' muudetud',
    summary.orderCount > 0 && plural(summary.orderCount, 'liige', 'liiget') + ' teises järjekorras',
    summary.balanceCount > 0 && plural(summary.balanceCount, 'saldo', 'saldot'),
    summary.monthCount > 0 && plural(summary.monthCount, 'kuu', 'kuud'),
    summary.barCount > 0 && plural(summary.barCount, 'baari kuusumma', 'baari kuusummat')
  ].filter(Boolean).join(', ') || 'kõik klapib'
}

function keyOf(value) {
  return String(value === null ? '' : value).replace(/\s+/g, ' ').trim().toLowerCase()
}

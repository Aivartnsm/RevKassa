import { centsToEuroInput, parseEuroInput } from '@/utils/format'
import { pickerName } from '@/utils/memberPicker'

// As the server's limits
export const MAX_AMOUNT_CENTS = 10000000
export const MAX_DESCRIPTION_LENGTH = 480
export const MAX_ROW_DESCRIPTION_LENGTH = 500

const COMPANION = ' (+kaaslane)'

// ---- the list being changed ----
// { key, memberId, name, meta, amount, description }: amount is the text in the field. One member may have several rows

export function rowsFromPreview(preview) {
  return preview.rows.map(row => ({
    key: String(row.memberId),
    memberId: row.memberId,
    name: row.registerName || row.memberName,
    meta: metaOf(row),
    amount: centsToEuroInput(row.amountCents),
    description: row.description
  }))
}

// "lihtl! · pool summast"
function metaOf(row) {
  const shares = { 0: '30-klubi', 100: '' }
  const share = row.sharePercent in shares ? shares[row.sharePercent] : row.sharePercent === 50 ? 'pool summast' : row.sharePercent + '% summast'
  return [row.levelName, share, !row.active && 'konto suletud'].filter(Boolean).join(' · ')
}

// A whole share right after the member's row
export function withCompanion(rows, key, repart) {
  const index = rows.findIndex(row => row.key === key)
  const companion = {
    ...rows[index], key: nextKey(rows), meta: 'kaaslane', amount: centsToEuroInput(repart.amountCents), description: repart.description + COMPANION
  }
  return [...rows.slice(0, index + 1), companion, ...rows.slice(index + 1)]
}

// Someone who was not on the list, last, with a whole share
export function withMember(rows, member, repart) {
  return [...rows, {
    key: nextKey(rows), memberId: member.memberId, name: pickerName(member), meta: member.levelName + ' · lisatud', amount: centsToEuroInput(repart.amountCents),
    description: repart.description
  }]
}

// Members' own rows have their id as the key; added ones count on
function nextKey(rows) {
  const numbers = rows.filter(row => row.key.startsWith('+')).map(row => Number(row.key.slice(1)))
  return '+' + (Math.max(0, ...numbers) + 1)
}

export function invalidFields(row) {
  const cents = parseEuroInput(row.amount)
  return [
    (cents === null || cents > MAX_AMOUNT_CENTS) && 'amount',
    (row.description.trim() === '' || row.description.length > MAX_ROW_DESCRIPTION_LENGTH) && 'description'
  ].filter(Boolean)
}

// For adding, and for the sums (utils/dues.js). A wrong amount counts as nothing until it is corrected
export function toClaimRows(rows) {
  return rows.map(row => ({ memberId: row.memberId, amountCents: parseEuroInput(row.amount) || 0, description: row.description.trim() }))
}

export function isListChanged(rows, preview) {
  return JSON.stringify(toClaimRows(rows)) !== JSON.stringify(toClaimRows(rowsFromPreview(preview)))
}

// ---- the form above it ----

// { amount, description, date } → what the list is made with, or null when something is missing or wrong
export function repartFromForm(form) {
  const amountCents = parseEuroInput(form.amount)
  const description = form.description.trim()
  if (amountCents === null || amountCents === 0 || amountCents > MAX_AMOUNT_CENTS || description === '' || form.date === '') {
    return null
  }
  return { amountCents: amountCents, description: description, date: form.date }
}

export function isSameRepart(first, second) {
  return first !== null && second !== null && first.amountCents === second.amountCents && first.description === second.description && first.date === second.date
}

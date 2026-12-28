import axios from 'axios'
import { withAdminCity } from '@/utils/adminCity'

const BASE = '/api/admin/events'

export default {
  // Summaries: draft and published first (soonest first), then closed and cancelled
  getEvents() {
    return axios.get(BASE, { params: withAdminCity() })
  },
  // { name, startsAt, location, description } → the detail; created as a draft
  createEvent(event) {
    return axios.post(BASE, event, { params: withAdminCity() })
  },
  // The detail: fee periods, participants and budget
  getEvent(eventId) {
    return axios.get(BASE + '/' + eventId)
  },
  // { name, startsAt, location, description, signupOpen, version }
  updateEvent(eventId, event) {
    return axios.put(BASE + '/' + eventId, event)
  },
  // { periods: [{ validFrom, fees: [{ levelId, amountCents }] }], version }
  updateFees(eventId, fees) {
    return axios.put(BASE + '/' + eventId + '/fees', fees)
  },
  // Active members of the mandatory levels who have no row on the event yet; answers with the detail
  addMandatoryParticipants(eventId) {
    return axios.post(BASE + '/' + eventId + '/participants/mandatory')
  },
  // action: publish, unpublish, charge, close or cancel
  changeStatus(eventId, action) {
    return axios.post(BASE + '/' + eventId + '/' + action)
  },
  // → { event, skipped: [{ memberId, reason }] }
  addParticipants(eventId, memberIds) {
    return axios.post(BASE + '/' + eventId + '/participants', { memberIds: memberIds })
  },
  // note goes with the balance row when the fee was already charged
  updateParticipantFee(eventId, memberId, feeCents, note) {
    return axios.put(BASE + '/' + eventId + '/participants/' + memberId + '/fee', { feeCents: feeCents, note: note })
  },
  removeParticipant(eventId, memberId) {
    return axios.delete(BASE + '/' + eventId + '/participants/' + memberId)
  },
  // Every call below answers with the whole budget
  addBudgetLine(eventId, line) {
    return axios.post(BASE + '/' + eventId + '/budget-lines', line)
  },
  // { category, description, plannedCents, actualCents, note }
  updateBudgetLine(eventId, lineId, line) {
    return axios.put(BASE + '/' + eventId + '/budget-lines/' + lineId, line)
  },
  deleteBudgetLine(eventId, lineId) {
    return axios.delete(BASE + '/' + eventId + '/budget-lines/' + lineId)
  }
}

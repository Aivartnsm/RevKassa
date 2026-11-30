import axios from 'axios'

export default {
  // Per level: { levelId, name, active, currentAmountCents, upcoming, history }
  getFees() {
    return axios.get('/api/admin/fees')
  },
  // { validFrom: "YYYY-MM", fees: [{ levelId, amountCents }] }: from that month on
  setFees(validFrom, fees) {
    return axios.post('/api/admin/fees', { validFrom: validFrom, fees: fees })
  },
  // A month's charges with totals; month "YYYY-MM"
  getCharges(month) {
    return axios.get('/api/admin/fees/charges', { params: { month: month } })
  },
  // The note is required and shown to the member
  waiveCharge(chargeId, note) {
    return axios.post('/api/admin/fees/charges/' + chargeId + '/waive', { note: note })
  }
}

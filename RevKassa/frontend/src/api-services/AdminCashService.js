import axios from 'axios'

export default {
  // { balanceCents, movements, page, hasNext }, newest first
  getCash(page = 0) {
    return axios.get('/api/admin/cash', { params: { page: page } })
  },
  // { action: 'WITHDRAWAL' | 'DEPOSIT' | 'COUNT', amountCents, note }; COUNT: amountCents is what was counted
  addMovement(movement) {
    return axios.post('/api/admin/cash/movements', movement)
  }
}

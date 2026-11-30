import axios from 'axios'

export default {
  // The logged-in member: { memberId, displayName, role, balanceCents, loginMethod }
  getMe() {
    return axios.get('/api/me')
  },
  // Balance history, newest first, 20 per page: { entries, page, hasMore }
  getEntries(page) {
    return axios.get('/api/me/entries', { params: { page: page } })
  },
  // Own payments still waiting for an admin
  getPendingPayments() {
    return axios.get('/api/me/payments', { params: { status: 'PENDING' } })
  },
  // 204; wrong current PIN 143, PIN taken 144, same as current 145, too many tries 429
  changePin(currentPin, newPin) {
    return axios.put('/api/me/pin', { currentPin: currentPin, newPin: newPin })
  },
  // 204; wrong current password 124, too many tries 429 (117)
  changePassword(currentPassword, newPassword) {
    return axios.put('/api/me/password', { currentPassword: currentPassword, newPassword: newPassword })
  }
}

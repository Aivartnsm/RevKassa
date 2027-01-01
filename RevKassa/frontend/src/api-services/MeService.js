import axios from 'axios'

export default {
  // The logged-in member, see utils/session.js
  getMe() {
    return axios.get('/api/me')
  },
  // Balance history, newest first, 20 per page: { entries, page, hasMore }; every city's, each with cityName
  getEntries(page) {
    return axios.get('/api/me/entries', { params: { page: page } })
  },
  // What is owed, per city: [{ cityId, cityName, balanceCents, creditCents, claims, barMonths, receipts }]
  getClaims() {
    return axios.get('/api/me/claims')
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

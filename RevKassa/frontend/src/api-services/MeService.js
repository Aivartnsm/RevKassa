import axios from 'axios'

export default {
  // The logged-in member: { memberId, displayName, role, balanceCents, loginMethod }
  getMe() {
    return axios.get('/api/me')
  }
}

import axios from 'axios'

export default {
  // The member's events: published from today on, earlier ones they take part in, their last closed ones
  getEvents() {
    return axios.get('/api/events')
  },
  // Password session only (155 with a PIN); the fee goes to the balance when an admin charges
  signUp(eventId) {
    return axios.post('/api/events/' + eventId + '/signup')
  }
}

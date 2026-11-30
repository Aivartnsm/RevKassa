import axios from 'axios'

export default {
  // { trusted, name }: a trusted device (bar tablet) shows the PIN keypad, any other device the password form.
  // Also gives the browser its XSRF-TOKEN cookie before the first login request.
  getDeviceStatus() {
    return axios.get('/api/auth/device')
  },
  loginWithPin(pin) {
    return axios.post('/api/auth/pin', { pin: pin })
  },
  // loginRequest: { email, password }
  loginWithPassword(loginRequest) {
    return axios.post('/api/auth/login', loginRequest)
  },
  // Always 204, whether the email exists or not
  requestPasswordReset(email) {
    return axios.post('/api/auth/password-reset', { email: email })
  },
  // token from the emailed link; does not log in
  setPassword(token, password) {
    return axios.post('/api/auth/set-password', { token: token, password: password })
  },
  // Ends the PIN or password session; the server clears JSESSIONID and XSRF-TOKEN, REVKASSA_DEVICE stays
  logout() {
    return axios.post('/api/auth/logout')
  }
}

import axios from 'axios'

export default {
  getDevices() {
    return axios.get('/api/admin/devices')
  },
  // Registers THIS browser: the server sets the HttpOnly device cookie
  registerThisDevice(name) {
    return axios.post('/api/admin/devices', { name: name })
  },
  revokeDevice(deviceId) {
    return axios.post('/api/admin/devices/' + deviceId + '/revoke')
  }
}

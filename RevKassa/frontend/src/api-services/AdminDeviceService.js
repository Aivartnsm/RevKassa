import axios from 'axios'
import { withAdminCity } from '@/utils/adminCity'

export default {
  getDevices() {
    return axios.get('/api/admin/devices', { params: withAdminCity() })
  },
  // Registers THIS browser as a tablet of that city: the server sets the HttpOnly device cookie
  registerThisDevice(name, cityId) {
    return axios.post('/api/admin/devices', { name: name }, { params: { cityId: cityId } })
  },
  revokeDevice(deviceId) {
    return axios.post('/api/admin/devices/' + deviceId + '/revoke')
  }
}

import axios from 'axios'

export default {
  // [{ cityId, name, active, memberCount }] by name, inactive ones too; every admin page may ask
  getCities() {
    return axios.get('/api/admin/cities')
  },
  // Only ADMIN from here on. A new city is active. Name taken: 162
  createCity(name) {
    return axios.post('/api/admin/cities', { name: name })
  },
  // { name, active }; the last active city cannot be deactivated: 163
  updateCity(cityId, city) {
    return axios.put('/api/admin/cities/' + cityId, city)
  }
}

import axios from 'axios'

// Only ADMIN
export default {
  // [{ roleId, name, cityId (null = every city), cityName, permissions: [{ page, level }], memberCount, version }]
  getRoles() {
    return axios.get('/api/admin/roles')
  },
  // { name, cityId, permissions }, at least one permission. Name taken: 165
  createRole(role) {
    return axios.post('/api/admin/roles', role)
  },
  // The whole role with the loaded version (409 if someone saved in between); works at once for all who have it
  updateRole(roleId, role) {
    return axios.put('/api/admin/roles/' + roleId, role)
  },
  // Its members lose it (204)
  deleteRole(roleId) {
    return axios.delete('/api/admin/roles/' + roleId)
  }
}

import axios from 'axios'

export default {
  // { levelId, name, sortOrder, active, memberCount, deletable } in display order
  getLevels() {
    return axios.get('/api/admin/levels')
  }
}

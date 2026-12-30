import axios from 'axios'

export default {
  // { levelId, name, sortOrder, active, treasurer: { paysDues, repartPercent }, memberCount, deletable } in display order
  getLevels() {
    return axios.get('/api/admin/levels')
  },
  // New level: active, last in order
  createLevel(name) {
    return axios.post('/api/admin/levels', { name: name })
  },
  // { name, sortOrder, active, treasurer }; without treasurer its settings stay as they are
  updateLevel(levelId, level) {
    return axios.put('/api/admin/levels/' + levelId, level)
  },
  // Only when nothing refers to it (deletable)
  deleteLevel(levelId) {
    return axios.delete('/api/admin/levels/' + levelId)
  }
}

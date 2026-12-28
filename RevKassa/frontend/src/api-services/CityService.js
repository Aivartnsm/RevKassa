import axios from 'axios'

export default {
  // Active cities by name: [{ cityId, name }], for the member's city switch
  getCities() {
    return axios.get('/api/cities')
  }
}

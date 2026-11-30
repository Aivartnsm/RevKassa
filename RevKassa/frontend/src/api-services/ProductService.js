import axios from 'axios'

export default {
  // Products for sale in sort order: { id, name, style, volumeMl, priceCents, stockQty }
  getProducts() {
    return axios.get('/api/products')
  }
}

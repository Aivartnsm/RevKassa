import axios from 'axios'

export default {
  // All products including hidden ones, in sort order
  getProducts() {
    return axios.get('/api/admin/products')
  },
  // { name, style, volumeMl, priceCents, costCents, lowStockThreshold, sortOrder, active }
  createProduct(product) {
    return axios.post('/api/admin/products', product)
  },
  // Same fields plus the version that was loaded (409 if someone saved in between)
  updateProduct(productId, product) {
    return axios.put('/api/admin/products/' + productId, product)
  }
}

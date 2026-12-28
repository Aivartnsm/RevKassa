import axios from 'axios'
import { withAdminCity } from '@/utils/adminCity'

export default {
  // { lines: [{ productId, quantity, unitCostCents }], note } → [{ productId, name, stockQty }]
  recordDelivery(delivery) {
    return axios.post('/api/admin/stock/deliveries', delivery, { params: withAdminCity() })
  },
  // { lines: [{ productId, countedQty }], note } → [{ productId, name, previousStockQty, countedQty, difference }]
  recordStocktake(stocktake) {
    return axios.post('/api/admin/stock/stocktake', stocktake, { params: withAdminCity() })
  },
  // { lines: [{ productId, quantity }], note } → [{ productId, name, stockQty }]
  recordWriteOff(writeOff) {
    return axios.post('/api/admin/stock/write-offs', writeOff, { params: withAdminCity() })
  }
}

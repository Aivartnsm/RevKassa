import axios from 'axios'

export default {
  // { name, iban, updatedAt, version }; name and iban are null until set
  getOrganisation() {
    return axios.get('/api/admin/organisation')
  },
  // { name, iban, version }: an IBAN change is emailed to all active admins
  updateOrganisation(organisation) {
    return axios.put('/api/admin/organisation', organisation)
  }
}

import axios from 'axios'
import { createApp } from 'vue'
import './assets/main.css'
import App from './App.vue'
import NavigationService from './navigation/NavigationService'
import router from './router'

const HTTP_UNAUTHORIZED = 401

// CSRF: Spring sends the XSRF-TOKEN cookie, axios copies it into the X-XSRF-TOKEN header (these are axios defaults,
// written out so the link to the backend is visible)
axios.defaults.xsrfCookieName = 'XSRF-TOKEN'
axios.defaults.xsrfHeaderName = 'X-XSRF-TOKEN'

// 401 means the session is missing or has expired (errorCode 115). Wrong PINs and passwords are 403, so this never
// fires on a failed login. The bar tablet is shared: drop the previous member's data and go back to the start page.
// The error is still passed on, so the view's .catch() runs too.
axios.interceptors.response.use(
  response => response,
  error => {
    if (error.response && error.response.status === HTTP_UNAUTHORIZED) {
      sessionStorage.clear()
      NavigationService.navigateToLogin()
    }
    return Promise.reject(error)
  }
)

createApp(App).use(router).mount('#app')

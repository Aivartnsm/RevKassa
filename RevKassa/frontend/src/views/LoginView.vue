<template>
  <main class="login-view">
    <span class="login-watermark" :style="{ maskImage: watermarkUrl, webkitMaskImage: watermarkUrl }" aria-hidden="true"></span>

    <p v-if="isLoadingDevice" class="text-muted" role="status">Laen…</p>

    <div v-else-if="loadErrorMessage" class="login-column">
      <BrandCrest size="medium" />
      <div class="alert-danger" role="alert">{{ loadErrorMessage }}</div>
      <button type="button" class="btn btn-primary" @click="loadDeviceStatus">Proovi uuesti</button>
    </div>

    <!-- Trusted device (bar tablet): PIN keypad -->
    <div v-else-if="showPinPad" class="login-layout">
      <div class="login-intro">
        <BrandCrest class="login-crest" size="medium" />
        <h1 class="login-title">Sisesta PIN-kood</h1>
        <p class="login-hint">
          PIN-kood on sinu isiklik kuuekohaline number. Kui minuti jooksul ekraani ei puudutata, logitakse sind välja,
          et keegi teine sinu kontole osta ei saaks.
        </p>
      </div>

      <div class="login-pin">
        <PinPad :disabled="isSubmittingPin || isPinLocked" @event-pin-entered="loginWithPin">
          <LockoutNotice v-if="isPinLocked" reason="Liiga palju valesid PIN-koode."
                         :retry-after-seconds="pinLockout.retryAfterSeconds"
                         :next-lockout-seconds="pinLockout.nextLockoutSeconds"
                         next-attempt-label="vale PIN" @event-lockout-ended="isPinLocked = false" />
          <p v-else class="pin-error" role="alert">{{ errorMessage }}</p>
        </PinPad>
        <button type="button" class="btn btn-link" @click="choosePasswordLogin">Logi sisse parooliga</button>
      </div>
    </div>

    <!-- Any other device (phone, computer), or chosen on the tablet: email and password -->
    <div v-else class="login-column">
      <div class="login-intro">
        <BrandCrest size="medium" />
        <h1 class="login-title">Logi sisse</h1>
        <p class="login-hint">E-posti ja parooliga. Kui 30 minuti jooksul midagi ei tehta, logitakse sind välja.</p>
      </div>
      <div v-if="errorMessage" class="alert-danger" role="alert">{{ errorMessage }}</div>
      <PasswordLoginForm @event-logged-in="completeLogin" />
      <button v-if="deviceStatus.trusted" type="button" class="btn btn-link" @click="choosePinLogin">
        Logi sisse PIN-koodiga
      </button>
      <p v-else class="login-note">
        PIN-koodiga saab sisse logida ainult baari tahvlis. Parooli määramise lingi said e-postiga, kui admin sulle
        konto lõi.
      </p>
    </div>
  </main>
</template>

<script>
import AuthService from '@/api-services/AuthService'
import sirkelUrl from '@/assets/brand/sirkel.svg'
import BrandCrest from '@/components/common/BrandCrest.vue'
import LockoutNotice from '@/components/common/LockoutNotice.vue'
import PasswordLoginForm from '@/components/forms/PasswordLoginForm.vue'
import PinPad from '@/components/forms/PinPad.vue'
import NavigationService from '@/navigation/NavigationService'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { formatAttemptsLeft, getRetryAfterSeconds } from '@/utils/lockout'
import { saveSession } from '@/utils/session'

const HTTP_TOO_MANY_REQUESTS = 429
const WRONG_PIN = 111
const DEVICE_NOT_TRUSTED = 116

export default {
  name: 'LoginView',
  components: { BrandCrest, LockoutNotice, PasswordLoginForm, PinPad },
  data() {
    return {
      deviceStatus: {
        trusted: false,
        name: ''
      },
      isLoadingDevice: true,
      loadErrorMessage: '',
      isPasswordLoginChosen: false,
      isSubmittingPin: false,
      errorMessage: '',
      isPinLocked: false,
      pinLockout: {
        retryAfterSeconds: 0,
        nextLockoutSeconds: 0
      },
      watermarkUrl: 'url("' + sirkelUrl + '")'
    }
  },
  computed: {
    showPinPad() {
      return this.deviceStatus.trusted && !this.isPasswordLoginChosen
    }
  },
  methods: {
    loadDeviceStatus() {
      this.isLoadingDevice = true
      this.loadErrorMessage = ''
      AuthService.getDeviceStatus()
        .then(response => this.deviceStatus = response.data)
        .catch(error => this.loadErrorMessage = getErrorMessageFor(error))
        .finally(() => this.isLoadingDevice = false)
    },
    loginWithPin(pin) {
      this.isSubmittingPin = true
      this.errorMessage = ''
      AuthService.loginWithPin(pin)
        .then(response => this.completeLogin(response.data))
        .catch(error => this.handlePinLoginError(error))
        .finally(() => this.isSubmittingPin = false)
    },
    // Both login methods end here; everyone starts at /buy (admins reach their pages from the "Admin" tab)
    completeLogin(memberSession) {
      saveSession(memberSession)
      NavigationService.navigateToBuy()
    },
    choosePasswordLogin() {
      this.isPasswordLoginChosen = true
      this.errorMessage = ''
    },
    choosePinLogin() {
      this.isPasswordLoginChosen = false
      this.errorMessage = ''
    },
    handlePinLoginError(error) {
      if (!error.response) {
        this.errorMessage = getErrorMessageFor(error)
        return
      }
      const apiError = error.response.data || {}
      if (error.response.status === HTTP_TOO_MANY_REQUESTS) {
        this.pinLockout = { retryAfterSeconds: getRetryAfterSeconds(error), nextLockoutSeconds: apiError.nextLockoutSeconds || 0 }
        this.isPinLocked = true
        return
      }
      if (apiError.errorCode === WRONG_PIN) {
        this.errorMessage = 'Vale PIN-kood. ' + formatAttemptsLeft(apiError.remainingAttempts)
        return
      }
      if (apiError.errorCode === DEVICE_NOT_TRUSTED) {
        // The device was revoked meanwhile: only the password form is left
        this.deviceStatus.trusted = false
      }
      this.errorMessage = getErrorMessage(apiError.errorCode)
    }
  },
  beforeMount() {
    this.loadDeviceStatus()
  }
}
</script>

<style scoped>
/* Phone first: one centred column */
.login-view {
  position: relative;
  overflow: hidden;
  min-height: 100dvh;
  padding: 24px 28px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
}

/* Faded monogram in the background; the coat of arms itself is never faded or recoloured */
.login-watermark {
  position: absolute;
  right: -70px;
  bottom: -60px;
  width: 227px;
  height: 480px;
  background: var(--color-text);
  opacity: 0.045;
  pointer-events: none;
  mask-repeat: no-repeat;
  mask-size: contain;
  -webkit-mask-repeat: no-repeat;
  -webkit-mask-size: contain;
}

.login-layout,
.login-column {
  position: relative;
  width: 100%;
  max-width: 360px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 18px;
}

.login-column .alert-danger {
  width: 100%;
}

.login-intro {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  text-align: center;
}

.login-title {
  font-family: var(--font-body);
  font-size: 18px;
  font-weight: 400;
  color: var(--color-text-muted);
}

.login-hint {
  max-width: 300px;
  color: var(--color-text-muted);
  font-size: 14px;
}

.login-note {
  color: var(--color-text-muted);
  font-size: 14px;
  text-align: center;
}

.login-pin {
  width: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
}

.pin-error {
  min-height: 24px;
  color: var(--color-error-text);
  text-align: center;
}

/* Bar tablet (11" landscape): introduction on the left, keypad on the right */
@media (min-width: 1024px) {
  .login-view {
    padding: 40px;
  }

  .login-watermark {
    right: -90px;
    bottom: -80px;
    width: 300px;
    height: 640px;
  }

  .login-layout {
    max-width: none;
    flex-direction: row;
    justify-content: center;
    align-items: center;
    gap: 96px;
  }

  .login-layout .login-intro {
    flex: 0 1 440px;
    gap: 14px;
  }

  .login-intro .login-crest {
    --crest-size: 290px;
    --name-size: 40px;
  }

  .login-layout .login-title {
    font-size: 26px;
    font-weight: 600;
    color: var(--color-text);
  }

  .login-layout .login-hint {
    max-width: none;
    font-size: 18px;
  }

  .login-pin {
    flex: 0 0 360px;
  }
}
</style>

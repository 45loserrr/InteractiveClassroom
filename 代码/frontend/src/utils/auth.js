const AUTH_KEYS = ['token', 'role', 'realName', 'userId']

export function getToken() {
  return localStorage.getItem('token') || ''
}

export function getLoginUser() {
  return {
    token: getToken(),
    role: localStorage.getItem('role') || '',
    realName: localStorage.getItem('realName') || '',
    userId: Number(localStorage.getItem('userId') || 0)
  }
}

export function saveLoginUser(data) {
  localStorage.setItem('token', data.token)
  localStorage.setItem('role', data.role || '')
  localStorage.setItem('realName', data.realName || data.username || '')
  localStorage.setItem('userId', data.id ?? '')
}

export function clearAuth() {
  AUTH_KEYS.forEach((key) => {
    localStorage.removeItem(key)
  })
  Object.keys(localStorage).forEach((key) => {
    if (key.indexOf('classroom') === 0) {
      localStorage.removeItem(key)
    }
  })
}

export function goToLogin() {
  if (window.location.hash !== '#/login') {
    window.location.hash = '#/login'
  }
}

export function logout() {
  const token = getToken()
  clearAuth()
  if (token) {
    fetch('/api/auth/logout', {
      method: 'POST',
      headers: { token }
    }).catch(() => {})
  }
  goToLogin()
}

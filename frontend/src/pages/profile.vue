<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { get, put } from '@/api/http'
import { getLoginUser } from '@/utils/auth'

const user = getLoginUser()
const profile = reactive({
  avatar: '我',
  name: '加载中…',
  roleLine: '—',
  username: '—',
  realName: '—',
  roleText: '—'
})
const profileStatus = reactive({ visible: false, text: '' })
const oldPassword = ref('')
const newPassword = ref('')
const confirmPassword = ref('')
const saving = ref(false)
const passwordStatus = reactive({ visible: false, ok: false, text: '' })
const passwordStatusClass = computed(() => 'notice' + (passwordStatus.visible ? (passwordStatus.ok ? ' notice-ok' : ' notice-error') : ''))

function showProfileError(message) {
  profileStatus.text = message || '资料加载失败'
  profileStatus.visible = true
}

async function loadProfile() {
  let res
  try {
    res = await get('/api/auth/profile', { userId: user.userId })
  } catch (error) {
    showProfileError(error.message)
    return
  }
  if (res.code !== 200) {
    showProfileError(res.msg)
    return
  }
  const data = res.data || {}
  const roleText = data.role === 'teacher' ? '老师' : '学生'
  const name = data.realName || data.username || '未命名'
  profile.name = name
  profile.roleLine = roleText + '账号'
  profile.username = data.username || '—'
  profile.realName = data.realName || '—'
  profile.roleText = roleText
  profile.avatar = name.charAt(0)
  document.title = name + ' - 个人中心'
}

function showPasswordTip(text, ok) {
  passwordStatus.text = text
  passwordStatus.ok = ok
  passwordStatus.visible = true
}

async function changePassword() {
  const oldValue = oldPassword.value
  const newValue = newPassword.value
  const confirmValue = confirmPassword.value
  if (!oldValue || !newValue || !confirmValue) {
    showPasswordTip('三个密码框都要填。', false)
    return
  }
  if (newValue.length < 6 || newValue.length > 20) {
    showPasswordTip('新密码长度要在 6 到 20 位之间。', false)
    return
  }
  if (newValue !== confirmValue) {
    showPasswordTip('两次输入的新密码不一致。', false)
    return
  }
  if (newValue === oldValue) {
    showPasswordTip('新密码不能和原密码一样。', false)
    return
  }
  saving.value = true
  try {
    let res
    try {
      res = await put('/api/auth/password', {
        userId: user.userId,
        oldPassword: oldValue,
        newPassword: newValue
      })
    } catch (error) {
      showPasswordTip(error.message || '密码修改失败。', false)
      return
    }
    if (res.code !== 200) {
      showPasswordTip(res.msg || '密码修改失败。', false)
      return
    }
    showPasswordTip('密码修改成功，下次登录请用新密码。', true)
    oldPassword.value = ''
    newPassword.value = ''
    confirmPassword.value = ''
  } finally {
    saving.value = false
  }
}

onMounted(loadProfile)
</script>

<template>
  <div class="container">
    <h1 class="page-title">个人中心</h1>

    <div class="profile-grid">
      <div class="card">
        <div class="profile-head">
          <div class="profile-avatar" id="avatar">{{ profile.avatar }}</div>
          <div>
            <p class="profile-name" id="profileName">{{ profile.name }}</p>
            <p class="profile-sub" id="profileRole">{{ profile.roleLine }}</p>
          </div>
        </div>

        <div class="info-row">
          <span class="info-label">登录账号</span>
          <span class="info-value" id="profileUsername">{{ profile.username }}</span>
        </div>
        <div class="info-row">
          <span class="info-label">真实姓名</span>
          <span class="info-value" id="profileRealName">{{ profile.realName }}</span>
        </div>
        <div class="info-row">
          <span class="info-label">账号角色</span>
          <span class="info-value" id="profileRoleText">{{ profile.roleText }}</span>
        </div>

        <p class="notice" id="profileStatus" role="status" :class="{ 'notice-error': profileStatus.visible }" :hidden="!profileStatus.visible">{{ profileStatus.text }}</p>
      </div>

      <form class="card" id="passwordForm" novalidate @submit.prevent="changePassword">
        <h2>修改密码</h2>
        <p class="muted" style="margin-bottom: 12px;">新密码 6–20 位，修改后请用新密码登录。</p>

        <div class="form-row">
          <label for="oldPassword">原密码</label>
          <input class="input" id="oldPassword" type="password" autocomplete="current-password" required v-model="oldPassword">
        </div>

        <div class="form-row">
          <label for="newPassword">新密码</label>
          <input class="input" id="newPassword" type="password" autocomplete="new-password" required v-model="newPassword">
        </div>

        <div class="form-row">
          <label for="confirmPassword">确认新密码</label>
          <input class="input" id="confirmPassword" type="password" autocomplete="new-password" required v-model="confirmPassword">
        </div>

        <button class="btn btn-primary" id="submitBtn" type="submit" :disabled="saving">{{ saving ? '保存中…' : '保存新密码' }}</button>
        <p class="notice" id="passwordStatus" role="status" :class="passwordStatusClass" :hidden="!passwordStatus.visible">{{ passwordStatus.text }}</p>
      </form>
    </div>
  </div>
</template>

<style scoped>
.profile-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 18px;
  align-items: start;
}
.profile-head {
  display: flex;
  align-items: center;
  gap: 14px;
  padding-bottom: 14px;
  border-bottom: 1px solid #e5eaf0;
  margin-bottom: 6px;
}
.profile-avatar {
  width: 56px;
  height: 56px;
  border-radius: 50%;
  background: #eaf2ff;
  color: #1f4e79;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 22px;
  font-weight: 700;
  flex: 0 0 auto;
}
.profile-name {
  font-size: 20px;
  font-weight: 700;
  margin: 0 0 4px;
}
.profile-sub {
  color: #6b7785;
  font-size: 13px;
  margin: 0;
}
.info-row {
  display: flex;
  justify-content: space-between;
  gap: 20px;
  padding: 10px 0;
  border-bottom: 1px dashed #e5eaf0;
}
.info-row:last-child {
  border-bottom: none;
}
.info-label {
  color: #6b7785;
}
.info-value {
  font-weight: 600;
  text-align: right;
  word-break: break-all;
}
.muted {
  color: #6b7785;
}
@media (max-width: 760px) {
  .profile-grid {
    grid-template-columns: 1fr;
  }
}
</style>

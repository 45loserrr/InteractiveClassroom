<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { post } from '@/api/http'
import { clearAuth, saveLoginUser } from '@/utils/auth'

const router = useRouter()
const form = reactive({
  username: '',
  password: ''
})
const loading = ref(false)

async function handleLogin() {
  const username = form.username.trim()
  const password = form.password
  if (!username || !password) {
    ElMessage.warning('账号和密码都要填')
    return
  }
  if (loading.value) {
    return
  }
  loading.value = true
  try {
    const res = await post('/api/auth/login', { username, password })
    const data = res.data || {}
    if (data.role !== 'teacher') {
      clearAuth()
      ElMessage.warning('学生端已迁移到微信小程序，请使用微信小程序登录；教师请使用教师账号登录网页端。')
      return
    }
    saveLoginUser(data)
    await router.push('/teacher/home')
  } catch (error) {
    if (error && error.code === 401) {
      clearAuth()
    }
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="center-page">
    <div class="login-card">
      <h1>移动互动课堂</h1>
      <p class="subtitle">登录后开始上课</p>

      <form @submit.prevent="handleLogin">
        <div class="form-row">
          <label for="username">账号</label>
          <input
            id="username"
            v-model="form.username"
            class="input"
            type="text"
            placeholder="请输入账号"
            autocomplete="username"
          >
        </div>

        <div class="form-row">
          <label for="password">密码</label>
          <input
            id="password"
            v-model="form.password"
            class="input"
            type="password"
            placeholder="请输入密码"
            autocomplete="current-password"
          >
        </div>

        <button class="btn btn-primary btn-block" type="submit" :disabled="loading">{{ loading ? '登录中…' : '登 录' }}</button>
      </form>
    </div>
  </div>
</template>

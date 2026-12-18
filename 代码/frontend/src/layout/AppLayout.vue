<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { get } from '@/api/http'
import { getLoginUser, logout } from '@/utils/auth'

const route = useRoute()
const user = getLoginUser()
const menus = ref([])
const menuError = ref(false)
const isBare = computed(() => route.meta.bare === true)
const userName = user.realName || user.role || '未登录'

function toRoutePath(path) {
  const clean = String(path || '').split('?')[0]
  if (clean === '/teacher/' || clean === '/teacher') {
    return '/teacher/home'
  }
  if (clean === '/screen/' || clean === '/screen') {
    return '/screen/index'
  }
  if (clean === '/report/' || clean === '/report') {
    return '/report/index'
  }
  return clean.replace(/\.html$/, '') || '/'
}

function targetOf(item) {
  const path = toRoutePath(item.path)
  if (String(item.path || '').indexOf('/screen/') === 0) {
    const classroomId = localStorage.getItem('classroomId')
    if (classroomId) {
      return { path, query: { classroomId } }
    }
  }
  return { path }
}

function isActive(item) {
  return route.path === toRoutePath(item.path)
}

async function loadMenus() {
  menuError.value = false
  try {
    const res = await get('/api/menu/tree')
    menus.value = Array.isArray(res.data) ? res.data : []
  } catch (error) {
    menus.value = []
    menuError.value = true
  }
}

function handleLogout() {
  logout()
}

onMounted(loadMenus)
</script>

<template>
  <div v-if="isBare" class="screen-page">
    <router-view />
  </div>
  <template v-else>
    <div class="navbar">
      <div class="brand">移动互动课堂</div>
      <div class="links">
        <router-link
          v-for="item in menus"
          :key="item.id ?? item.path"
          :to="targetOf(item)"
          class="menu-item"
          :class="{ active: isActive(item) }"
        >{{ item.name }}</router-link>
        <a v-if="menuError" href="#/teacher/home" @click.prevent="loadMenus">菜单加载失败，点击重试</a>
        <span id="userName" class="user">{{ userName }}</span>
        <a href="#/login" @click.prevent="handleLogout">退出</a>
      </div>
    </div>
    <router-view />
  </template>
</template>

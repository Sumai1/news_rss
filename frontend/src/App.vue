<script setup>
import { ref, computed, onMounted, watch } from 'vue'
import NewsCard from './components/NewsCard.vue'
import NewsDetail from './components/NewsDetail.vue'

// State
const articles = ref([])
const categories = ref([])
const activeCategory = ref('') // Empty string means "全部" (All)
const searchQuery = ref('')
const loading = ref(false)
const error = ref('')
const page = ref(1)
const size = 12
const hasMore = ref(true)
const isDark = ref(false)

const detail = ref(null)
const detailLoading = ref(false)
const showDetail = ref(false)

// Theme setup
function initTheme() {
  const savedTheme = localStorage.getItem('theme')
  if (savedTheme === 'dark' || (!savedTheme && window.matchMedia('(prefers-color-scheme: dark)').matches)) {
    isDark.value = true
    document.documentElement.classList.add('dark')
  } else {
    isDark.value = false
    document.documentElement.classList.remove('dark')
  }
}

function toggleTheme() {
  isDark.value = !isDark.value
  if (isDark.value) {
    document.documentElement.classList.add('dark')
    localStorage.setItem('theme', 'dark')
  } else {
    document.documentElement.classList.remove('dark')
    localStorage.setItem('theme', 'light')
  }
}

// Fetch categories
async function loadCategories() {
  try {
    const res = await fetch('/api/v1/articles/categories')
    if (!res.ok) throw new Error()
    const json = await res.json()
    categories.value = json?.data ?? []
  } catch (e) {
    // fallback categories if backend is offline or empty
    categories.value = ['科技', '时事', '财经', '开发']
  }
}

// Fetch articles list
async function loadFeed(reset = false) {
  if (loading.value) return
  loading.value = true
  error.value = ''
  
  if (reset) {
    page.value = 1
    articles.value = []
    hasMore.value = true
  }
  
  try {
    const catParam = activeCategory.value ? `&category=${encodeURIComponent(activeCategory.value)}` : ''
    const url = `/api/v1/articles?page=${page.value}&size=${size}${catParam}`
    const res = await fetch(url)
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    const json = await res.json()
    const list = json?.data?.list ?? []
    articles.value = reset ? list : [...articles.value, ...list]
    hasMore.value = page.value < (json?.data?.pages ?? 1)
  } catch (e) {
    error.value = '无法连接到后端服务。已展示离线示例数据，请确认 api-server 是否正常启动。'
    if (articles.value.length === 0) {
      articles.value = mockData()
      hasMore.value = false
    }
  } finally {
    loading.value = false
  }
}

function loadMore() {
  if (!hasMore.value || loading.value) return
  page.value += 1
  loadFeed()
}

// Category filter selection
function selectCategory(cat) {
  if (activeCategory.value === cat) return
  activeCategory.value = cat
  loadFeed(true)
}

// Search filter
const filteredArticles = computed(() => {
  const query = searchQuery.value.trim().toLowerCase()
  if (!query) return articles.value
  return articles.value.filter(a => 
    a.title?.toLowerCase().includes(query) || 
    a.summary?.toLowerCase().includes(query) ||
    a.sourceName?.toLowerCase().includes(query)
  )
})

// Details
async function openDetail(id) {
  showDetail.value = true
  detailLoading.value = true
  detail.value = null
  
  // Disable body scroll when modal is open
  document.body.style.overflow = 'hidden'
  
  try {
    const res = await fetch(`/api/v1/articles/${id}`)
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    const json = await res.json()
    detail.value = json?.data ?? null
  } catch (e) {
    detail.value = {
      title: '内容加载失败',
      contentBlocks: JSON.stringify([
        { type: 'paragraph', text: '详情加载失败。请确保后端 API 服务器正常运行。' }
      ]),
      originalUrl: '#'
    }
  } finally {
    detailLoading.value = false
  }
}

function closeDetail() {
  showDetail.value = false
  detail.value = null
  document.body.style.overflow = ''
}
function getSourceBadgeStyle(sourceName) {
  if (!sourceName) return {}
  let hash = 0
  for (let i = 0; i < sourceName.length; i++) {
    hash = sourceName.charCodeAt(i) + ((hash << 5) - hash)
  }
  const hues = [25, 45, 135, 175, 205, 255, 295, 335]
  const index = Math.abs(hash) % hues.length
  const hue = hues[index]
  if (isDark.value) {
    return {
      backgroundColor: `hsla(${hue}, 60%, 15%, 0.25)`,
      color: `hsl(${hue}, 90%, 80%)`,
      borderColor: `hsla(${hue}, 50%, 35%, 0.3)`,
      backdropFilter: 'blur(4px)'
    }
  } else {
    return {
      backgroundColor: `hsla(${hue}, 85%, 96%, 0.45)`,
      color: `hsl(${hue}, 85%, 32%)`,
      borderColor: `hsla(${hue}, 80%, 75%, 0.4)`,
      backdropFilter: 'blur(4px)'
    }
  }
}

// Mock Data for offline fallback
function mockData() {
  return [
    {
      id: 1,
      title: '阮一峰的网络日志：未来已来，开发者的机遇与挑战',
      sourceName: '阮一峰的网络日志',
      publishTime: '2026-06-21T18:00:00',
      originalUrl: '#',
      summary: '随着技术的飞速迭代，现代前端与后端开发模式正在发生巨变。本期日志将讨论我们应当如何面对技术变革，如何保持竞争力，并分享一些有趣的前端小技巧。'
    },
    {
      id: 2,
      title: 'Show HN: a premium terminal-based feed reader in Go',
      sourceName: 'Hacker News',
      publishTime: '2026-06-21T17:42:00',
      originalUrl: '#',
      summary: 'This is a clean, minimal terminal RSS client written in Go with full Vim keybindings, offline sync, support for custom theme configurations, and HTML parsing rendering.'
    },
    {
      id: 3,
      title: '少数派评测：如何搭建一个无感化的个人知识聚合库',
      sourceName: '少数派',
      publishTime: '2026-06-21T15:20:00',
      originalUrl: '#',
      summary: '对于信息爆炸时代的我们，如何高效、无干扰地聚合多源信息是关键。本文将分享作者使用自研 RSS 工具与布隆过滤器搭建的无感化知识聚合阅读系统。'
    },
    {
      id: 4,
      title: '美股半导体板块持续走高，ASML 股价创历史新高',
      sourceName: 'FT 中文网',
      publishTime: '2026-06-21T14:10:00',
      originalUrl: '#',
      summary: '分析师指出，由于全球先进制程芯片制造设备的旺盛需求以及上游关键零部件短缺，半导体设备厂商议价权显著增强，出货量与利润均录得大幅增长。'
    }
  ]
}

onMounted(() => {
  initTheme()
  loadCategories()
  loadFeed(true)
})
</script>

<template>
  <div class="relative min-h-screen bg-gradient-to-tr from-slate-100 via-slate-50 to-slate-100 dark:from-slate-950 dark:via-slate-900 dark:to-slate-950 font-sans transition-colors duration-300 lg:flex overflow-x-hidden">
    <!-- Floating blur accent blobs for frosted glass look -->
    <div class="fixed top-[15%] left-[5%] w-[30rem] h-[30rem] rounded-full bg-violet-400/15 dark:bg-violet-600/10 blur-[120px] pointer-events-none -z-10 animate-blob-1"></div>
    <div class="fixed bottom-[15%] right-[5%] w-[35rem] h-[35rem] rounded-full bg-fuchsia-400/15 dark:bg-fuchsia-600/10 blur-[150px] pointer-events-none -z-10 animate-blob-2"></div>
    <div class="fixed top-[60%] left-[35%] w-[25rem] h-[25rem] rounded-full bg-cyan-400/10 dark:bg-cyan-500/5 blur-[100px] pointer-events-none -z-10 animate-blob-3"></div>

    <!-- Neon Background Accent Glows -->
    <div class="neon-glow"></div>

    <!-- Sidebar Header (Desktop) -->
    <aside class="w-full lg:w-80 lg:fixed lg:top-0 lg:left-0 lg:h-screen lg:border-r border-white/20 dark:border-white/10 bg-white/20 dark:bg-slate-950/15 backdrop-blur-2xl shadow-[4px_0_24px_rgba(0,0,0,0.02)] px-6 py-8 flex flex-col justify-between z-10">
      <div class="space-y-8">
        <!-- Logo / Title -->
        <div class="flex items-center justify-between">
          <div class="flex items-center gap-3">
            <div class="w-10 h-10 rounded-xl bg-gradient-to-tr from-violet-600 to-fuchsia-600 flex items-center justify-center shadow-lg shadow-violet-500/20 text-white font-outfit font-bold text-xl">
              R
            </div>
            <div>
              <h1 class="font-outfit font-extrabold text-xl tracking-tight bg-gradient-to-r from-slate-900 to-slate-700 dark:from-white dark:to-slate-300 bg-clip-text text-transparent">
                RSS Portal
              </h1>
              <p class="text-xxs text-slate-400 font-medium tracking-wider uppercase mt-0.5">资讯聚合阅读</p>
            </div>
          </div>

          <!-- Theme Toggle Mobile/Desktop -->
          <button
            @click="toggleTheme"
            class="p-2 rounded-xl border border-white/30 dark:border-white/10 bg-white/30 dark:bg-slate-800/40 hover:bg-white/60 dark:hover:bg-slate-800 text-slate-500 dark:text-slate-400 transition-all hover:scale-105 duration-200"
            aria-label="Toggle Theme"
          >
            <!-- Sun Icon (when dark) -->
            <svg v-if="isDark" class="w-5 h-5" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2">
              <path stroke-linecap="round" stroke-linejoin="round" d="M12 3v1m0 16v1m9-9h-1M4 12H3m15.364-6.364l-.707.707M6.343 17.657l-.707.707m0-12.728l.707.707m12.728 12.728l.707-.707M12 8a4 4 0 100 8 4 4 0 000-8z" />
            </svg>
            <!-- Moon Icon (when light) -->
            <svg v-else class="w-5 h-5" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2">
              <path stroke-linecap="round" stroke-linejoin="round" d="M20.354 15.354A9 9 0 018.646 3.646 9.003 9.003 0 0012 21a9.003 9.003 0 008.354-5.646z" />
            </svg>
          </button>
        </div>

        <!-- Desktop Categories Navigation -->
        <nav class="hidden lg:block space-y-2">
          <p class="text-xs font-semibold uppercase tracking-wider text-slate-400 dark:text-slate-500 px-3 mb-4">内容分类</p>
          
          <!-- All Categories Pill -->
          <button
            @click="selectCategory('')"
            class="w-full flex items-center justify-between px-4 py-3 rounded-xl text-left text-sm font-medium transition-all duration-200 group border"
            :class="activeCategory === '' 
              ? 'bg-white/50 dark:bg-white/15 border-white/40 dark:border-white/15 shadow-[0_8px_32px_0_rgba(139,92,246,0.1)] text-violet-700 dark:text-violet-350 backdrop-blur-md font-semibold' 
              : 'text-slate-600 dark:text-slate-400 hover:bg-white/30 dark:hover:bg-white/5 border-transparent hover:border-white/20 dark:hover:border-white/5'"
          >
            <div class="flex items-center gap-3">
              <span class="text-lg">📰</span>
              <span>全部资讯</span>
            </div>
            <span 
              class="text-xs px-2 py-0.5 rounded-full"
              :class="activeCategory === '' ? 'bg-violet-600/10 text-violet-600 dark:text-violet-400 border border-violet-600/20' : 'bg-slate-100/80 dark:bg-slate-800 text-slate-500 dark:text-slate-400'"
            >
              Feed
            </span>
          </button>

          <!-- Dynamic Categories list -->
          <button
            v-for="cat in categories"
            :key="cat"
            @click="selectCategory(cat)"
            class="w-full flex items-center justify-between px-4 py-3 rounded-xl text-left text-sm font-medium transition-all duration-200 border"
            :class="activeCategory === cat 
              ? 'bg-white/50 dark:bg-white/15 border-white/40 dark:border-white/15 shadow-[0_8px_32px_0_rgba(139,92,246,0.1)] text-violet-700 dark:text-violet-350 backdrop-blur-md font-semibold' 
              : 'text-slate-600 dark:text-slate-400 hover:bg-white/30 dark:hover:bg-white/5 border-transparent hover:border-white/20 dark:hover:border-white/5'"
          >
            <div class="flex items-center gap-3">
              <span class="text-lg">📁</span>
              <span>{{ cat }}</span>
            </div>
          </button>
        </nav>
      </div>

      <!-- Footer Info -->
      <div class="hidden lg:block border-t border-slate-100/50 dark:border-slate-800/40 pt-6 space-y-2">
        <div class="flex items-center gap-2 text-xs text-slate-400 dark:text-slate-500">
          <span class="w-1.5 h-1.5 rounded-full bg-emerald-500 animate-pulse"></span>
          <span>高频去重爬虫常驻中</span>
        </div>
      </div>
    </aside>

    <!-- Mobile Navigation Menu -->
    <header class="lg:hidden sticky top-0 z-20 w-full bg-white/30 dark:bg-slate-950/20 backdrop-blur-xl border-b border-white/20 dark:border-white/5 px-4 py-3 flex flex-col gap-3">
      <div class="flex items-center justify-between">
        <div class="flex items-center gap-2">
          <div class="w-8 h-8 rounded-lg bg-gradient-to-tr from-violet-600 to-fuchsia-600 flex items-center justify-center text-white font-bold text-base">
            R
          </div>
          <span class="font-outfit font-extrabold text-lg text-slate-900 dark:text-white">RSS Portal</span>
        </div>

        <button
          @click="toggleTheme"
          class="p-2 rounded-lg border border-white/20 dark:border-white/5 bg-white/40 dark:bg-slate-800/20 hover:bg-white/60 dark:hover:bg-slate-800 text-slate-500 dark:text-slate-400 transition-all duration-200"
        >
          <svg v-if="isDark" class="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2">
            <path stroke-linecap="round" stroke-linejoin="round" d="M12 3v1m0 16v1m9-9h-1M4 12H3m15.364-6.364l-.707.707M6.343 17.657l-.707.707m0-12.728l.707.707m12.728 12.728l.707-.707M12 8a4 4 0 100 8 4 4 0 000-8z" />
          </svg>
          <svg v-else class="w-4 h-4" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2">
            <path stroke-linecap="round" stroke-linejoin="round" d="M20.354 15.354A9 9 0 018.646 3.646 9.003 9.003 0 0012 21a9.003 9.003 0 008.354-5.646z" />
          </svg>
        </button>
      </div>

      <!-- Categories row on Mobile -->
      <div class="flex items-center gap-2 overflow-x-auto pb-1 scrollbar-none scroll-smooth">
        <button
          @click="selectCategory('')"
          class="px-4 py-1.5 rounded-full text-xs font-semibold whitespace-nowrap transition-all duration-200 shrink-0 border"
          :class="activeCategory === '' 
            ? 'bg-white/50 dark:bg-white/10 border-white/40 dark:border-white/10 shadow-sm text-violet-700 dark:text-violet-350 backdrop-blur-md' 
            : 'bg-white/10 dark:bg-slate-900/30 border-transparent text-slate-600 dark:text-slate-300'"
        >
          全部
        </button>
        <button
          v-for="cat in categories"
          :key="cat"
          @click="selectCategory(cat)"
          class="px-4 py-1.5 rounded-full text-xs font-semibold whitespace-nowrap transition-all duration-200 shrink-0 border"
          :class="activeCategory === cat 
            ? 'bg-white/50 dark:bg-white/10 border-white/40 dark:border-white/10 shadow-sm text-violet-700 dark:text-violet-350 backdrop-blur-md' 
            : 'bg-white/10 dark:bg-slate-900/30 border-transparent text-slate-600 dark:text-slate-300'"
        >
          {{ cat }}
        </button>
      </div>
    </header>

    <!-- Main Content Panel -->
    <main class="flex-1 lg:pl-80 min-h-screen flex flex-col w-full relative z-1">
      
      <!-- Sub-header bar containing search & header info -->
      <div class="sticky top-0 lg:top-0 hidden lg:flex bg-white/30 dark:bg-slate-950/20 backdrop-blur-xl border-b border-white/20 dark:border-white/5 z-10 px-8 py-5 items-center justify-between gap-6 transition-colors duration-300 shadow-[0_4px_24px_rgba(0,0,0,0.01)]">
        <div>
          <h2 class="text-2xl font-outfit font-extrabold text-slate-800 dark:text-white">
            {{ activeCategory || '全部资讯' }}
          </h2>
          <p class="text-xs text-slate-400 mt-1 dark:text-slate-500">
            浏览与分类 "{{ activeCategory || '全部' }}" 关联的聚合资讯流。
          </p>
        </div>

        <!-- Search Bar -->
        <div class="relative w-80">
          <input
            v-model="searchQuery"
            type="text"
            placeholder="搜索当前列表文章..."
            class="w-full pl-10 pr-4 py-2 text-sm rounded-xl border border-white/30 dark:border-white/10 bg-white/30 dark:bg-slate-900/30 backdrop-blur-md text-slate-800 dark:text-slate-100 focus:outline-none focus:border-violet-500/40 dark:focus:border-violet-400/40 focus:bg-white/50 dark:focus:bg-slate-900/50 focus:ring-4 focus:ring-violet-500/10 transition-all duration-300 shadow-sm"
          />
          <svg class="w-4 h-4 text-slate-400 dark:text-slate-500 absolute left-3.5 top-1/2 -translate-y-1/2" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2">
            <path stroke-linecap="round" stroke-linejoin="round" d="M21 21l-6-6m2-5a7 7 0 11-14 0 7 7 0 0114 0z" />
          </svg>
          <button 
            v-if="searchQuery"
            @click="searchQuery = ''"
            class="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600 dark:hover:text-slate-200"
          >
            ×
          </button>
        </div>
      </div>

      <!-- Mobile Search Bar -->
      <div class="lg:hidden p-4">
        <div class="relative w-full">
          <input
            v-model="searchQuery"
            type="text"
            placeholder="搜索当前列表文章..."
            class="w-full pl-10 pr-4 py-2.5 text-sm rounded-xl border border-white/30 dark:border-white/10 bg-white/30 dark:bg-slate-900/30 backdrop-blur-md text-slate-800 dark:text-slate-100 focus:outline-none focus:border-violet-500/40 dark:focus:border-violet-400/40 focus:bg-white/50 dark:focus:bg-slate-900/50 focus:ring-4 focus:ring-violet-500/10 transition-all duration-300 shadow-sm"
          />
          <svg class="w-4 h-4 text-slate-400 dark:text-slate-500 absolute left-3.5 top-1/2 -translate-y-1/2" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2">
            <path stroke-linecap="round" stroke-linejoin="round" d="M21 21l-6-6m2-5a7 7 0 11-14 0 7 7 0 0114 0z" />
          </svg>
          <button 
            v-if="searchQuery"
            @click="searchQuery = ''"
            class="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600 dark:hover:text-slate-200"
          >
            ×
          </button>
        </div>
      </div>

      <!-- Main Feed Content Grid -->
      <div class="flex-1 px-4 lg:px-8 py-6 max-w-7xl mx-auto w-full">
        <!-- Error Alert -->
        <div 
          v-if="error" 
          class="mb-6 p-4 rounded-xl border border-amber-200/50 bg-amber-500/10 text-amber-700 dark:text-amber-300 dark:border-amber-900/30 text-sm flex items-center justify-between animate-fade-in"
        >
          <div class="flex items-center gap-2">
            <span>⚠️</span>
            <span>{{ error }}</span>
          </div>
          <button @click="error = ''" class="hover:opacity-70 font-semibold px-2">✕</button>
        </div>

        <!-- Skeleton loader -->
        <div v-if="loading && articles.length === 0" class="grid grid-cols-1 md:grid-cols-2 gap-6 animate-pulse">
          <div v-for="i in 6" :key="i" class="p-6 rounded-2xl bg-white/30 dark:bg-slate-900/20 backdrop-blur-md border border-white/10 dark:border-white/5 space-y-4">
            <div class="h-3.5 bg-slate-200 dark:bg-slate-800 rounded w-1/4"></div>
            <div class="h-6 bg-slate-200 dark:bg-slate-800 rounded w-3/4"></div>
            <div class="space-y-2">
              <div class="h-4 bg-slate-200 dark:bg-slate-800 rounded"></div>
              <div class="h-4 bg-slate-200 dark:bg-slate-800 rounded w-5/6"></div>
            </div>
            <div class="pt-2 flex justify-between">
              <div class="h-4 bg-slate-200 dark:bg-slate-800 rounded w-16"></div>
              <div class="h-4 bg-slate-200 dark:bg-slate-800 rounded w-12"></div>
            </div>
          </div>
        </div>

        <!-- News Cards Grid Layout -->
        <div v-else-if="filteredArticles.length > 0" class="grid grid-cols-1 md:grid-cols-2 gap-6">
          <NewsCard 
            v-for="item in filteredArticles" 
            :key="item.id" 
            :article="item" 
            :badgeStyle="getSourceBadgeStyle(item.sourceName)"
            @open="openDetail" 
          />
        </div>

        <!-- No data state -->
        <div v-else class="text-center py-20 bg-white/20 dark:bg-slate-900/10 rounded-2xl border border-dashed border-white/30 dark:border-slate-800/60 p-8 backdrop-blur-md">
          <div class="text-4xl mb-4">📭</div>
          <h3 class="text-lg font-bold text-slate-800 dark:text-slate-200">没有查找到文章</h3>
          <p class="text-sm text-slate-400 dark:text-slate-500 mt-2 max-w-xs mx-auto">
            此分类目前无抓取数据，或搜索关键词无匹配内容。您可以尝试其他分类或刷新列表。
          </p>
        </div>

        <!-- Load More Button -->
        <div class="mt-12 mb-8 flex justify-center">
          <button
            v-if="hasMore && !searchQuery"
            :disabled="loading"
            class="relative inline-flex items-center justify-center px-8 py-3 rounded-full text-sm font-semibold tracking-wide text-slate-700 dark:text-slate-200 bg-white/35 dark:bg-slate-900/30 backdrop-blur-md border border-white/30 dark:border-white/10 shadow-[0_8px_32px_0_rgba(31,38,135,0.06)] hover:shadow-[0_8px_32px_0_rgba(31,38,135,0.12)] hover:border-white/50 dark:hover:border-white/20 active:scale-95 disabled:opacity-50 transition-all duration-300 cursor-pointer"
            @click="loadMore"
          >
            <span v-if="loading" class="mr-2 flex h-4 w-4 animate-spin items-center justify-center rounded-full border-2 border-slate-300 dark:border-slate-700 border-t-violet-600"></span>
            {{ loading ? '正在加载...' : '加载更多文章' }}
          </button>
          <span v-else-if="articles.length && !searchQuery" class="text-xs text-slate-400 dark:text-slate-600 font-medium">
            — 已加载全部文章 —
          </span>
        </div>
      </div>
    </main>

    <!-- Slide-in Reader Overlay -->
    <NewsDetail
      v-if="showDetail"
      :detail="detail || {}"
      :loading="detailLoading"
      :badgeStyle="detail ? getSourceBadgeStyle(detail.sourceName) : {}"
      @close="closeDetail"
    />
  </div>
</template>

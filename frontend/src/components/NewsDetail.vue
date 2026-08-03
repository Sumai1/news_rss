<script setup>
import { computed, onMounted, ref } from 'vue'

const props = defineProps({
  detail: { type: Object, required: true },
  loading: { type: Boolean, default: false },
  badgeStyle: { type: Object, default: () => ({}) }
})
const emit = defineEmits(['close'])

const isOpen = ref(false)

onMounted(() => {
  // Small delay to trigger smooth CSS transition
  setTimeout(() => {
    isOpen.value = true
  }, 20)
})

function handleClose() {
  isOpen.value = false
  // Wait for transition duration before emitting close event
  setTimeout(() => {
    emit('close')
  }, 300)
}

const formattedTime = computed(() => {
  const t = props.detail?.publishTime
  if (!t) return ''
  const d = new Date(t)
  if (Number.isNaN(d.getTime())) return t
  const pad = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`
})

const blocks = computed(() => {
  const raw = props.detail?.contentBlocks
  if (!raw) return []
  try {
    const arr = typeof raw === 'string' ? JSON.parse(raw) : raw
    return Array.isArray(arr) ? arr : []
  } catch {
    return []
  }
})

const renderItems = computed(() => {
  const out = []
  let bucket = null
  for (const b of blocks.value) {
    if (b.type === 'list') {
      if (!bucket) {
        bucket = { type: 'list-group', items: [] }
        out.push(bucket)
      }
      bucket.items.push(b.text)
    } else {
      bucket = null
      out.push(b)
    }
  }
  return out
})

function getImageUrl(src) {
  if (!src) return ''
  try {
    const url = new URL(src)
    const host = url.hostname
    if (host.includes('sspai.com') || host.includes('zbstatic5.com') || host.includes('zaobao.com')) {
      return `/api/v1/articles/image-proxy?url=${encodeURIComponent(src)}`
    }
  } catch (e) {
    // ignore
  }
  return src
}
</script>

<template>
  <div class="fixed inset-0 z-40 flex justify-end">
    <!-- Blurred Backdrop overlay -->
    <div 
      class="fixed inset-0 bg-slate-900/60 dark:bg-slate-950/80 backdrop-blur-sm transition-opacity duration-300 ease-in-out"
      :class="isOpen ? 'opacity-100' : 'opacity-0'"
      @click="handleClose"
    ></div>

    <!-- Reader Drawer Panel -->
    <div 
      class="relative w-full md:max-w-3xl h-full bg-white/60 dark:bg-slate-950/35 backdrop-blur-2xl border-l border-white/30 dark:border-white/10 shadow-[0_0_80px_rgba(0,0,0,0.15)] flex flex-col transition-transform duration-300 ease-out transform"
      :class="isOpen ? 'translate-x-0' : 'translate-x-full'"
    >
      <!-- Sticky Action Header -->
      <header class="flex items-center justify-between px-6 py-4 border-b border-white/20 dark:border-white/10 bg-white/20 dark:bg-slate-950/20 backdrop-blur-md sticky top-0 z-10">
        <button
          class="flex items-center gap-1.5 text-xs sm:text-sm font-semibold text-slate-650 hover:text-slate-900 dark:text-slate-300 dark:hover:text-white transition-colors cursor-pointer group"
          @click="handleClose"
        >
          <svg class="w-4 h-4 transition-transform group-hover:-translate-x-1" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2.5">
            <path stroke-linecap="round" stroke-linejoin="round" d="M15 19l-7-7 7-7" />
          </svg>
          返回列表
        </button>

        <div v-if="!loading && detail?.originalUrl" class="flex items-center gap-3">
          <a
            :href="detail.originalUrl"
            target="_blank"
            rel="noopener"
            class="px-4 py-1.5 rounded-full text-xs font-semibold bg-white/30 dark:bg-white/5 border border-white/30 dark:border-white/10 text-slate-700 dark:text-slate-300 hover:bg-white/55 dark:hover:bg-white/10 transition-colors flex items-center gap-1 cursor-pointer"
          >
            查看原文
            <svg class="w-3.5 h-3.5" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2">
              <path stroke-linecap="round" stroke-linejoin="round" d="M10 6H6a2 2 0 00-2 2v10a2 2 0 002 2h10a2 2 0 002-2v-4M14 4h6m0 0v6m0-6L10 14" />
            </svg>
          </a>
        </div>
      </header>

      <!-- Scrollable Article Reader Area -->
      <div class="flex-1 overflow-y-auto px-6 py-8 sm:px-10">
        <!-- Loading overlay -->
        <div v-if="loading" class="h-full flex flex-col items-center justify-center py-20">
          <span class="flex h-8 w-8 animate-spin items-center justify-center rounded-full border-4 border-slate-200 dark:border-slate-800 border-t-violet-600"></span>
          <p class="text-sm text-slate-400 mt-4 font-medium dark:text-slate-500">正在排版并获取正文...</p>
        </div>

        <template v-else>
          <!-- Metadata -->
          <div class="space-y-4">
            <div class="flex items-center justify-between text-xs">
              <span 
                class="px-2.5 py-1 rounded-lg text-xxs font-bold uppercase tracking-wider border shadow-sm"
                :style="badgeStyle"
              >
                {{ detail.sourceName || '未知来源' }}
              </span>

              <time class="flex items-center gap-1.5 text-slate-450 dark:text-slate-500 font-medium font-outfit">
                <svg class="w-3.5 h-3.5" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2">
                  <path stroke-linecap="round" stroke-linejoin="round" d="M12 8v4l3 3m6-3a9 9 0 11-18 0 9 9 0 0118 0z" />
                </svg>
                {{ formattedTime }}
              </time>
            </div>

            <!-- Title -->
            <h1 class="text-2xl sm:text-3xl font-outfit font-extrabold text-slate-900 dark:text-white leading-tight">
              {{ detail.title }}
            </h1>
          </div>

          <!-- Structured body paragraphs -->
          <article v-if="renderItems.length" class="prose-body mt-8 font-sans">
            <template v-for="(b, i) in renderItems" :key="i">
              <!-- H2 Heading -->
              <h2 v-if="b.type === 'heading' && (b.level || 2) <= 2" class="mt-8 mb-4 text-xl sm:text-2xl font-outfit font-extrabold text-slate-900 dark:text-white leading-tight">
                {{ b.text }}
              </h2>
              
              <!-- H3 Heading -->
              <h3 v-else-if="b.type === 'heading'" class="mt-6 mb-3 text-lg sm:text-xl font-outfit font-bold text-slate-800 dark:text-slate-200">
                {{ b.text }}
              </h3>
              
              <!-- Paragraph -->
              <p v-else-if="b.type === 'paragraph'" class="my-4 text-base sm:text-lg leading-[1.85] text-slate-700 dark:text-slate-200 tracking-wide text-justify font-normal" v-html="b.text"></p>
              
              <!-- Figure / Image -->
              <figure v-else-if="b.type === 'image'" class="my-6 p-2 rounded-2xl bg-white/10 dark:bg-white/5 border border-white/20 dark:border-white/10 backdrop-blur-sm shadow-md flex flex-col items-center">
                <img :src="getImageUrl(b.src)" :alt="b.text || ''" referrerpolicy="no-referrer" loading="lazy" class="w-full rounded-xl shadow-md ring-1 ring-slate-200/50 dark:ring-slate-800/50" />
                <figcaption v-if="b.text" class="mt-2 text-center text-xs text-slate-400 dark:text-slate-500 font-sans font-medium">{{ b.text }}</figcaption>
              </figure>
              
              <!-- Blockquote -->
              <blockquote v-else-if="b.type === 'quote'" class="my-6 border-l-4 border-violet-500 bg-violet-500/5 dark:bg-violet-400/5 py-3.5 pl-5 pr-4 rounded-r-xl text-slate-700 dark:text-slate-200 italic text-base leading-[1.85] border-y-0 border-r-0 backdrop-blur-sm shadow-sm" v-html="b.text"></blockquote>
              
              <!-- Code blocks -->
              <pre v-else-if="b.type === 'code'" class="my-6 overflow-x-auto rounded-xl bg-black/35 dark:bg-slate-950/40 backdrop-blur-md p-5 text-xs sm:text-sm font-mono leading-relaxed text-slate-100 border border-white/10 dark:border-white/5 shadow-inner"><code>{{ b.text }}</code></pre>
              
              <!-- Lists -->
              <ul v-else-if="b.type === 'list-group'" class="my-4 list-disc pl-6 space-y-2 text-slate-700 dark:text-slate-200 text-sm sm:text-base leading-[1.75]">
                <li v-for="(it, j) in b.items" :key="j" class="leading-relaxed" v-html="it"></li>
              </ul>
            </template>
          </article>

          <!-- Fallback Raw HTML rendering -->
          <article v-else-if="detail.content" class="prose-body mt-8 text-slate-700 dark:text-slate-200 leading-[1.85] text-justify" v-html="detail.content">
          </article>

          <!-- Empty fallback -->
          <p v-else class="mt-8 text-sm text-slate-400 dark:text-slate-500 italic">
            该文章暂无可展示的正文内容。
          </p>

          <!-- View Original Button Bottom -->
          <div class="mt-12 pt-6 border-t border-slate-200/40 dark:border-slate-800/40 flex justify-center">
            <a
              :href="detail.originalUrl"
              target="_blank"
              rel="noopener"
              class="px-6 py-2.5 rounded-full text-xs font-semibold bg-white/30 dark:bg-white/5 border border-white/30 dark:border-white/10 text-slate-600 dark:text-slate-400 hover:bg-white/55 dark:hover:bg-white/10 hover:text-slate-850 dark:hover:text-slate-200 transition-all flex items-center gap-1.5 cursor-pointer"
            >
              🔗 前往源站阅读完整原文 ↗
            </a>
          </div>
        </template>
      </div>
    </div>
  </div>
</template>

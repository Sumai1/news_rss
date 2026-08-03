<script setup>
import { computed } from 'vue'

const props = defineProps({
  article: { type: Object, required: true },
  badgeStyle: { type: Object, default: () => ({}) }
})
const emit = defineEmits(['open'])

const formattedTime = computed(() => {
  const t = props.article.publishTime
  if (!t) return ''
  const d = new Date(t)
  if (Number.isNaN(d.getTime())) return t
  const pad = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`
})
</script>

<template>
  <article
    class="group cursor-pointer rounded-2xl border border-white/30 dark:border-white/10 bg-white/40 dark:bg-slate-900/25 backdrop-blur-md p-6 shadow-[0_8px_32px_0_rgba(31,38,135,0.04)] dark:shadow-[0_8px_32px_0_rgba(0,0,0,0.15)] hover:shadow-[0_8px_32px_0_rgba(139,92,246,0.08)] transition-all duration-300 ease-out hover:-translate-y-1.5 hover:border-violet-500/30 dark:hover:border-violet-400/30 hover:bg-white/50 dark:hover:bg-slate-900/35 flex flex-col justify-between"
    @click="emit('open', article.id)"
  >
    <div class="space-y-3">
      <!-- Badge Source & Time Line -->
      <div class="flex items-center justify-between text-xs">
        <!-- Dynamic badge based on HSL color mapping -->
        <span 
          class="px-2.5 py-1 rounded-lg text-xxs font-bold uppercase tracking-wider border transition-colors duration-300 shadow-sm"
          :style="badgeStyle"
        >
          {{ article.sourceName || '未知来源' }}
        </span>

        <!-- Time with Clock Icon -->
        <time class="flex items-center gap-1.5 text-slate-450 dark:text-slate-500 font-medium font-outfit">
          <svg class="w-3.5 h-3.5" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2">
            <path stroke-linecap="round" stroke-linejoin="round" d="M12 8v4l3 3m6-3a9 9 0 11-18 0 9 9 0 0118 0z" />
          </svg>
          {{ formattedTime }}
        </time>
      </div>

      <!-- Title -->
      <h3 class="text-base sm:text-lg font-bold leading-snug text-slate-800 dark:text-slate-100 group-hover:text-violet-600 dark:group-hover:text-violet-400 transition-colors duration-200 line-clamp-2">
        {{ article.title }}
      </h3>

      <!-- Summary -->
      <p 
        v-if="article.summary" 
        class="text-xs sm:text-sm leading-relaxed text-slate-500 dark:text-slate-400 line-clamp-3 text-justify font-sans"
      >
        {{ article.summary }}
      </p>
    </div>

    <!-- Read more footer -->
    <div class="mt-5 pt-4 border-t border-slate-200/30 dark:border-slate-800/40 flex items-center justify-between">
      <span class="text-xs font-semibold text-violet-600 dark:text-violet-400 flex items-center gap-1 group-hover:gap-2 transition-all duration-200">
        阅读详情 
        <svg class="w-3.5 h-3.5 transition-transform duration-200" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2.5">
          <path stroke-linecap="round" stroke-linejoin="round" d="M9 5l7 7-7 7" />
        </svg>
      </span>
    </div>
  </article>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { marked } from 'marked'
import DOMPurify from 'dompurify'
import { openExternal } from '@/assets/zyneonstudios/scripts/shared'

const props = defineProps<{ source: string }>()
const html = computed(() => DOMPurify.sanitize(marked.parse(props.source, { async: false, gfm: true }), {
  ALLOWED_TAGS: ['p', 'br', 'hr', 'h1', 'h2', 'h3', 'h4', 'h5', 'h6', 'div', 'span', 'strong', 'b', 'em',
    'i', 's', 'del', 'ul', 'ol', 'li', 'blockquote', 'pre', 'code', 'a', 'img', 'table', 'thead', 'tbody', 'tr',
    'th', 'td', 'details', 'summary', 'kbd', 'sub', 'sup'],
  ALLOWED_ATTR: ['href', 'src', 'alt', 'title', 'start', 'align'],
  ALLOW_DATA_ATTR: false,
  ALLOWED_URI_REGEXP: /^(?:https?:\/\/|#)/i,
}))

function followLink(event: MouseEvent) {
  const anchor = (event.target as Element).closest('a')
  if (!anchor) return
  event.preventDefault()
  const href = anchor.getAttribute('href')
  if (!href) return
  if (href.startsWith('#')) {
    let fragment: string
    try { fragment = decodeURIComponent(href.slice(1)) } catch { return }
    const headings = (event.currentTarget as HTMLElement).querySelectorAll('h1,h2,h3,h4,h5,h6')
    for (const heading of headings) {
      const slug = heading.textContent.trim().toLowerCase().replace(/[^\p{L}\p{N}\s_-]/gu, '').replace(/\s+/gu, '-')
      if (slug === fragment) { heading.scrollIntoView({ block: 'nearest' }); break }
    }
  } else {
    openExternal(href)
  }
}
</script>

<template>
  <article class="instance-markdown" @click="followLink" @auxclick.middle="followLink" v-html="html" />
</template>

<style>
.instance-markdown {
  max-width: 76ch;
  line-height: 1.65;
  font-size: .9rem;
  color: #e4e4e7;
  overflow-wrap: anywhere;
}
.instance-markdown, .instance-markdown * { user-select: text; }
.instance-markdown :is(p, pre, blockquote, ul, ol, table, details) { margin: .7em 0; }
.instance-markdown :is(h1, h2, h3, h4, h5, h6) { margin: 1.25em 0 .45em; font-weight: 650; color: #fafafa; line-height: 1.3; }
.instance-markdown h1 { font-size: 1.65em; }
.instance-markdown h2 { font-size: 1.38em; }
.instance-markdown h3 { font-size: 1.16em; }
.instance-markdown > :first-child { margin-top: 0; }
.instance-markdown ul { list-style: disc; padding-left: 1.5em; }
.instance-markdown ol { list-style: decimal; padding-left: 1.5em; }
.instance-markdown li > :is(ul, ol) { margin: .2em 0; }
.instance-markdown blockquote { border-left: 3px solid #71717a; padding-left: 1em; color: #c4c4cb; }
.instance-markdown a[href] { color: #c4b5fd; text-decoration: underline; text-underline-offset: .15em; }
.instance-markdown :is(code, kbd) { padding: .12em .3em; border-radius: .25rem; background: #303035; font: .9em var(--mono); }
.instance-markdown pre { overflow-x: auto; padding: .75rem; background: #18181b; border-radius: .4rem; }
.instance-markdown pre code { padding: 0; background: none; }
.instance-markdown img { display: inline-block; max-width: 100%; height: auto; vertical-align: middle; }
.instance-markdown table { display: block; width: fit-content; max-width: 100%; overflow-x: auto; border-collapse: collapse; }
.instance-markdown :is(td, th) { padding: .3em .65em; border: 1px solid #52525b; }
.instance-markdown hr { margin: 1em 0; border-color: #52525b; }
.instance-markdown summary { cursor: pointer; }
</style>

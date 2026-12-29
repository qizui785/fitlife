<script setup>
import { ref, nextTick, onMounted, onBeforeUnmount } from 'vue'
import { api } from '../api'
import { toast } from '../toast'
import { guessMeal } from '../utils'

const INTENT_LABELS = {
  LOG_FOOD: '记录饮食',
  QUERY_STATUS: '今日状态',
  QUERY_TREND: '趋势',
  RECOMMEND: '推荐',
  UNKNOWN: '闲聊'
}

const WELCOME = '我是你的饮食助手，一句话就能记录，比如「午饭吃了米饭和鸡胸肉 150g」。也可以问「今天还能吃多少」「推荐一份高蛋白晚餐」。'

const quickPrompts = [
  '午饭吃了米饭和鸡胸肉 150g',
  '今天还能吃多少',
  '推荐一份高蛋白晚餐'
]

let seq = 0
function nextId() {
  seq += 1
  return 'm' + seq
}

const messages = ref([{ id: nextId(), role: 'agent', text: WELCOME }])
const input = ref('')
const sending = ref(false)
const typing = ref(false)
const showQuick = ref(true)
const listRef = ref(null)

let streamTask = null
let lastScroll = 0

function scrollToBottom() {
  const el = listRef.value
  if (el) el.scrollTop = el.scrollHeight
}

function throttledScroll() {
  const now = Date.now()
  if (now - lastScroll < 100) return
  lastScroll = now
  nextTick(scrollToBottom)
}

function findMsg(id) {
  return messages.value.find(m => m.id === id)
}

function sendText(text) {
  const trimmed = (text || '').trim()
  if (!trimmed || sending.value) return

  const replyId = nextId()
  messages.value.push({ id: nextId(), role: 'user', text: trimmed })
  messages.value.push({
    id: replyId,
    role: 'agent',
    text: '',
    intentLabel: '',
    source: '',
    logged: [],
    unmatched: [],
    streaming: true
  })

  input.value = ''
  sending.value = true
  typing.value = true
  showQuick.value = false
  nextTick(scrollToBottom)

  streamTask = api.agentChatStream(trimmed, {
    onMeta: meta => {
      const msg = findMsg(replyId)
      if (!msg) return
      msg.intentLabel = INTENT_LABELS[meta.intent] || '助手'
      msg.source = meta.source || ''
    },
    onDelta: chunk => {
      if (typing.value) typing.value = false
      const msg = findMsg(replyId)
      if (!msg || !chunk) return
      msg.text += chunk
      throttledScroll()
    },
    onDone: vo => finishStream(replyId, vo),
    onError: err => failStream(replyId, trimmed, err)
  })
}

function send() {
  sendText(input.value)
}

function useQuick(prompt) {
  input.value = prompt
  send()
}

function finishStream(id, vo) {
  sending.value = false
  typing.value = false
  const msg = findMsg(id)
  if (!msg) return
  msg.streaming = false
  msg.logged = (vo && vo.logged) || []
  msg.unmatched = (vo && vo.unmatched) || []
  if (vo && vo.intent) msg.intentLabel = INTENT_LABELS[vo.intent] || '助手'
  if (vo && vo.source) msg.source = vo.source
  // done 里带完整文本，覆盖一次保证和流式结果一致
  if (vo && vo.reply) msg.text = vo.reply
  nextTick(scrollToBottom)
}

/** 流式失败：已有内容保留并标记中断；完全没内容则回退普通接口 */
async function failStream(id, originalText, err) {
  sending.value = false
  typing.value = false
  const msg = findMsg(id)
  if (!msg) return

  if (msg.text) {
    msg.streaming = false
    toast('生成中断')
    return
  }

  try {
    const vo = await api.agentChat(originalText)
    msg.text = vo.reply || ''
    msg.intentLabel = INTENT_LABELS[vo.intent] || '助手'
    msg.source = vo.source || ''
    msg.logged = vo.logged || []
    msg.unmatched = vo.unmatched || []
    msg.streaming = false
    nextTick(scrollToBottom)
  } catch (e) {
    msg.text = '请求失败：' + ((e && e.message) || (err && err.message) || '请稍后再试')
    msg.streaming = false
    nextTick(scrollToBottom)
  }
}

/** 未匹配食物：输入克数后按当前时段就近的餐次入库 */
async function pickCandidate(food) {
  const inputGrams = window.prompt('添加「' + food.name + '」，输入克数（默认 100）', '100')
  if (inputGrams === null) return
  const grams = Number(inputGrams) > 0 ? Number(inputGrams) : 100
  try {
    await api.addFoodLog({ foodId: Number(food.id), amountG: grams, meal: guessMeal() })
    toast('已记录 ' + food.name)
  } catch (err) {
    toast(err.message || '记录失败')
  }
}

async function resetMemory() {
  if (!window.confirm('会删除后端保存的多轮对话上下文，饮食记录不受影响。')) return
  try {
    await api.clearAgentMemory()
    messages.value = [{ id: nextId(), role: 'agent', text: '记忆已清空，重新开始吧。' }]
    showQuick.value = true
  } catch (err) {
    toast(err.message || '清空失败')
  }
}

onMounted(() => {
  nextTick(scrollToBottom)
})

onBeforeUnmount(() => {
  if (streamTask) streamTask.abort()
})
</script>

<template>
  <div class="chat-page">
    <header class="chat-head between">
      <div class="row head-left">
        <div class="head-avatar">AI</div>
        <div>
          <div class="head-title">FitLife 助手</div>
          <div class="head-sub">多轮记忆 · 可连续追问</div>
        </div>
      </div>
      <button class="reset" @click="resetMemory">清空</button>
    </header>

    <div ref="listRef" class="msg-scroll">
      <div
        v-for="(item, index) in messages"
        :key="item.id"
        class="msg"
        :class="{ mine: item.role === 'user' }"
        :style="{ animationDelay: Math.min(index * 26, 260) + 'ms' }"
      >
        <div class="bubble" :class="item.role">
          <div class="bubble-text">{{ item.text }}<span v-if="item.streaming" class="stream-caret"></span></div>

          <div v-if="item.role === 'agent' && item.intentLabel" class="source">
            <span class="chip">{{ item.intentLabel }}</span>
            <span v-if="item.source" class="chip ghost">{{ item.source === 'LLM' ? '大模型' : '规则链路' }}</span>
          </div>

          <div v-if="item.logged && item.logged.length" class="logged">
            <div v-for="log in item.logged" :key="log.id" class="logged-item">
              <span class="small">{{ log.foodName }} {{ log.amountG }}g</span>
              <span class="small muted num">{{ log.kcal }} kcal</span>
            </div>
          </div>

          <div v-if="item.unmatched && item.unmatched.length" class="unmatched">
            <div v-for="miss in item.unmatched" :key="miss.name" class="unmatched-item">
              <div class="small muted">食物库里没找到「{{ miss.name }}」，选一个手动加：</div>
              <div class="candidates">
                <button
                  v-for="food in miss.candidates"
                  :key="food.id"
                  class="candidate"
                  @click="pickCandidate(food)"
                >{{ food.name }}</button>
              </div>
            </div>
          </div>
        </div>
      </div>

      <div v-if="typing" class="msg">
        <div class="bubble agent typing-bubble">
          <div class="typing-dots">
            <span class="t-dot"></span>
            <span class="t-dot"></span>
            <span class="t-dot"></span>
          </div>
        </div>
      </div>
    </div>

    <div v-if="showQuick" class="quick">
      <div class="quick-title">试试这样问</div>
      <button v-for="prompt in quickPrompts" :key="prompt" class="quick-item" @click="useQuick(prompt)">
        <span class="quick-text">{{ prompt }}</span>
        <span class="quick-arrow">›</span>
      </button>
    </div>

    <div class="input-bar">
      <input
        v-model="input"
        class="chat-input"
        placeholder="说说吃了什么，或者问问今天的状态"
        @keyup.enter="send"
      />
      <button class="send-btn" :class="{ disabled: sending }" @click="send">{{ sending ? '生成中' : '发送' }}</button>
    </div>
  </div>
</template>

<style scoped>
.chat-page {
  height: 100%;
  display: flex;
  flex-direction: column;
  background:
    radial-gradient(420px 260px at 100% 0%, rgba(139, 92, 246, 0.08), transparent 70%),
    var(--bg);
}

/* ------------------------------ 头部 ------------------------------ */
.chat-head {
  flex-shrink: 0;
  padding: 12px 16px 10px;
}

.head-avatar {
  width: 38px;
  height: 38px;
  border-radius: 13px;
  background: var(--grad-brand);
  color: #fff;
  font-size: 13px;
  font-weight: 800;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-right: 10px;
  box-shadow: 0 6px 14px rgba(99, 102, 241, 0.32);
}

.head-title {
  font-size: 15px;
  font-weight: 700;
  color: var(--ink);
}

.head-sub {
  font-size: 11px;
  color: var(--ink-3);
  margin-top: 1px;
}

.reset {
  font-size: 12px;
  color: var(--ink-3);
  padding: 6px 12px;
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.8);
  border: 1px solid var(--line);
  transition: transform 0.16s var(--ease), color 0.2s;
}

.reset:active {
  transform: scale(0.95);
  color: var(--ink-2);
}

/* ------------------------------ 消息区 ------------------------------ */
.msg-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  -webkit-overflow-scrolling: touch;
  padding: 6px 14px 12px;
}

.msg {
  display: flex;
  margin-bottom: 12px;
  animation: msg-in 0.34s var(--ease) both;
}

.msg.mine {
  justify-content: flex-end;
}

@keyframes msg-in {
  from {
    opacity: 0;
    transform: translateY(10px) scale(0.98);
  }
  to {
    opacity: 1;
    transform: translateY(0) scale(1);
  }
}

.bubble {
  max-width: 86%;
  padding: 11px 14px;
  border-radius: 18px;
  font-size: 14px;
  line-height: 1.65;
  word-break: break-word;
}

.bubble.agent {
  background: #fff;
  color: var(--ink);
  border-top-left-radius: 6px;
  box-shadow: 0 4px 14px rgba(23, 28, 43, 0.06);
}

.bubble.user {
  background: var(--grad-brand);
  color: #fff;
  border-top-right-radius: 6px;
  box-shadow: 0 6px 16px rgba(99, 102, 241, 0.28);
}

.bubble-text {
  white-space: pre-wrap;
}

.stream-caret {
  display: inline-block;
  width: 2px;
  height: 14px;
  border-radius: 1px;
  background: #8b5cf6;
  margin-left: 2px;
  vertical-align: -2px;
  animation: caret-blink 0.9s steps(1) infinite;
}

@keyframes caret-blink {
  0%,
  50% {
    opacity: 1;
  }
  51%,
  100% {
    opacity: 0;
  }
}

.source {
  display: flex;
  gap: 5px;
  margin-top: 8px;
}

.chip {
  font-size: 10px;
  padding: 2px 7px;
  border-radius: 9px;
  background: rgba(99, 102, 241, 0.1);
  color: #5b5bd6;
}

.chip.ghost {
  background: #f1f4fa;
  color: var(--ink-3);
}

.logged {
  margin-top: 9px;
  border-top: 1px dashed #eef1f7;
  padding-top: 8px;
}

.logged-item {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  padding: 3px 0;
  color: var(--ink-2);
}

.unmatched {
  margin-top: 9px;
  border-top: 1px dashed #eef1f7;
  padding-top: 8px;
}

.unmatched-item + .unmatched-item {
  margin-top: 8px;
}

.candidates {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 6px;
}

.candidate {
  font-size: 12px;
  padding: 4px 10px;
  border-radius: 12px;
  background: #eef0ff;
  color: #5b5bd6;
  transition: transform 0.16s var(--ease), background 0.2s;
}

.candidate:active {
  transform: scale(0.94);
  background: #e0e4ff;
}

/* 输入中三点 */
.typing-bubble {
  padding: 13px 16px;
}

.typing-dots {
  display: flex;
  gap: 5px;
}

.t-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  animation: dot-bounce 1.1s ease-in-out infinite;
}

.t-dot:nth-child(1) {
  background: #a78bfa;
}

.t-dot:nth-child(2) {
  background: #60a5fa;
  animation-delay: 0.16s;
}

.t-dot:nth-child(3) {
  background: #22d3ee;
  animation-delay: 0.32s;
}

@keyframes dot-bounce {
  0%,
  60%,
  100% {
    transform: translateY(0);
    opacity: 0.5;
  }
  30% {
    transform: translateY(-5px);
    opacity: 1;
  }
}

/* ------------------------------ 快捷问题 ------------------------------ */
.quick {
  flex-shrink: 0;
  padding: 4px 14px 8px;
}

.quick-title {
  font-size: 11.5px;
  color: var(--ink-3);
  margin-bottom: 7px;
}

.quick-item {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 13px;
  border-radius: 14px;
  background: #fff;
  box-shadow: 0 3px 10px rgba(23, 28, 43, 0.05);
  margin-bottom: 7px;
  transition: transform 0.16s var(--ease);
}

.quick-item:active {
  transform: scale(0.98);
}

.quick-text {
  font-size: 13px;
  color: var(--ink-2);
}

.quick-arrow {
  color: var(--brand);
  font-size: 16px;
}

/* ------------------------------ 输入栏 ------------------------------ */
.input-bar {
  flex-shrink: 0;
  display: flex;
  gap: 8px;
  align-items: center;
  padding: 10px 12px;
  background: rgba(255, 255, 255, 0.92);
  backdrop-filter: blur(12px);
  border-top: 1px solid rgba(238, 241, 247, 0.9);
}

.chat-input {
  flex: 1;
  min-width: 0;
  height: 42px;
  border-radius: 21px;
  border: 1px solid var(--line);
  background: #f7f9fc;
  padding: 0 15px;
  font-size: 14px;
  outline: none;
  transition: border-color 0.2s var(--ease), background 0.2s;
}

.chat-input:focus {
  border-color: rgba(99, 102, 241, 0.5);
  background: #fff;
}

.chat-input::placeholder {
  color: var(--ink-4);
}

.send-btn {
  flex-shrink: 0;
  height: 40px;
  padding: 0 17px;
  border-radius: 20px;
  background: var(--grad-brand);
  color: #fff;
  font-size: 13.5px;
  font-weight: 600;
  box-shadow: 0 6px 14px rgba(99, 102, 241, 0.32);
  transition: transform 0.16s var(--ease), opacity 0.2s;
}

.send-btn:active {
  transform: scale(0.95);
}

.send-btn.disabled {
  opacity: 0.55;
  pointer-events: none;
}
</style>

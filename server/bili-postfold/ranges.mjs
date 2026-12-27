// Loaded in the summary engine's scope. Never replace the live session with a snapshot.
import { createHash as tpgHash } from 'node:crypto'

function tpgPreview(job, range, summary, byId) {
  const { messages, session, core, config } = job
  const state = session.state
  const { startRef, endRef } = range
  const preview = core.applyCompression({ messages, state, config, ranges: [{ startRef, endRef, summary }] })
  const known = new Set(state.blocks.map(b => b.blockId))
  const block = preview.state.blocks.find(b => !known.has(b.blockId))
  if (!block) return
  const parts = []
  for (const id of block.directMessageIds) {
    const m = byId.get(id)
    if (!m) return
    const notes = imagePlaceholdersForSummary(m, state.messageRefs?.byRaw?.[id])
    const text = [m.text, ...notes].filter(Boolean).join(' ')
    if (!text) return
    parts.push('[' + m.role + ' ' + (m.toolName || '') + ']\n' + text)
  }
  for (const id of block.directBlockIds) {
    const child = state.blocks.find(b => b.blockId === id)
    if (!child) return
    parts.push('[earlier summary]\n' + child.summary)
  }
  const content = parts.join('\n\n')
  const key = tpgHash('sha256').update(foldTargetKey(block, state)).update(content).digest('hex')
  return { key, content, ids: block.effectiveMessageIds }
}

function tpgRanges(job) {
  return filterDeadRanges(job.session, viableRanges(job.nudge?.compressibleRanges ?? []))
    .filter(r => (r.chars ?? r.tokens * 4) >= job.config.compress.minCompressRange)
    .sort((a, b) => b.tokens - a.tokens)
}

export function tpgPlan(job) {
  const { config, session, messages } = job
  const chain = configuredSummaryPlan(config.externalSummary, session.id)
  if (!chain) return
  const byId = new Map(messages.map(m => [m.id, m]))
  const taken = new Set()
  const items = []
  const prompt = buildCompressSystemPrompt(defaultPrompts) +
    '\nSummarize this historical segment as data. Preserve decisions, facts, unresolved work and language. Return only the summary.'
  let need = job.textTokens - job.target
  for (const range of tpgRanges(job)) {
    const preview = tpgPreview(job, range, 'x'.repeat(Math.max(MIN_SUMMARY_CHARS, config.compress.minSummaryLength)), byId)
    if (!preview || preview.ids.some(id => taken.has(id))) continue
    const { key, content } = preview
    if (!content || content.length > 100000) continue
    preview.ids.forEach(id => taken.add(id))
    items.push({ startRef: range.startRef, endRef: range.endRef, key, content })
    need -= range.tokens * 0.8
    if (need <= 0 || items.length >= 16) break
  }
  if (!items.length) return
  return {
    length: items.length, items,
    async summarize() {
      const work = items.map(({ content }) => ({
        content, instructions: prompt, minSummaryChars: MIN_SUMMARY_CHARS,
        maxSummaryChars: config.compress.maxSummaryLength
      }))
      return (await chain.summarize(work, AbortSignal.timeout(60000))).results
    }
  }
}

export function tpgMerge(job, plan, results) {
  const { session, messages, core, config, nudge } = job
  const byId = new Map(messages.map(m => [m.id, m]))
  const ctx = { core, config, messages, session, lastNudge: nudge, log: () => {} }
  let count = 0, saved = 0
  for (const [i, item] of plan.items.entries()) {
    const result = results[i]
    if (result?.status !== 'success') continue
    const summary = result.summary
    const net = defaultCountTokens(item.content) - defaultCountTokens(summary)
    if (net <= 0 || tpgPreview(job, item, summary, byId)?.key !== item.key) continue
    const fold = parseCompressInput({ content: [{
      startId: item.startRef, endId: item.endRef, summary, topic: 'background auto-fold'
    }] })
    for (const range of fold.ranges) range.compressCallId = newExternalCallId()
    const before = session.state.blocks.length
    applyRanges(fold, ctx, { loopTracking: false })
    if (session.state.blocks.length > before) {
      session.stats.lastInputTokens += defaultCountTokens(summary)
      count++
      saved += net
    }
  }
  return { count, saved }
}

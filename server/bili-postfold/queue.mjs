// Loaded in the host module's scope by loader.cjs.
import { tpgPlan, tpgMerge } from './bili-74GWUQYD.js'

const tpgQueues = new WeakMap()
const tpgTracked = new WeakMap()

function tpgTrack({ prepared, session, ...settings }) {
  let queue = tpgQueues.get(session)
  if (!queue) {
    queue = { running: false, again: false, cooldown: 0 }
    tpgQueues.set(session, queue)
  }
  const job = { ...settings, session, messages: prepared.originalMessages, nudge: prepared.nudge }
  queue.latest = job
  tpgTracked.set(prepared, { queue, job })
}

function tpgObserve(pending, res) {
  if (!pending.prepared || !tpgTracked.has(pending.prepared)) return
  // Capture only terminal metadata. Keep the original output bytes and backpressure.
  let tail = ''
  const write = res.write
  const end = res.end
  const record = chunk => {
    if (typeof chunk === 'string' || Buffer.isBuffer(chunk))
      tail = (tail + chunk.slice(-4096).toString()).slice(-4096)
  }
  res.write = function(chunk, ...args) { record(chunk); return write.call(this, chunk, ...args) }
  res.end = function(chunk, ...args) { record(chunk); return end.call(this, chunk, ...args) }
  // AstrBot may close its HTTP reader immediately after the terminal SSE
  // frame, before Node emits finish. Both events require a final model reason.
  const settle = () => {
    res.off('finish', settle)
    res.off('close', settle)
    const item = tpgTracked.get(pending.prepared)
    if (!item) return
    const { queue, job } = item
    if (queue.latest !== job) return
    const reasons = [...tail.matchAll(/"finish_reason"\s*:\s*"([^"]+)"/g)]
    const reason = reasons.at(-1)?.[1]
    if (res.statusCode !== 200 || !job.target || !['stop', 'length'].includes(reason)) {
      job.log('debug', '[postfold] skip terminal=' + (reason || 'missing') + ' enabled=' + !!job.target)
      if (!queue.running) queue.latest = null
      return
    }
    job.finished = true
    job.textTokens += Number(tail.match(/"completion_tokens"\s*:\s*(\d+)/)?.[1] || 0)
    setImmediate(() => tpgSchedule(queue, job))
  }
  res.once('finish', settle)
  res.once('close', settle)
}

function tpgSchedule(queue, job) {
  if (queue.latest !== job) return
  if (Date.now() < queue.cooldown) {
    queue.latest = null
    return
  }
  const { session, log, target } = job
  const note = msg => log('info', '[postfold] ' + msg)
  const estimate = Math.round(job.textTokens)
  if (queue.running) {
    queue.again = true
    note('coalesced while summarizing')
    return
  }
  if (estimate < target + AUTO_FOLD_MIN_BENEFIT_TOKENS) {
    note('below threshold tokens=' + estimate)
    queue.latest = null
    return
  }
  queue.running = true
  queue.again = false
  acquireInFlight(session)
  const started = Date.now()
  // Wait for a safe snapshot and commit point only. No network I/O under the lock.
  async function run() {
    const plan = await withSessionLock(session, () =>
      queue.latest === job && peekSession(session.id) === session ? tpgPlan(job) : null)
    if (!plan) return
    note('start tokens=' + estimate + ' ranges=' + plan.length)
    const results = await plan.summarize()
    await withSessionLock(session, () => {
      const live = queue.latest
      if (peekSession(session.id) !== session || !live.target || live.model !== job.model) return
      const { count, saved } = tpgMerge(live, plan, results)
      if (count) {
        live.textTokens = Math.max(0, live.textTokens - saved)
        markDirty(session)
      }
      if (saved < AUTO_FOLD_MIN_BENEFIT_TOKENS) queue.cooldown = Date.now() + 600000
      note('merged=' + count + ' saved=' + saved + ' elapsedMs=' + (Date.now() - started))
    })
  }
  run().catch(error => {
    queue.cooldown = Date.now() + 600000
    log('warn', '[postfold] skipped: ' + error.name + ' ' + error.stack?.split('\n')[1])
  }).finally(() => {
    queue.running = false
    releaseInFlight(session)
    const last = queue.latest
    if (queue.again && last.finished) setImmediate(() => tpgSchedule(queue, last))
    else if (last === job) queue.latest = null
  })
}

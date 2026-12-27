// Node 26 preload for billion-context 0.1.219. No changes to installed files.
const { registerHooks } = require('node:module')
const { readFileSync } = require('node:fs')
const { createHash } = require('node:crypto')
const { join } = require('node:path')
const { fileURLToPath } = require('node:url')

if (!require('node:worker_threads').isMainThread || !process.argv[1]) return
const root = join(require('node:path').dirname(process.argv[1]), 'chunks')
const host = join(root, 'bili-KKNVCWT4.js')
const engine = join(root, 'bili-74GWUQYD.js')
const matches = (file, hash) => {
  try { return createHash('sha256').update(readFileSync(file)).digest('hex') === hash }
  catch { return false }
}
function edit(source, needle, replacement) {
  if (source.split(needle).length !== 2) throw Error('Unexpected billion-context build')
  return source.replace(needle, () => replacement)
}

if (matches(host, 'dc185ae0db77487587b36664ae37951ac5fea07d1938dc6cd9bde55e6ce12740') &&
    matches(engine, 'b80c2cf7b12032c21cff15350667774a494d866321af6cd036326f5051b6f8b8')) {
  const extra = name => '\n' + readFileSync(join(__dirname, name), 'utf8')
  const engineCode = extra('ranges.mjs')
  const hostCode = extra('queue.mjs')
  registerHooks({
    load(url, context, next) {
      const result = next(url, context)
      if (!url.startsWith('file:')) return result
      const file = fileURLToPath(url)
      if (file !== host && file !== engine) return result
      let source = Buffer.from(result.source).toString()
      if (file === engine) return { ...result, source: source + engineCode }
      // Exclude ordinary growth from the synchronous path, never real overflow.
      source = edit(source, 'const growthArmed=autoFoldOn&&',
        'const tpgDeferred=prepared.protocol==="openai"&&!anonymous&&autoFoldOn&&statedWall===0;' +
        'const growthArmed=!tpgDeferred&&autoFoldOn&&')
      source = edit(source, 'const growthWorthIt=', `
        if (prepared.protocol==="openai"&&!anonymous)
          tpgTrack({prepared,session,config,core,log:log2,model,
            target:tpgDeferred?autoFoldTarget:0,textTokens:textChannel});
        const growthWorthIt=`)
      source = edit(source, 'try{await forward(req,res,opts,pendingForward.body,',
        'tpgObserve(pendingForward,res);try{await forward(req,res,opts,pendingForward.body,')
      return { ...result, source: source + hostCode }
    }
  })
} else {
  console.warn('[postfold] unsupported proxy build; keeping native foreground folding')
}

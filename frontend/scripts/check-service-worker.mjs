// Fails the build when the generated service worker would leave the app broken in
// production, where nothing else shows it. Runs at the end of `yarn generate`.
import { readFileSync } from 'node:fs'

const file = process.argv[2] ?? '.output/public/sw.js'
const source = readFileSync(file, 'utf8')

const urls = [...source.matchAll(/\burl:\s*[`"']([^`"']+)[`"']/g)].map(match => match[1])
const pages = urls.filter(url => url.endsWith('.html') || !/\.\w+$/.test(url))
const denylist = source.match(/denylist:\s*\[(.*?)\]/s)?.[1] ?? ''

const problems = []
if (!pages.includes('/')) {
  problems.push('it does not store "/", so the app does not open without a connection')
}
const extraPages = pages.filter(url => url !== '/')
if (extraPages.length > 0) {
  problems.push(`it stores other pages, which nginx redirects, so it cannot be installed: ${extraPages.join(', ')}`)
}
for (const path of ['api', 'h2']) {
  if (!denylist.includes(path)) {
    problems.push(`it answers /${path}/ with the app instead of asking the server`)
  }
}

if (problems.length > 0) {
  console.error(`The service worker ${file} is wrong:\n- ${problems.join('\n- ')}`)
  process.exit(1)
}
console.log(`Service worker OK: ${urls.length} files stored`)

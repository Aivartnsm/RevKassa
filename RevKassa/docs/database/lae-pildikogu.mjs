// AINULT ARENDUSES: laeb kaustast pildid pildikokku (B50), nt pärast 1_reset → 2_create → 3_import, ja annab
// tootepildid.json järgi igale arenduse tootele tema pildi.
// Pildid käivad läbi rakenduse API (sama töötlus kui lehel "Pildikogu": servad maha, 480 px, eelvaade), seega
// backend peab töötama. Juba kogus olevad nimed jäetakse vahele ja pilt antakse ainult tootele, millel seda veel
// pole: skripti võib korduvalt käivitada ja admini enda valik rakenduses jääb alles.
//
//   node docs/database/lae-pildikogu.mjs C:\Users\aivar\Desktop\alecoq-pildid
//   node docs/database/lae-pildikogu.mjs ~/pildid --url http://localhost:8080 --email mari@example.org --password parool123
//
// --mapping <fail>: teine toode → pilt fail (vaikimisi tootepildid.json selle skripti kõrval); --no-products: ainult kogu.
// Vaikimisi arenduse admin 3_import.sql-ist (mari@example.org / parool123). Keeldub töötamast mujal kui localhost-is:
// tootmise kogu täidetakse lehelt.

import { readdir, readFile } from 'node:fs/promises'
import { basename, dirname, extname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const PICTURE_TYPES = { '.png': 'image/png', '.webp': 'image/webp', '.jpg': 'image/jpeg', '.jpeg': 'image/jpeg' }
const PAGE_SIZE_GUARD = 1000

const options = parseArguments(process.argv.slice(2))
const baseUrl = new URL(options.url)
if (!['localhost', '127.0.0.1', '[::1]'].includes(baseUrl.hostname)) {
  fail('Ainult arenduses: --url peab olema localhost (praegu ' + baseUrl.hostname + ').')
}

const cookies = new Map()
await login()
const existing = await loadLibrary()
const files = await findPictures(options.folder)
console.log(`Kaustas ${files.length} pilti, kogus juba ${existing.size}.`)

let added = 0
let skipped = 0
const failed = []
for (const file of files) {
  const name = nameFromFileName(basename(file))
  if (existing.has(searchKey(name))) {
    skipped++
    continue
  }
  const response = await upload(file, name)
  if (response.ok) {
    added++
    existing.set(searchKey(name), (await response.json()).imageId)
  } else {
    failed.push(`${basename(file)}: HTTP ${response.status} ${await response.text()}`)
  }
  process.stdout.write(`\r${added + skipped + failed.length} / ${files.length}`)
}
console.log(`\nLisatud ${added}, vahele jäetud (juba olemas) ${skipped}, ebaõnnestus ${failed.length}.`)
failed.forEach(line => console.log('  ' + line))
const productProblems = options.products ? await givePicturesToProducts(existing) : []
process.exitCode = failed.length > 0 || productProblems.length > 0 ? 1 : 0

// ---- helpers ----

function parseArguments(args) {
  const result = {
    folder: null, url: 'http://localhost:8080', email: 'mari@example.org', password: 'parool123',
    mapping: join(dirname(fileURLToPath(import.meta.url)), 'tootepildid.json'), products: true
  }
  for (let i = 0; i < args.length; i++) {
    const flag = args[i]
    if (['--url', '--email', '--password', '--mapping'].includes(flag)) {
      result[flag.slice(2)] = args[++i]
    } else if (flag === '--no-products') {
      result.products = false
    } else if (!flag.startsWith('--') && result.folder === null) {
      result.folder = flag
    } else {
      fail('Tundmatu argument: ' + flag)
    }
  }
  if (result.folder === null) {
    fail('Kasutus: node docs/database/lae-pildikogu.mjs <piltide kaust> [--url ...] [--email ...] [--password ...]')
  }
  return result
}

// The same session cookies as a browser: the CSRF token comes as a cookie and goes back as a header
async function request(path, init = {}) {
  const headers = new Headers(init.headers || {})
  if (cookies.size > 0) {
    headers.set('Cookie', [...cookies].map(([key, value]) => key + '=' + value).join('; '))
  }
  if (cookies.has('XSRF-TOKEN')) {
    headers.set('X-XSRF-TOKEN', decodeURIComponent(cookies.get('XSRF-TOKEN')))
  }
  const response = await fetch(new URL(path, baseUrl), { ...init, headers, redirect: 'manual' })
  for (const cookie of response.headers.getSetCookie()) {
    const [pair] = cookie.split(';')
    const [key, ...value] = pair.split('=')
    cookies.set(key.trim(), value.join('='))
  }
  return response
}

async function login() {
  try {
    await request('/api/auth/device')
  } catch (error) {
    fail(`Backend ei vasta aadressil ${baseUrl.origin} (${error.cause ? error.cause.code : error.message}). Käivita rakendus enne.`)
  }
  const response = await request('/api/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email: options.email, password: options.password })
  })
  if (!response.ok) {
    fail(`Sisselogimine ebaõnnestus (HTTP ${response.status}). Kas andmebaas on 3_import.sql-iga täidetud?`)
  }
  const session = await response.json()
  if (session.role !== 'ADMIN') {
    fail(options.email + ' pole admin.')
  }
}

// Every picture in the library: search key of its name → its id
async function loadLibrary() {
  const names = new Map()
  for (let page = 0; page < PAGE_SIZE_GUARD; page++) {
    const response = await request('/api/admin/image-library?page=' + page)
    if (!response.ok) {
      fail(`Pildikogu ei avanenud (HTTP ${response.status}).`)
    }
    const body = await response.json()
    body.images.forEach(image => names.set(searchKey(image.name), image.imageId))
    if (!body.hasNext) {
      break
    }
  }
  return names
}

/**
 * tootepildid.json: { "tooted": { "<toote nimi>": "<pildi nimi kogus>" } }. A product that already has a picture is
 * left alone: what an admin chose in the app stays.
 */
async function givePicturesToProducts(library) {
  let mapping
  try {
    mapping = JSON.parse(await readFile(options.mapping, 'utf8')).tooted || {}
  } catch (error) {
    console.log(`Toodete pilte ei antud: ${options.mapping} ei avanenud (${error.message}).`)
    return ['mapping']
  }
  const response = await request('/api/admin/products')
  if (!response.ok) {
    fail(`Tooted ei avanenud (HTTP ${response.status}).`)
  }
  const products = new Map((await response.json()).map(product => [searchKey(product.name), product]))
  let given = 0
  let kept = 0
  const problems = []
  for (const [productName, pictureName] of Object.entries(mapping)) {
    const product = products.get(searchKey(productName))
    const imageId = library.get(searchKey(pictureName))
    if (!product) {
      problems.push(`toodet "${productName}" pole`)
    } else if (product.imageVersion !== null) {
      kept++
    } else if (imageId === undefined) {
      problems.push(`"${productName}": pilti "${pictureName}" pole kogus`)
    } else {
      const result = await request(`/api/admin/products/${product.id}/image/from-library/${imageId}`, { method: 'PUT' })
      if (result.ok) {
        given++
      } else {
        problems.push(`"${productName}": HTTP ${result.status}`)
      }
    }
  }
  console.log(`Tooted: pilt antud ${given}, oma pildiga juba ${kept}, probleeme ${problems.length}.`)
  problems.forEach(line => console.log('  ' + line))
  return problems
}

async function findPictures(folder) {
  let entries
  try {
    entries = await readdir(folder)
  } catch {
    fail('Kausta ei leitud: ' + folder)
  }
  // "_ylevaade.png" and other files starting with _ are notes, not products
  return entries
    .filter(entry => PICTURE_TYPES[extname(entry).toLowerCase()] && !entry.startsWith('_'))
    .sort()
    .map(entry => join(folder, entry))
}

async function upload(file, name) {
  const data = new FormData()
  data.append('file', new Blob([await readFile(file)], { type: PICTURE_TYPES[extname(file).toLowerCase()] }), basename(file))
  data.append('name', new Blob([name], { type: 'text/plain' }))
  return request('/api/admin/image-library', { method: 'POST', body: data })
}

// As the server names an upload without a name: "a-le-coq-porter.png" → "A Le Coq Porter"
function nameFromFileName(fileName) {
  const base = fileName.replace(/(\.(png|webp|jpe?g|gif))+$/i, '')
  const words = base.split(/[-_\s]+/).filter(word => word !== '')
  return words.length === 0 ? 'Pilt' : words.map(word => word[0].toUpperCase() + word.slice(1)).join(' ')
}

// As the server compares names: lower case, no accents, every run of other characters one space
// ("A. Le Coq 0,0" and "a-le-coq-0-0" are the same)
function searchKey(name) {
  return name.toLowerCase().normalize('NFD').replace(/\p{M}/gu, '').replace(/[^a-z0-9]+/g, ' ').trim()
}

function fail(message) {
  console.error(message)
  process.exit(1)
}

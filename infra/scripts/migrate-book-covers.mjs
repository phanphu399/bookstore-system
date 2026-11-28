#!/usr/bin/env node
/**
 * Script chuyển 1.500 ảnh bìa sách seed (V11, V12, V18) lên Cloudinary (folder novera/seed/books)
 * và sinh file Flyway migration V81__migrate_book_covers_cloudinary.sql.
 *
 * Thứ tự tìm bìa (Waterfall):
 *   1. Open Library (theo ISBN, ?default=false)
 *   2. Google Books API (theo ISBN hoặc intitle + inauthor, có kiểm tra độ khớp tiêu đề)
 *   3. Tiki Search API (hiệu quả cho sách Việt, có kiểm tra độ khớp tiêu đề)
 *   4. Fallback: tải chính ảnh picsum.photos hiện tại của sách đó và upload lên Cloudinary
 *
 * Cách chạy:
 *   node infra/scripts/migrate-book-covers.mjs --dry-run --limit=10
 *   node infra/scripts/migrate-book-covers.mjs --limit=20
 *   node infra/scripts/migrate-book-covers.mjs
 *   node infra/scripts/migrate-book-covers.mjs --generate-sql-only
 */

import crypto from 'node:crypto'
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const ROOT = path.resolve(__dirname, '../..')
const MIGRATION_DIR = path.join(ROOT, 'backend/src/main/resources/db/migration')
const STATE_FILE = path.join(__dirname, '.migrate-covers-state.json')
const V81_FILE = path.join(MIGRATION_DIR, 'V81__migrate_book_covers_cloudinary.sql')

const args = process.argv.slice(2)
const DRY_RUN = args.includes('--dry-run')
const SQL_ONLY = args.includes('--generate-sql-only')
const LIMIT = Number(args.find((a) => a.startsWith('--limit='))?.split('=')[1] ?? 0)
const CONCURRENCY = Math.max(1, Number(args.find((a) => a.startsWith('--concurrency='))?.split('=')[1] ?? 4))
const SEED_FOLDER =
  args.find((a) => a.startsWith('--folder='))?.split('=')[1] ||
  process.env.CLOUDINARY_SEED_FOLDER ||
  'novera/seed/books'

function loadEnvFile(filePath) {
  if (!fs.existsSync(filePath)) return
  const lines = fs.readFileSync(filePath, 'utf8').split(/\r?\n/)
  for (const raw of lines) {
    const line = raw.trim()
    if (!line || line.startsWith('#')) continue
    const eq = line.indexOf('=')
    if (eq <= 0) continue
    const key = line.slice(0, eq).trim()
    let val = line.slice(eq + 1).trim()
    if ((val.startsWith('"') && val.endsWith('"')) || (val.startsWith("'") && val.endsWith("'"))) {
      val = val.slice(1, -1)
    }
    if (!process.env[key]) {
      process.env[key] = val
    }
  }
}

loadEnvFile(path.join(ROOT, 'backend/.env'))
loadEnvFile(path.join(ROOT, 'infra/.env'))

const CLOUD_NAME = (process.env.CLOUDINARY_CLOUD_NAME || '').trim()
const API_KEY = (process.env.CLOUDINARY_API_KEY || '').trim()
const API_SECRET = (process.env.CLOUDINARY_API_SECRET || '').trim()
const GOOGLE_BOOKS_API_KEY = (process.env.GOOGLE_BOOKS_API_KEY || '').trim()
let googleBooksRateLimited = false

/** Parse danh sách tuple SQL từ VALUES (...), (...); */
function parseSqlTuples(sqlContent) {
  const valuesMatch = /\bVALUES\s*\r?\n/i.exec(sqlContent)
  if (!valuesMatch) return []
  let i = valuesMatch.index + valuesMatch[0].length
  const len = sqlContent.length
  const rows = []

  const skipWs = () => {
    while (i < len && /\s/.test(sqlContent[i])) i++
  }

  while (i < len) {
    skipWs()
    if (sqlContent[i] === ';') break
    if (sqlContent[i] === ',') {
      i++
      continue
    }
    if (sqlContent[i] !== '(') {
      i++
      continue
    }
    i++ // skip '('
    const tuple = []
    while (i < len) {
      skipWs()
      if (sqlContent[i] === ')') {
        i++
        break
      }
      if (sqlContent[i] === "'") {
        i++
        let str = ''
        while (i < len) {
          if (sqlContent[i] === "'") {
            if (sqlContent[i + 1] === "'") {
              str += "'"
              i += 2
            } else {
              i++
              break
            }
          } else {
            str += sqlContent[i++]
          }
        }
        tuple.push(str)
      } else if (sqlContent.slice(i, i + 6).toUpperCase() === 'ARRAY[') {
        i += 6
        let depth = 1
        let inStr = false
        const start = i
        while (i < len && depth > 0) {
          const ch = sqlContent[i]
          if (ch === "'") {
            if (inStr && sqlContent[i + 1] === "'") {
              i += 2
              continue
            }
            inStr = !inStr
          } else if (!inStr) {
            if (ch === '[') depth++
            else if (ch === ']') depth--
          }
          i++
        }
        tuple.push(sqlContent.slice(start, i - 1))
      } else {
        const start = i
        while (i < len && sqlContent[i] !== ',' && sqlContent[i] !== ')') i++
        const token = sqlContent.slice(start, i).trim()
        tuple.push(token.toUpperCase() === 'NULL' ? null : token)
      }
      skipWs()
      if (sqlContent[i] === ',') i++
    }
    if (tuple.length > 0) rows.push(tuple)
  }
  return rows
}

function loadBooksFromMigrations() {
  const authorSql = fs.readFileSync(path.join(MIGRATION_DIR, 'V10__authors.sql'), 'utf8')
  const authors = new Map()
  for (const row of parseSqlTuples(authorSql)) {
    if (row[0] && row[1]) authors.set(row[0], row[1])
  }

  const books = []
  for (const file of ['V11__books_part1.sql', 'V12__books_part2.sql', 'V18__books_part3.sql']) {
    const content = fs.readFileSync(path.join(MIGRATION_DIR, file), 'utf8')
    for (const row of parseSqlTuples(content)) {
      books.push({
        id: row[0],
        title: row[1],
        isbn: row[3] || null,
        authorName: row[8] ? authors.get(row[8]) ?? '' : '',
        fallbackPicsumUrl: row[19],
      })
    }
  }
  return books
}

function normalizeText(s) {
  return (s || '')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/g, 'd')
    .replace(/Đ/g, 'D')
    .toLowerCase()
    .replace(/[^a-z0-9\s]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
}

function titleSimilarity(a, b) {
  const na = normalizeText(a)
  const nb = normalizeText(b)
  if (!na || !nb) return 0
  if (na === nb || nb.includes(na) || na.includes(nb)) return 0.9
  const ta = new Set(na.split(' ').filter((w) => w.length > 1))
  const tb = new Set(nb.split(' ').filter((w) => w.length > 1))
  if (ta.size === 0 || tb.size === 0) return 0
  let overlap = 0
  for (const w of ta) {
    if (tb.has(w)) overlap++
  }
  return (2 * overlap) / (ta.size + tb.size)
}

function hasValidImageMagic(buf) {
  if (!buf || buf.length < 4000) return null
  if (buf[0] === 0xff && buf[1] === 0xd8 && buf[2] === 0xff) return 'image/jpeg'
  if (buf[0] === 0x89 && buf[1] === 0x50 && buf[2] === 0x4e && buf[3] === 0x47) return 'image/png'
  if (
    buf.length >= 12 &&
    buf.subarray(0, 4).toString('ascii') === 'RIFF' &&
    buf.subarray(8, 12).toString('ascii') === 'WEBP'
  ) {
    return 'image/webp'
  }
  return null
}

async function fetchWithTimeout(url, options = {}, timeoutMs = 12000) {
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), timeoutMs)
  try {
    return await fetch(url, {
      ...options,
      signal: controller.signal,
      headers: {
        'User-Agent': 'NoveraBookstoreCoverMigrator/1.0',
        ...options.headers,
      },
    })
  } finally {
    clearTimeout(timer)
  }
}

async function downloadImage(url) {
  try {
    const res = await fetchWithTimeout(url, { redirect: 'follow' }, 15000)
    if (!res.ok) return null
    const buf = Buffer.from(await res.arrayBuffer())
    const mime = hasValidImageMagic(buf)
    if (!mime) return null
    return { buf, mime, sourceUrl: url }
  } catch {
    return null
  }
}

async function tryOpenLibrary(isbn) {
  if (!isbn) return null
  return downloadImage(`https://covers.openlibrary.org/b/isbn/${encodeURIComponent(isbn)}-L.jpg?default=false`)
}

function upgradeGoogleImageUrl(rawUrl) {
  if (!rawUrl) return []
  const https = rawUrl.replace(/^http:\/\//i, 'https://').replace(/&edge=curl/gi, '')
  const zoom2 = https.includes('zoom=') ? https.replace(/zoom=\d+/, 'zoom=2') : `${https}&zoom=2`
  return zoom2 === https ? [https] : [zoom2, https]
}

async function tryGoogleBooksByIsbn(isbn) {
  if (!isbn || googleBooksRateLimited) return null
  try {
    const keyParam = GOOGLE_BOOKS_API_KEY ? `&key=${encodeURIComponent(GOOGLE_BOOKS_API_KEY)}` : ''
    const res = await fetchWithTimeout(
      `https://www.googleapis.com/books/v1/volumes?q=isbn:${encodeURIComponent(isbn)}&maxResults=3${keyParam}`,
    )
    if (res.status === 429) {
      googleBooksRateLimited = true
      return null
    }
    if (!res.ok) return null
    const data = await res.json()
    for (const item of data.items ?? []) {
      const links = item?.volumeInfo?.imageLinks
      const raw = links?.extraLarge || links?.large || links?.medium || links?.thumbnail || links?.smallThumbnail
      for (const candidate of upgradeGoogleImageUrl(raw)) {
        const img = await downloadImage(candidate)
        if (img) return img
      }
    }
  } catch {
    return null
  }
  return null
}

async function tryGoogleBooksByTitle(title, authorName) {
  if (googleBooksRateLimited) return null
  try {
    const firstAuthor = (authorName || '').split(/[&,]/)[0].trim()
    const query = firstAuthor ? `intitle:${title} inauthor:${firstAuthor}` : `intitle:${title}`
    const keyParam = GOOGLE_BOOKS_API_KEY ? `&key=${encodeURIComponent(GOOGLE_BOOKS_API_KEY)}` : ''
    const res = await fetchWithTimeout(
      `https://www.googleapis.com/books/v1/volumes?q=${encodeURIComponent(query)}&maxResults=5${keyParam}`,
    )
    if (res.status === 429) {
      googleBooksRateLimited = true
      return null
    }
    if (!res.ok) return null
    const data = await res.json()
    for (const item of data.items ?? []) {
      const info = item?.volumeInfo
      if (!info?.title || titleSimilarity(title, info.title) < 0.55) continue
      const links = info.imageLinks
      const raw = links?.extraLarge || links?.large || links?.medium || links?.thumbnail || links?.smallThumbnail
      for (const candidate of upgradeGoogleImageUrl(raw)) {
        const img = await downloadImage(candidate)
        if (img) return img
      }
    }
  } catch {
    return null
  }
  return null
}

async function tryOpenLibrarySearch(title) {
  try {
    const res = await fetchWithTimeout(
      `https://openlibrary.org/search.json?title=${encodeURIComponent(title)}&limit=5`,
    )
    if (!res.ok) return null
    const data = await res.json()
    for (const doc of data.docs ?? []) {
      if (!doc?.cover_i || !doc?.title) continue
      if (titleSimilarity(title, doc.title) < 0.65) continue
      const img = await downloadImage(
        `https://covers.openlibrary.org/b/id/${doc.cover_i}-L.jpg?default=false`,
      )
      if (img) return img
    }
  } catch {
    return null
  }
  return null
}

async function tryAppleBooksSearch(title) {
  try {
    const res = await fetchWithTimeout(
      `https://itunes.apple.com/search?media=ebook&limit=5&term=${encodeURIComponent(title)}`,
    )
    if (!res.ok) return null
    const data = await res.json()
    for (const item of data.results ?? []) {
      if (!item?.trackName || !item?.artworkUrl100) continue
      if (titleSimilarity(title, item.trackName) < 0.65) continue
      const hiRes = item.artworkUrl100.replace(/\/\d+x\d+bb\./, '/800x800bb.')
      const img = (await downloadImage(hiRes)) ?? (await downloadImage(item.artworkUrl100))
      if (img) return img
    }
  } catch {
    return null
  }
  return null
}

async function tryTikiSearch(title) {
  try {
    const res = await fetchWithTimeout(
      `https://tiki.vn/api/v2/products?q=${encodeURIComponent(title)}&limit=5`,
      { headers: { Accept: 'application/json' } },
    )
    if (!res.ok) return null
    const data = await res.json()
    for (const item of data.data ?? []) {
      if (!item?.name || !item?.thumbnail_url) continue
      if (titleSimilarity(title, item.name) < 0.6) continue
      const hiRes = item.thumbnail_url.replace(/\/cache\/\d+x\d+\//, '/cache/w1200/')
      const img = (await downloadImage(hiRes)) ?? (await downloadImage(item.thumbnail_url))
      if (img) return img
    }
  } catch {
    return null
  }
  return null
}

async function resolveCover(book) {
  if (book.isbn) {
    const ol = await tryOpenLibrary(book.isbn)
    if (ol) return { ...ol, source: 'open_library' }

    const gbIsbn = await tryGoogleBooksByIsbn(book.isbn)
    if (gbIsbn) return { ...gbIsbn, source: 'google_books_isbn' }
  }

  const gbTitle = await tryGoogleBooksByTitle(book.title, book.authorName)
  if (gbTitle) return { ...gbTitle, source: 'google_books_title' }

  const tiki = await tryTikiSearch(book.title)
  if (tiki) return { ...tiki, source: 'tiki' }

  const olSearch = await tryOpenLibrarySearch(book.title)
  if (olSearch) return { ...olSearch, source: 'open_library_search' }

  const apple = await tryAppleBooksSearch(book.title)
  if (apple) return { ...apple, source: 'apple_books' }

  const picsum = await downloadImage(book.fallbackPicsumUrl)
  if (picsum) return { ...picsum, source: 'picsum_fallback' }

  return null
}

async function uploadToCloudinary(book, image) {
  const timestamp = Math.floor(Date.now() / 1000)
  const paramsToSign = {
    folder: SEED_FOLDER,
    overwrite: 'true',
    public_id: book.id,
    timestamp: String(timestamp),
  }
  const signBase =
    Object.keys(paramsToSign)
      .sort()
      .map((k) => `${k}=${paramsToSign[k]}`)
      .join('&') + API_SECRET
  const signature = crypto.createHash('sha1').update(signBase).digest('hex')

  const ext = image.mime === 'image/png' ? 'png' : image.mime === 'image/webp' ? 'webp' : 'jpg'
  const form = new FormData()
  form.append('file', new Blob([image.buf], { type: image.mime }), `${book.id}.${ext}`)
  form.append('api_key', API_KEY)
  form.append('timestamp', String(timestamp))
  form.append('folder', SEED_FOLDER)
  form.append('public_id', book.id)
  form.append('overwrite', 'true')
  form.append('signature', signature)

  const res = await fetchWithTimeout(
    `https://api.cloudinary.com/v1_1/${CLOUD_NAME}/image/upload`,
    { method: 'POST', body: form },
    30000,
  )
  const text = await res.text()
  if (!res.ok) {
    throw new Error(`Cloudinary HTTP ${res.status}: ${text.slice(0, 200)}`)
  }
  const data = JSON.parse(text)
  if (!data.secure_url || !data.public_id) {
    throw new Error(`Cloudinary response thiếu secure_url/public_id`)
  }
  return { url: data.secure_url, publicId: data.public_id }
}

function sqlEscape(str) {
  return str.replace(/'/g, "''")
}

function writeV81Sql(books, state) {
  const entries = books
    .filter((b) => state[b.id]?.url && state[b.id]?.publicId)
    .map(
      (b) =>
        `    ('${b.id}'::uuid, '${sqlEscape(state[b.id].url)}', '${sqlEscape(state[b.id].publicId)}')`,
    )

  if (entries.length === 0) {
    console.log('Chưa có bản ghi nào hoàn thành để ghi V81.')
    return
  }

  const sql = `-- V81: Cập nhật ${entries.length} ảnh bìa sách seed từ picsum.photos sang Cloudinary (${SEED_FOLDER}).
-- Chỉ cập nhật các sách vẫn đang dùng placeholder picsum.photos hoặc NULL để không ghi đè ảnh admin tự đặt.

UPDATE books AS b
SET image_url = v.image_url,
    image_public_id = v.image_public_id
FROM (VALUES
${entries.join(',\n')}
) AS v(id, image_url, image_public_id)
WHERE b.id = v.id
  AND (b.image_url IS NULL OR b.image_url LIKE 'https://picsum.photos/%');
`
  fs.writeFileSync(V81_FILE, sql, 'utf8')
  console.log(`Đã xuất ${entries.length} bản ghi vào ${path.relative(ROOT, V81_FILE)}`)
}

async function main() {
  const books = loadBooksFromMigrations()
  console.log(`Đã đọc ${books.length} cuốn sách từ V11/V12/V18.`)

  const state = fs.existsSync(STATE_FILE)
    ? JSON.parse(fs.readFileSync(STATE_FILE, 'utf8'))
    : {}

  if (SQL_ONLY) {
    writeV81Sql(books, state)
    return
  }

  if (!DRY_RUN && (!CLOUD_NAME || !API_KEY || !API_SECRET)) {
    console.error('Thiếu CLOUDINARY_CLOUD_NAME / CLOUDINARY_API_KEY / CLOUDINARY_API_SECRET trong backend/.env')
    process.exit(1)
  }

  const pending = books.filter((b) => !state[b.id]?.url)
  const queue = LIMIT > 0 ? pending.slice(0, LIMIT) : pending
  console.log(
    `Chế độ: ${DRY_RUN ? 'DRY-RUN (không upload)' : `UPLOAD -> ${SEED_FOLDER}`} | Còn lại: ${pending.length} | Đợt này: ${queue.length} | Concurrency: ${CONCURRENCY}`,
  )

  const stats = {
    open_library: 0,
    open_library_search: 0,
    apple_books: 0,
    google_books_isbn: 0,
    google_books_title: 0,
    tiki: 0,
    picsum_fallback: 0,
    failed: 0,
  }
  let cursor = 0

  async function worker() {
    while (cursor < queue.length) {
      const idx = cursor++
      const book = queue[idx]
      try {
        const img = await resolveCover(book)
        if (!img) {
          stats.failed++
          console.warn(`[${idx + 1}/${queue.length}] FAIL (không tải được cả fallback): ${book.title}`)
          continue
        }
        stats[img.source]++
        if (DRY_RUN) {
          console.log(`[${idx + 1}/${queue.length}] [${img.source}] ${book.title} -> ${img.sourceUrl}`)
        } else {
          const uploaded = await uploadToCloudinary(book, img)
          state[book.id] = { url: uploaded.url, publicId: uploaded.publicId, source: img.source }
          if ((idx + 1) % 10 === 0 || idx + 1 === queue.length) {
            fs.writeFileSync(STATE_FILE, JSON.stringify(state, null, 2), 'utf8')
          }
          console.log(`[${idx + 1}/${queue.length}] [${img.source}] OK: ${book.title}`)
        }
      } catch (err) {
        stats.failed++
        console.warn(`[${idx + 1}/${queue.length}] ERROR (${book.title}): ${err.message}`)
      }
    }
  }

  await Promise.all(Array.from({ length: CONCURRENCY }, () => worker()))

  if (!DRY_RUN) {
    fs.writeFileSync(STATE_FILE, JSON.stringify(state, null, 2), 'utf8')
    writeV81Sql(books, state)
  }

  console.log('Tổng kết:', stats)
}

main().catch((err) => {
  console.error(err)
  process.exit(1)
})

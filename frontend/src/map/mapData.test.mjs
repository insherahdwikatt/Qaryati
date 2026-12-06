import test from 'node:test'
import assert from 'node:assert/strict'
import { readFile } from 'node:fs/promises'
import { positionOf, loadMapVillages, loadPreviewPopulation, findPhotograph } from './mapData.js'

test('a marker requires a complete numeric pair within the project region', () => {
  assert.deepEqual(positionOf({ latitude: '31.71945', longitude: 35.14103 }), [31.71945, 35.14103])
  for (const [latitude, longitude] of [[null, null], [31, ''], [' ', 35], [0, 0],
    [35, 31], ['Infinity', 35], [31, false], [31, [35]], [31, undefined]]) {
    assert.equal(positionOf({ latitude, longitude }), null)
  }
})

test('map pages are anonymous, independent of discovery filters and retain unlocated villages', async () => {
  const signal = new AbortController().signal
  const rows = await loadMapVillages(async (path, options) => {
    const u = new URL(path, 'https://example.test')
    assert.equal(u.pathname, '/villages')
    assert.equal(u.searchParams.has('q'), false)
    assert.equal(u.searchParams.get('size'), '100')
    assert.deepEqual(options, { credentials: 'omit', signal })
    return { totalPages: 2, content: u.searchParams.get('page') === '0'
      ? [{ id: 324, nameAr: 'ب' }] : [{ id: 324, nameAr: 'ب' }, { id: 998, nameAr: 'أ' }] }
  }, signal)
  assert.deepEqual(rows.map(v => v.id), [998, 324])
})

test('preview requests only selected public population pages and retains approved competing evidence', async () => {
  const records = await loadPreviewPopulation(async (path, options) => {
    const u = new URL(path, 'https://example.test')
    assert.equal(u.pathname, '/villages/857/population-records')
    assert.equal(u.searchParams.get('status'), 'APPROVED')
    assert.equal(options.credentials, 'omit')
    const row = { status: 'APPROVED', referenceYear: 2017, populationValue: 100 }
    return { totalPages: 2, content: u.searchParams.get('page') === '0'
      ? [{ ...row, id: 1 }, { ...row, id: 2, status: 'PENDING', referenceYear: 2020 }]
      : [{ ...row, id: 3, supersedesId: 1 }, { ...row, id: 4, populationValue: 120 }] }
  }, 857)
  assert.deepEqual(records.map(r => r.id), [3, 4])
  await assert.rejects(loadPreviewPopulation(async () => { throw Error('offline') }, 857))
})

test('photos require matching locality and governorate and ship with source, license, and a local WebP', async () => {
  const photos = JSON.parse(await readFile(new URL('./photographs.json', import.meta.url)))
  const ids = new Set()
  for (const photo of photos) {
    assert.equal(findPhotograph(photos, photo.locality, photo.governorate), photo)
    assert.equal(findPhotograph(photos, photo.locality, 'محافظة أخرى'), undefined)
    assert.ok(photo.alt && photo.author && photo.license && photo.title)
    assert.match(photo.source, /^https:\/\/commons\.wikimedia\.org\/wiki\/File:/)
    assert.match(photo.licenseUrl, /^https:\/\//)
    const file = await readFile(new URL('../../public/villages/' + photo.file, import.meta.url))
    assert.equal(file.toString('ascii', 8, 12), 'WEBP')
    ids.add(photo.governorate + '/' + photo.locality)
  }
  assert.equal(ids.size, photos.length)
})

test('the bundled boundary includes the West Bank and Gaza in geographic longitude/latitude', async () => {
  const source = JSON.parse(await readFile(new URL('./palestine-boundary.json', import.meta.url)))
  const feature = source.features.find(f => f.properties.shapeISO === 'PSE' || f.properties.shapeGroup === 'PSE')
  assert.equal(feature.geometry.type, 'MultiPolygon')
  assert.ok(feature.geometry.coordinates.some(([ring]) => ring.every(([x]) => x < 34.7)))
  assert.ok(feature.geometry.coordinates.some(([ring]) => ring.some(([x,y]) => x > 35 && y > 32)))
})

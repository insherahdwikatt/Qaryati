import test from 'node:test'
import assert from 'node:assert/strict'
import {
  buildArabicReasons,
  formatCategoryAr,
  formatDistanceKm,
  formatSimilarityPercent,
} from './analyticsLabels.js'

test('formats normalized categories, similarity scores, and distances safely', () => {
  assert.equal(formatCategoryAr('archaeological_site'), 'موقع أثري')
  assert.equal(formatCategoryAr('custom_category'), 'custom category')
  assert.equal(formatCategoryAr(''), '')
  assert.equal(formatSimilarityPercent(0.846), '85%')
  assert.equal(formatSimilarityPercent(null), '—')
  assert.equal(formatDistanceKm(4.26), '4.3 كم')
  assert.equal(formatDistanceKm(null), null)
})

test('builds Arabic reasons from backend structured dimensionScores and sharedCharacteristics', () => {
  const reasons = buildArabicReasons({
    distanceKm: 1.5,
    sharedCharacteristics: [
      { dimension: 'economicActivities', values: ['agriculture'] },
      { dimension: 'culturalHeritage', values: ['archaeological_site', 'water_system'] },
    ],
    dimensionScores: [
      { dimension: 'geographicDistance', comparable: true, score: 0.94 },
      { dimension: 'population', comparable: true, score: 0.88 },
      { dimension: 'landArea', comparable: false, score: null },
    ],
    explanations: ['fallback'],
  })

  assert.equal(reasons.length, 4)
  assert.match(reasons[0], /1\.5 كم/)
  assert.match(reasons[1], /الزراعة/)
  assert.match(reasons[2], /موقع أثري/)
  assert.match(reasons[3], /88%/)
})

test('falls back to backend explanations when no structured reasons match', () => {
  const reasons = buildArabicReasons({
    distanceKm: null,
    sharedCharacteristics: [],
    dimensionScores: [],
    explanations: ['Custom explanation'],
  })
  assert.deepEqual(reasons, ['Custom explanation'])
})

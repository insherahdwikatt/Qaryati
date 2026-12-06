export const DIMENSION_LABELS_AR = {
  geographicDistance: 'القرب الجغرافي',
  economicActivities: 'الأنشطة الاقتصادية والزراعية',
  culturalHeritage: 'التراث والمعالم الثقافية',
  historicalCharacteristics: 'الخصائص التاريخية',
  publicFacilities: 'المرافق العامة',
  population: 'الحجم السكاني المقارن',
  landArea: 'مساحة الأراضي',
}

export const COVERAGE_LABELS_AR = {
  Geography: 'الموقع الجغرافي',
  Population: 'السكان',
  History: 'التاريخ',
  Heritage: 'التراث',
  Economy: 'الاقتصاد',
  Facilities: 'المرافق العامة',
}

export const CATEGORY_LABELS_AR = {
  agriculture: 'الزراعة',
  agriculture_and_livelihoods: 'الزراعة وسبل العيش',
  agriculture_and_tourism: 'الزراعة والسياحة',
  economic_statistics: 'إحصاءات اقتصادية',
  local_economy: 'الاقتصاد المحلي',
  trade: 'التجارة',
  handicrafts: 'الحرف اليدوية',
  archaeological_site: 'موقع أثري',
  cultural_landmark: 'معلم ثقافي',
  cultural_landscape: 'مشهد ثقافي',
  historic_building: 'مبنى تاريخي',
  intangible_heritage: 'تراث غير مادي',
  religious_heritage: 'تراث ديني',
  religious_site: 'موقع ديني',
  shrine: 'مقام تاريخي',
  spring: 'نبع ماء',
  water_system: 'نظام ري وتراث مائي',
  archaeology: 'آثار وتاريخ قديم',
  cultural_history: 'تاريخ ثقافي',
  event: 'حدث تاريخي',
  historical_event: 'حدث تاريخي',
  local_history: 'تاريخ محلي',
  overview: 'نظرة تاريخية عامة',
  education: 'التعليم',
  health: 'الصحة',
  health_clinic: 'عيادة صحية',
  kindergarten: 'روضة أطفال',
  museum: 'متحف',
  school: 'مدرسة',
}

export function formatCategoryAr(token) {
  if (!token) return ''
  return CATEGORY_LABELS_AR[token] || token.replace(/_/g, ' ')
}

export function formatSimilarityPercent(score) {
  if (score == null || !Number.isFinite(Number(score))) return '—'
  return `${Math.round(Number(score) * 100)}%`
}

export function formatDistanceKm(distanceKm) {
  if (distanceKm == null || !Number.isFinite(Number(distanceKm))) return null
  return `${Number(distanceKm).toFixed(1)} كم`
}

/**
 * Builds concise Arabic recommendation reasons directly from the backend's
 * structured dimensionScores and sharedCharacteristics so the UI stays 100%
 * faithful to actual backend evidence.
 */
export function buildArabicReasons(recommendation) {
  const reasons = []
  const scores = Array.isArray(recommendation?.dimensionScores)
    ? recommendation.dimensionScores
    : []
  const sharedMap = new Map(
    (recommendation?.sharedCharacteristics || []).map(item => [
      item.dimension,
      item.values || [],
    ])
  )

  if (recommendation?.distanceKm != null) {
    const geoScore = scores.find(d => d.dimension === 'geographicDistance')
    if (geoScore?.comparable && geoScore.score > 0.35) {
      reasons.push(`قرب جغرافي بمسافة ${Number(recommendation.distanceKm).toFixed(1)} كم`)
    } else if (geoScore?.comparable) {
      reasons.push(`تبعد نحو ${Number(recommendation.distanceKm).toFixed(1)} كم`)
    }
  }

  for (const [dimension, values] of sharedMap.entries()) {
    if (values.length > 0) {
      const label = DIMENSION_LABELS_AR[dimension] || dimension
      const formatted = values.map(formatCategoryAr).join('، ')
      reasons.push(`تشترك في ${label}: ${formatted}`)
    }
  }

  const popDim = scores.find(d => d.dimension === 'population')
  if (popDim?.comparable && popDim.score >= 0.5) {
    reasons.push(`تقارب في الحجم السكاني المعتمد (${formatSimilarityPercent(popDim.score)})`)
  }

  const areaDim = scores.find(d => d.dimension === 'landArea')
  if (areaDim?.comparable && areaDim.score >= 0.5) {
    reasons.push(`تقارب في مساحة الأراضي (${formatSimilarityPercent(areaDim.score)})`)
  }

  if (reasons.length === 0 && Array.isArray(recommendation?.explanations)) {
    return recommendation.explanations
  }

  return reasons
}

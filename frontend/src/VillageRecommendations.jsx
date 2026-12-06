import { useEffect, useState } from 'react'
import {
  DIMENSION_LABELS_AR,
  buildArabicReasons,
  formatDistanceKm,
  formatSimilarityPercent,
} from './analyticsLabels'
import './VillageRecommendations.css'

export default function VillageRecommendations({
  villageId,
  request,
  onOpenVillage,
  onCompareWith,
}) {
  const [data, setData] = useState(null)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(true)
  const [expandedId, setExpandedId] = useState(null)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    let active = true

    async function loadRecommendations() {
      setLoading(true)
      setError('')
      try {
        const result = await request(
          `/villages/${villageId}/recommendations?limit=5`,
          { signal: controller.signal }
        )
        if (active && !controller.signal.aborted) {
          setData(result)
        }
      } catch (err) {
        if (active && !controller.signal.aborted) {
          setError(err.message || 'تعذر تحميل التوصيات المشابهة.')
        }
      } finally {
        if (active && !controller.signal.aborted) {
          setLoading(false)
        }
      }
    }

    loadRecommendations()

    return () => {
      active = false
      controller.abort()
    }
  }, [villageId, request, attempt])

  function retry() {
    setData(null)
    setError('')
    setAttempt(value => value + 1)
  }

  return (
    <section className="rec-panel" dir="rtl" aria-labelledby="similar-villages-heading">
      <div className="rec-header">
        <div>
          <span className="eyebrow">توصيات ذكية قابلة للتفسير</span>
          <h2 id="similar-villages-heading">قرى مشابهة</h2>
        </div>

        {data && (
          <span className="rec-meta">
            تم تقييم {data.evaluatedCandidates} قرية
          </span>
        )}
      </div>

      {loading && (
        <p className="rec-status">جاري تحليل القرى المشابهة بناءً على الأدلة المعتمدة...</p>
      )}

      {!loading && error && (
        <div className="rec-error-box" role="alert">
          <p className="error">{error}</p>
          <button type="button" className="secondary" onClick={retry}>
            إعادة المحاولة
          </button>
        </div>
      )}

      {!loading && !error && data && data.recommendations.length === 0 && (
        <div className="rec-empty">
          <p>
            لا توجد قرى مشابهة مستوفية للحد الأدنى من الأدلة المعتمدة القابلة للمقارنة حالياً.
          </p>
          {data.excludedForInsufficientEvidence > 0 && (
            <small>
              تم استبعاد {data.excludedForInsufficientEvidence} قرية لعدم كفاية الأبعاد المعتمدة المشتركة
              (الحد الأدنى: {data.minimumComparableDimensions} أبعاد بنسبة تغطية لا تقل عن{' '}
              {Math.round(data.minimumEvidenceCoverage * 100)}%).
            </small>
          )}
        </div>
      )}

      {!loading && !error && data && data.recommendations.length > 0 && (
        <div className="rec-grid">
          {data.recommendations.map(item => {
            const reasons = buildArabicReasons(item)
            const distanceText = formatDistanceKm(item.distanceKm)
            const percentText = formatSimilarityPercent(item.similarityScore)
            const isExpanded = expandedId === item.villageId

            return (
              <article className="rec-card" key={item.villageId}>
                <div className="rec-card-top">
                  <div>
                    <h3>{item.nameAr}</h3>
                    {item.nameEn && (
                      <span className="rec-en-name">{item.nameEn}</span>
                    )}
                    {item.governorateNameAr && (
                      <span className="rec-gov-badge">{item.governorateNameAr}</span>
                    )}
                  </div>

                  <div className="rec-score-pill" title="درجة التشابه المرجّحة">
                    <strong>{percentText}</strong>
                    <span>تشابه</span>
                  </div>
                </div>

                <div className="rec-bar" aria-hidden="true">
                  <div
                    className="rec-bar-fill"
                    style={{ width: `${Math.round(item.similarityScore * 100)}%` }}
                  />
                </div>

                <div className="rec-chips">
                  {distanceText && (
                    <span className="rec-chip">المسافة: {distanceText}</span>
                  )}
                  <span className="rec-chip">
                    {item.comparableDimensions} من {item.totalDimensions} أبعاد مقارنة
                  </span>
                </div>

                {reasons.length > 0 && (
                  <ul className="rec-reasons">
                    {reasons.slice(0, 4).map((reason, idx) => (
                      <li key={idx}>{reason}</li>
                    ))}
                  </ul>
                )}

                {isExpanded && (
                  <div className="rec-breakdown">
                    <h4>تفاصيل أبعاد التشابه</h4>
                    <ul>
                      {item.dimensionScores.map(dim => (
                        <li key={dim.dimension} className={dim.comparable ? 'dim-ok' : 'dim-na'}>
                          <span>{DIMENSION_LABELS_AR[dim.dimension] || dim.dimension}</span>
                          <strong>
                            {dim.comparable && dim.score != null
                              ? `${formatSimilarityPercent(dim.score)} (وزن ${Math.round((dim.effectiveWeight || 0) * 100)}%)`
                              : 'غير متوفر / غير قابل للمقارنة'}
                          </strong>
                        </li>
                      ))}
                    </ul>
                  </div>
                )}

                <div className="rec-actions">
                  <button
                    type="button"
                    className="primary rec-open-btn"
                    onClick={() => onOpenVillage(item.villageId)}
                  >
                    استعراض القرية ←
                  </button>

                  {onCompareWith && (
                    <button
                      type="button"
                      className="secondary"
                      onClick={() => onCompareWith(item.villageId)}
                    >
                      قارن مع هذه القرية
                    </button>
                  )}

                  <button
                    type="button"
                    className="rec-toggle-btn"
                    onClick={() =>
                      setExpandedId(isExpanded ? null : item.villageId)
                    }
                  >
                    {isExpanded ? 'إخفاء التفاصيل' : 'تفاصيل الأبعاد'}
                  </button>
                </div>
              </article>
            )
          })}
        </div>
      )}

      <p className="rec-disclaimer">
        تعكس درجات التشابه مدى التقارب في الأدلة المعتمدة المتوفرة حالياً فقط،
        ولا تمثل احتمالات إحصائية أو ضماناً لتطابق تاريخي أو جغرافي كامل.
      </p>
    </section>
  )
}

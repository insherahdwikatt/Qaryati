import { useEffect, useState } from 'react'
import { formatCategoryAr } from './analyticsLabels'
import './VillageEnhancements.css'

export default function VillageTimeline({ villageId, request }) {
  const [data, setData] = useState(null)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    const controller = new AbortController()
    let active = true

    async function load() {
      setLoading(true)
      setError('')
      try {
        const result = await request(`/villages/${villageId}/timeline`, {
          signal: controller.signal,
        })
        if (active && !controller.signal.aborted) {
          setData(result)
        }
      } catch (err) {
        if (active && !controller.signal.aborted) {
          setError(err.message || 'تعذر تحميل الخط الزمني.')
        }
      } finally {
        if (active && !controller.signal.aborted) {
          setLoading(false)
        }
      }
    }

    load()
    return () => {
      active = false
      controller.abort()
    }
  }, [villageId, request])

  if (loading) {
    return <p>جاري تحميل الخط الزمني المعتمد...</p>
  }

  if (error) {
    return <div className="error" role="alert">{error}</div>
  }

  if (!data) {
    return null
  }

  return (
    <div className="tl-wrap" dir="rtl">
      <div className="section-heading">
        <div>
          <h2>الخط الزمني للقرية</h2>
          <p className="tl-subtitle">
            تسلسل زمني يجمع الأحداث التاريخية المؤرّخة والسجلات السكانية المعتمدة فقط.
          </p>
        </div>
        <span className="result-count">{data.totalEvents} حدث وسجل مؤرّخ</span>
      </div>

      {data.events.length === 0 ? (
        <div className="empty">
          لا توجد سجلات تاريخية أو سكانية مؤرّخة ومعتمدة لعرضها على الخط الزمني حالياً.
        </div>
      ) : (
        <ol className="tl-list">
          {data.events.map(event => (
            <li
              key={`${event.recordType}-${event.recordId}`}
              className={`tl-item tl-${event.recordType.toLowerCase()}`}
            >
              <div className="tl-marker" aria-hidden="true" />
              <div className="tl-card">
                <div className="tl-card-head">
                  <span className="tl-year">
                    {event.exactDate || event.year}
                  </span>
                  <div className="tl-badges">
                    <span className="tl-badge">
                      {event.recordType === 'POPULATION' ? 'سجل سكاني' : 'حدث تاريخي'}
                    </span>
                    <span className="tl-badge subtle">
                      {event.datePrecision === 'EXACT_DATE' ? 'تاريخ دقيق' : 'دقة سنوية'}
                    </span>
                  </div>
                </div>

                <h3>
                  {event.recordType === 'POPULATION'
                    ? `${event.populationValue.toLocaleString()} نسمة`
                    : event.title || formatCategoryAr(event.category) || 'حدث تاريخي موثق'}
                </h3>

                {event.description && (
                  <p dir="auto">{event.description}</p>
                )}

                {event.comparisonContext && (
                  <p className="tl-context" dir="auto">
                    سياق المقارنة: {event.comparisonContext}
                  </p>
                )}

                {event.source?.title && (
                  <small className="tl-source">
                    المصدر: {event.source.title}
                  </small>
                )}
              </div>
            </li>
          ))}
        </ol>
      )}

      {data.undatedApprovedHistoryCount > 0 && (
        <p className="tl-note">
          ملاحظة: توجد {data.undatedApprovedHistoryCount} سجلات تاريخية معتمدة بدون تاريخ محدد؛
          تظهر في تبويب «التاريخ» دون إسناد تواريخ تقديرية إليها.
        </p>
      )}
    </div>
  )
}

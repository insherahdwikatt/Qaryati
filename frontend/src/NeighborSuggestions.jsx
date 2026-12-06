import { useEffect, useState } from 'react'
import { formatDistanceKm } from './analyticsLabels'
import './VillageEnhancements.css'

export default function NeighborSuggestions({ villageId, request, onOpenVillage }) {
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
        const result = await request(
          `/villages/${villageId}/neighbors/suggestions?limit=5&maxDistanceKm=25`,
          { signal: controller.signal }
        )
        if (active && !controller.signal.aborted) {
          setData(result)
        }
      } catch (err) {
        if (active && !controller.signal.aborted) {
          setError(err.message || 'تعذر حساب القرى القريبة جغرافياً.')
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

  return (
    <section className="ns-panel" dir="rtl" aria-labelledby="neighbor-suggestions-heading">
      <div className="ns-header">
        <div>
          <span className="eyebrow">توليد آلي بالحساب الجغرافي (قراءة فقط)</span>
          <h3 id="neighbor-suggestions-heading">قرى قريبة جغرافياً (اقتراحات تلقائية)</h3>
        </div>
      </div>

      {loading && <p className="tl-subtitle">جاري حساب المسافات الجغرافية...</p>}
      {!loading && error && <div className="error" role="alert">{error}</div>}

      {!loading && !error && data && !data.hasTargetCoordinates && (
        <p className="tl-subtitle">
          الإحداثيات الجغرافية غير متوفرة لهذه القرية؛ لا يمكن توليد اقتراحات قرب جغرافي حالياً.
        </p>
      )}

      {!loading && !error && data && data.hasTargetCoordinates && data.suggestions.length === 0 && (
        <p className="tl-subtitle">
          لا توجد قرى موثّقة الإحداثيات ضمن نطاق {data.maxDistanceKm} كم حالياً.
        </p>
      )}

      {!loading && !error && data && data.suggestions.length > 0 && (
        <div className="ns-grid">
          {data.suggestions.map(item => (
            <article className="ns-card" key={item.villageId}>
              <div className="ns-card-head">
                <div>
                  <strong>{item.nameAr}</strong>
                  {item.governorateNameAr && <small>{item.governorateNameAr}</small>}
                </div>
                <span className="ns-dist">{formatDistanceKm(item.distanceKm)}</span>
              </div>

              <div className="ns-card-foot">
                <span className={`ns-badge ${item.alreadyDocumentedNeighbor ? 'documented' : 'suggested'}`}>
                  {item.alreadyDocumentedNeighbor
                    ? 'موثّقة رسمياً كقرية مجاورة'
                    : 'اقتراح جغرافي تلقائي (غير موثّق بعد)'}
                </span>
                <button
                  type="button"
                  className="secondary ns-btn"
                  onClick={() => onOpenVillage(item.villageId)}
                >
                  عرض القرية
                </button>
              </div>
            </article>
          ))}
        </div>
      )}

      <p className="tl-note">
        تعتمد هذه الاقتراحات على حساب المسافة الجغرافية (Haversine) فقط، ولا تُنشئ أو تعدّل
        علاقات الجوار الموثّقة رسمياً تلقائياً.
      </p>
    </section>
  )
}

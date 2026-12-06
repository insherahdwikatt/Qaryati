
import { useEffect, useState } from 'react'
import './DataQuality.css'

const labels = {
  Geography: 'الموقع الجغرافي',
  Population: 'السكان',
  History: 'التاريخ',
  Heritage: 'التراث',
  Economy: 'الاقتصاد',
  Facilities: 'المرافق العامة',
}

export default function DataQualityDashboard({ request, onOpenVillage }) {
  const [data, setData] = useState(null)
  const [error, setError] = useState('')
  const [onlyIncomplete, setOnlyIncomplete] = useState(true)
  const [revision, setRevision] = useState(0)

  useEffect(() => {
    let active = true

    request('/admin/data-quality/report')
      .then(result => {
        if (active) setData(result)
      })
      .catch(err => {
        if (active) setError(err.message)
      })

    return () => {
      active = false
    }
  }, [request, revision])

  function reload() {
    setData(null)
    setError('')
    setRevision(value => value + 1)
  }

  if (error) {
    return (
      <section className="panel">
        <p className="error" role="alert">{error}</p>
        <button className="secondary" onClick={reload}>
          إعادة المحاولة
        </button>
      </section>
    )
  }

  if (!data) {
    return <p>جاري تحليل بيانات القرى...</p>
  }

  const villages = onlyIncomplete
    ? data.villages.filter(v => v.missingDimensions.length > 0)
    : data.villages

  return (
    <section className="panel dq-dashboard" dir="rtl">

      <div className="section-heading">
        <div>
          <h1>جودة وتغطية البيانات</h1>
          <p>تحليل آلي لتحديد أولويات استكمال بيانات القرى.</p>
        </div>

        <button className="secondary" onClick={reload}>
          تحديث التقرير
        </button>
      </div>

      <div className="dq-kpis">

        {[
          ['إجمالي القرى', data.totalVillages],
          ['متوسط التغطية', `${data.averageCoverage}%`],
          ['تغطية كاملة', data.fullyCoveredVillages],
          ['تحتاج استكمالاً', data.villagesNeedingAttention],
        ].map(([label, value]) => (
          <div className="dq-kpi" key={label}>
            <span>{label}</span>
            <strong>{value}</strong>
          </div>
        ))}

      </div>

      <h2>الأقسام التي تحتاج استكمالاً</h2>

      {data.categoryGaps.map(gap => (
        <div className="dq-gap" key={gap.category}>

          <div className="dq-gap-label">
            <strong>{labels[gap.category]}</strong>
            <span>
              {gap.missingVillages} / {data.totalVillages}
            </span>
          </div>

          <progress
            aria-label={labels[gap.category]}
            value={gap.missingVillages}
            max={Math.max(data.totalVillages, 1)}
          />

        </div>
      ))}

      <div className="section-heading">
        <h2>أولويات استكمال بيانات القرى</h2>

        <label>
          <input
            type="checkbox"
            checked={onlyIncomplete}
            onChange={e => setOnlyIncomplete(e.target.checked)}
          />
          القرى غير المكتملة فقط
        </label>
      </div>

      <div className="dq-table-wrapper">
        <table className="dq-table">

          <thead>
            <tr>
              <th>القرية</th>
              <th>التغطية</th>
              <th>الأقسام الناقصة</th>
              <th>التفاصيل</th>
            </tr>
          </thead>

          <tbody>

            {villages.map(village => (
              <tr key={village.villageId}>

                <td>{village.nameAr || village.nameEn}</td>

                <td>
                  <strong>{village.coveragePercentage}%</strong>
                </td>

                <td>
                  {village.missingDimensions.length
                    ? village.missingDimensions
                        .map(category => labels[category])
                        .join('، ')
                    : 'لا يوجد'}
                </td>

                <td>
                  <button
                    className="secondary"
                    onClick={() => onOpenVillage(village.villageId)}
                  >
                    عرض القرية
                  </button>
                </td>

              </tr>
            ))}

          </tbody>

        </table>

        {villages.length === 0 && (
          <p>لا توجد قرى مطابقة للفلتر الحالي.</p>
        )}

      </div>

      <p className="dq-note">
        يعتمد التقرير على الإحداثيات والسجلات المعتمدة فقط.
        انخفاض التغطية قد ينتج عن وجود معلومات قيد المراجعة،
        وليس بالضرورة عن غياب المعلومات.
      </p>

    </section>
  )
}

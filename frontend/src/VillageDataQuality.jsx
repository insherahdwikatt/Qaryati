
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

export default function VillageDataQuality({ villageId, request }) {
  const [data, setData] = useState(null)
  const [error, setError] = useState('')

  useEffect(() => {
    let active = true

    request(`/villages/${villageId}/data-quality`)
      .then(result => {
        if (active) setData(result)
      })
      .catch(err => {
        if (active) setError(err.message)
      })

    return () => {
      active = false
    }
  }, [villageId, request])

  if (error) {
    return <div className="error" role="alert">{error}</div>
  }

  if (!data) {
    return <p>جاري تحليل تغطية البيانات...</p>
  }

  return (
    <div className="dq-panel" dir="rtl">

      <h2>تغطية بيانات القرية</h2>

      <div className="dq-overview">

        <div
          className="dq-ring"
          style={{ '--coverage': `${data.coveragePercentage}%` }}
        >
          <div>
            <strong>{data.coveragePercentage}%</strong>
            <span>التغطية</span>
          </div>
        </div>

        <div>
          <h3>
            {data.coveredDimensions} من {data.totalDimensions} أقسام
          </h3>

          <p>
            تم تحليل توفر الإحداثيات والأدلة المعتمدة
            في الأقسام المختلفة للقرية.
          </p>
        </div>

      </div>

      <div className="dq-dimensions">

        {data.dimensions.map(dimension => (
          <div
            key={dimension.category}
            className={`dq-dimension ${
              dimension.covered ? 'dq-covered' : 'dq-missing'
            }`}
          >
            <strong>
              {dimension.covered ? '✓' : '○'}{' '}
              {labels[dimension.category]}
            </strong>

            <small>
              {dimension.approvedRecordCount === null
                ? dimension.covered
                  ? 'الإحداثيات متوفرة'
                  : 'الإحداثيات غير متوفرة'
                : dimension.covered
                  ? `${dimension.approvedRecordCount} سجل معتمد`
                  : 'لا توجد سجلات معتمدة'}
            </small>
          </div>
        ))}

      </div>

      <p className="dq-note">
        تقيس هذه النسبة تغطية البيانات المتاحة والمعتمدة،
        ولا تمثل ضماناً لصحة المعلومات أو اكتمالها بشكل مطلق.
      </p>

    </div>
  )
}

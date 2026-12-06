import { useEffect, useMemo, useState } from 'react'
import {
  COVERAGE_LABELS_AR,
  formatCategoryAr,
  formatDistanceKm,
} from './analyticsLabels'
import { loadPages } from './villageCard'
import './VillageComparison.css'

const DENSITY_STATUS_AR = {
  INDICATIVE_UNVERIFIED_ALIGNMENT: 'نسبة تقريبية (تطابق الحدود والفترة الزمنية غير متحقق)',
  MISSING_LAND_AREA: 'المساحة غير متوفرة',
  MISSING_POPULATION: 'لا توجد بيانات سكانية معتمدة',
  COMPETING_POPULATION_CLAIMS: 'ادعاءات سكانية متنافسة (غير قابل لحساب قيمة وحيدة)',
}

const GROWTH_STATUS_AR = {
  AVAILABLE: 'متاح',
  INSUFFICIENT_HISTORY: 'يتطلب سنتين مرجعيتين معتمدتين على الأقل',
  INCOMPARABLE_CONTEXTS: 'سياقات المقارنة مختلفة ولا يمكن دمجها مباشرة',
  COMPETING_CLAIMS: 'توجد ادعاءات متنافسة تمنع حساب معدل نمو واحد',
  ZERO_BASELINE: 'قيمة الأساس تساوي صفراً',
}

export default function VillageComparison({
  request,
  governorates,
  initialIds = [],
  onOpenVillage,
}) {
  const [catalog, setCatalog] = useState([])
  const [catalogLoading, setCatalogLoading] = useState(true)
  const [catalogError, setCatalogError] = useState('')
  const [filterText, setFilterText] = useState('')

  const [selectedIds, setSelectedIds] = useState(() =>
    Array.from(new Set(initialIds.map(Number).filter(n => Number.isInteger(n) && n > 0))).slice(0, 4)
  )

  const [comparisonState, setComparisonState] = useState(null)
  const [loadingKey, setLoadingKey] = useState('')
  const [errorState, setErrorState] = useState(null)

  const idsKey = selectedIds.length >= 2 && selectedIds.length <= 4
    ? selectedIds.join(',')
    : ''
  const comparison = idsKey && comparisonState?.key === idsKey ? comparisonState.data : null
  const error = idsKey && errorState?.key === idsKey ? errorState.message : ''
  const loading = Boolean(idsKey) && loadingKey === idsKey && !comparison && !error

  useEffect(() => {
    const controller = new AbortController()
    let active = true

    async function loadCatalog() {
      setCatalogLoading(true)
      setCatalogError('')
      try {
        const rows = await loadPages(
          request,
          '/villages',
          { sort: 'nameAr', direction: 'asc' },
          { signal: controller.signal }
        )
        if (active && !controller.signal.aborted) {
          setCatalog(rows)
        }
      } catch (err) {
        if (active && !controller.signal.aborted) {
          setCatalogError(err.message || 'تعذر تحميل قائمة القرى.')
        }
      } finally {
        if (active && !controller.signal.aborted) {
          setCatalogLoading(false)
        }
      }
    }

    loadCatalog()
    return () => {
      active = false
      controller.abort()
    }
  }, [request])

  useEffect(() => {
    if (!idsKey) {
      return
    }

    const controller = new AbortController()
    let active = true

    async function loadComparison() {
      setLoadingKey(idsKey)
      try {
        const result = await request(
          `/villages/compare?ids=${idsKey}`,
          { signal: controller.signal }
        )
        if (active && !controller.signal.aborted) {
          setErrorState(null)
          setComparisonState({ key: idsKey, data: result })
        }
      } catch (err) {
        if (active && !controller.signal.aborted) {
          setComparisonState(null)
          setErrorState({
            key: idsKey,
            message: err.message || 'تعذر تنفيذ المقارنة.',
          })
        }
      } finally {
        if (active && !controller.signal.aborted) {
          setLoadingKey('')
        }
      }
    }

    loadComparison()
    return () => {
      active = false
      controller.abort()
    }
  }, [idsKey, request])

  const governorateMap = useMemo(
    () => new Map(governorates.map(g => [g.id, g.nameAr])),
    [governorates]
  )

  const filteredCatalog = useMemo(() => {
    const q = filterText.trim().toLowerCase()
    if (!q) return catalog
    return catalog.filter(v =>
      (v.nameAr && v.nameAr.toLowerCase().includes(q)) ||
      (v.nameEn && v.nameEn.toLowerCase().includes(q)) ||
      (governorateMap.get(v.governorateId) || '').toLowerCase().includes(q)
    )
  }, [catalog, filterText, governorateMap])

  const selectedVillages = useMemo(() => {
    const byId = new Map(catalog.map(v => [v.id, v]))
    return selectedIds.map(id => byId.get(id) || { id, nameAr: `قرية #${id}` })
  }, [catalog, selectedIds])

  function toggleVillage(id) {
    setSelectedIds(prev => {
      if (prev.includes(id)) {
        return prev.filter(item => item !== id)
      }
      if (prev.length >= 4) {
        return prev
      }
      return [...prev, id]
    })
  }

  return (
    <section className="panel cmp-view" dir="rtl" aria-labelledby="compare-heading">
      <div className="section-heading">
        <div>
          <span className="eyebrow">تحليل ومقارنة القرى</span>
          <h1 id="compare-heading">مقارنة القرى الذكية</h1>
          <p className="cmp-subtitle">
            اختر ما بين قريتين إلى أربع قرى لمقارنة خصائصها الجغرافية، الأدلة السكانية المعتمدة،
            التراث، الاقتصاد، المرافق، وتغطية البيانات.
          </p>
        </div>

        {selectedIds.length > 0 && (
          <button
            type="button"
            className="secondary"
            onClick={() => setSelectedIds([])}
          >
            مسح الاختيار
          </button>
        )}
      </div>

      {/* Selected chips */}
      <div className="cmp-selected-bar" aria-live="polite">
        <strong>القرى المختارة ({selectedIds.length} / 4):</strong>
        {selectedVillages.length === 0 ? (
          <span className="cmp-muted">اختر قريتين على الأقل لبدء المقارنة.</span>
        ) : (
          <div className="cmp-chips">
            {selectedVillages.map(v => (
              <span className="cmp-selected-chip" key={v.id}>
                {v.nameAr}
                <button
                  type="button"
                  aria-label={`إزالة ${v.nameAr}`}
                  onClick={() => toggleVillage(v.id)}
                >
                  ✕
                </button>
              </span>
            ))}
          </div>
        )}
      </div>

      {/* Picker */}
      <div className="cmp-picker">
        <input
          type="search"
          value={filterText}
          onChange={e => setFilterText(e.target.value)}
          placeholder="ابحث بالاسم العربي أو الإنجليزي أو المحافظة لاختيار القرى..."
          aria-label="تصفية القرى للمقارنة"
        />

        {catalogLoading ? (
          <p className="cmp-muted">جاري تحميل قائمة القرى...</p>
        ) : catalogError ? (
          <div className="error" role="alert">{catalogError}</div>
        ) : (
          <div className="cmp-catalog" role="group" aria-label="قائمة القرى المتاحة للمقارنة">
            {filteredCatalog.map(v => {
              const checked = selectedIds.includes(v.id)
              const disabled = !checked && selectedIds.length >= 4
              return (
                <button
                  type="button"
                  key={v.id}
                  disabled={disabled}
                  className={`cmp-pick-btn ${checked ? 'selected' : ''}`}
                  onClick={() => toggleVillage(v.id)}
                >
                  <span>{checked ? '✓ ' : '+ '}{v.nameAr}</span>
                  <small>{governorateMap.get(v.governorateId) || 'غير محددة'}</small>
                </button>
              )
            })}
            {filteredCatalog.length === 0 && (
              <p className="cmp-muted">لا توجد قرى مطابقة للبحث.</p>
            )}
          </div>
        )}
      </div>

      {selectedIds.length === 1 && (
        <div className="cmp-notice">
          اختر قرية واحدة أخرى على الأقل لعرض المقارنة التفصيلية.
        </div>
      )}

      {loading && (
        <p className="cmp-loading">جاري إعداد جدول المقارنة والمؤشرات المشتقة...</p>
      )}

      {error && (
        <div className="error" role="alert">{error}</div>
      )}

      {!loading && comparison && (
        <div className="cmp-results">
          <h2>جدول المقارنة الشامل</h2>

          <div className="cmp-table-wrap">
            <table className="cmp-table">
              <thead>
                <tr>
                  <th>البُعد / المؤشر</th>
                  {comparison.villages.map(v => (
                    <th key={v.villageId}>
                      <div className="cmp-col-head">
                        <strong>{v.nameAr}</strong>
                        {v.nameEn && <small>{v.nameEn}</small>}
                        <button
                          type="button"
                          className="cmp-open-link"
                          onClick={() => onOpenVillage(v.villageId)}
                        >
                          عرض القرية ←
                        </button>
                      </div>
                    </th>
                  ))}
                </tr>
              </thead>

              <tbody>
                <tr>
                  <th>المحافظة</th>
                  {comparison.villages.map(v => (
                    <td key={v.villageId}>{v.governorateNameAr || 'غير محددة'}</td>
                  ))}
                </tr>

                <tr>
                  <th>الإحداثيات الجغرافية</th>
                  {comparison.villages.map(v => (
                    <td key={v.villageId} dir="ltr" className="cmp-ltr-cell">
                      {v.geography.hasCoordinates
                        ? `${v.geography.latitude}, ${v.geography.longitude}`
                        : 'غير متوفرة'}
                    </td>
                  ))}
                </tr>

                <tr>
                  <th>الارتفاع عن سطح البحر</th>
                  {comparison.villages.map(v => (
                    <td key={v.villageId}>
                      {v.geography.elevationM != null ? `${v.geography.elevationM} م` : 'غير متوفر'}
                    </td>
                  ))}
                </tr>

                <tr>
                  <th>مساحة الأراضي</th>
                  {comparison.villages.map(v => (
                    <td key={v.villageId}>
                      {v.geography.landAreaKm2 != null ? `${v.geography.landAreaKm2} كم²` : 'غير متوفرة'}
                    </td>
                  ))}
                </tr>

                <tr>
                  <th>الأدلة السكانية المعتمدة</th>
                  {comparison.villages.map(v => {
                    const pop = v.population
                    return (
                      <td key={v.villageId}>
                        {pop.latestStatus === 'MISSING' && (
                          <span className="cmp-muted">لا توجد بيانات سكانية معتمدة</span>
                        )}
                        {pop.latestStatus === 'SINGLE_CLAIM' && (
                          <div>
                            <strong>{pop.latestUnambiguousValue.toLocaleString()} نسمة</strong>
                            <div className="cmp-small-meta">
                              السنة المرجعية: {pop.latestReferenceYear} ({pop.effectiveApprovedClaimCount} سجل فعّال)
                            </div>
                          </div>
                        )}
                        {pop.latestStatus === 'COMPETING_CLAIMS' && (
                          <div className="cmp-conflict-box">
                            <span className="cmp-conflict-badge">ادعاءات مصادر متنافسة</span>
                            <strong>
                              {pop.latestMinValue.toLocaleString()} – {pop.latestMaxValue.toLocaleString()} نسمة ({pop.latestReferenceYear})
                            </strong>
                            <small>لم يُختر رقم وحيد احتراماً لتعدد المصادر المعتمدة.</small>
                          </div>
                        )}
                        {pop.effectiveClaims.length > 0 && (
                          <ul className="cmp-claim-list">
                            {pop.effectiveClaims.map(c => (
                              <li key={c.recordId}>
                                <strong>{c.referenceYear}:</strong> {c.populationValue.toLocaleString()} نسمة
                                <small> — {c.sourceTitle}</small>
                                {c.comparisonContext && (
                                  <small className="cmp-context" dir="auto"> ({c.comparisonContext})</small>
                                )}
                              </li>
                            ))}
                          </ul>
                        )}
                      </td>
                    )
                  })}
                </tr>

                <tr>
                  <th>التغطية التاريخية</th>
                  {comparison.villages.map(v => (
                    <td key={v.villageId}>
                      {v.history.approvedRecordCount === 0 ? (
                        <span className="cmp-muted">لا توجد سجلات معتمدة</span>
                      ) : (
                        <div>
                          <strong>{v.history.approvedRecordCount} سجل معتمد</strong>
                          {v.history.earliestEventYear != null && (
                            <div className="cmp-small-meta">
                              النطاق الزمني المؤرخ: {v.history.earliestEventYear}
                              {v.history.latestEventYear !== v.history.earliestEventYear
                                ? ` – ${v.history.latestEventYear}`
                                : ''}
                            </div>
                          )}
                          {v.history.categories.length > 0 && (
                            <div className="cmp-tags">
                              {v.history.categories.map(c => (
                                <span className="cmp-tag" key={c}>{formatCategoryAr(c)}</span>
                              ))}
                            </div>
                          )}
                        </div>
                      )}
                    </td>
                  ))}
                </tr>

                <tr>
                  <th>السجلات التراثية</th>
                  {comparison.villages.map(v => (
                    <td key={v.villageId}>
                      {v.heritage.approvedRecordCount === 0 ? (
                        <span className="cmp-muted">لا توجد سجلات معتمدة</span>
                      ) : (
                        <div>
                          <strong>{v.heritage.approvedRecordCount} معلم/سجل معتمد</strong>
                          {v.heritage.categories.length > 0 && (
                            <div className="cmp-tags">
                              {v.heritage.categories.map(c => (
                                <span className="cmp-tag" key={c}>{formatCategoryAr(c)}</span>
                              ))}
                            </div>
                          )}
                          {v.heritage.highlights.length > 0 && (
                            <small className="cmp-highlights">
                              {v.heritage.highlights.join(' • ')}
                            </small>
                          )}
                        </div>
                      )}
                    </td>
                  ))}
                </tr>

                <tr>
                  <th>الأنشطة الاقتصادية والزراعية</th>
                  {comparison.villages.map(v => (
                    <td key={v.villageId}>
                      {v.economy.approvedRecordCount === 0 ? (
                        <span className="cmp-muted">لا توجد سجلات معتمدة</span>
                      ) : (
                        <div>
                          <strong>{v.economy.approvedRecordCount} نشاط معتمد</strong>
                          {v.economy.categories.length > 0 && (
                            <div className="cmp-tags">
                              {v.economy.categories.map(c => (
                                <span className="cmp-tag" key={c}>{formatCategoryAr(c)}</span>
                              ))}
                            </div>
                          )}
                          {v.economy.highlights.length > 0 && (
                            <small className="cmp-highlights">
                              {v.economy.highlights.join(' • ')}
                            </small>
                          )}
                        </div>
                      )}
                    </td>
                  ))}
                </tr>

                <tr>
                  <th>المرافق العامة</th>
                  {comparison.villages.map(v => (
                    <td key={v.villageId}>
                      {v.facilities.approvedRecordCount === 0 ? (
                        <span className="cmp-muted">لا توجد سجلات معتمدة</span>
                      ) : (
                        <div>
                          <strong>{v.facilities.approvedRecordCount} مرفق معتمد</strong>
                          {v.facilities.categories.length > 0 && (
                            <div className="cmp-tags">
                              {v.facilities.categories.map(c => (
                                <span className="cmp-tag" key={c}>{formatCategoryAr(c)}</span>
                              ))}
                            </div>
                          )}
                          {v.facilities.highlights.length > 0 && (
                            <small className="cmp-highlights">
                              {v.facilities.highlights.join(' • ')}
                            </small>
                          )}
                        </div>
                      )}
                    </td>
                  ))}
                </tr>

                <tr>
                  <th>نسبة تغطية البيانات</th>
                  {comparison.villages.map(v => (
                    <td key={v.villageId}>
                      <strong className="cmp-cov-pct">{v.dataCoverage.coveragePercentage}%</strong>
                      <div className="cmp-small-meta">
                        ({v.dataCoverage.coveredDimensions} من {v.dataCoverage.totalDimensions} أقسام)
                      </div>
                    </td>
                  ))}
                </tr>
              </tbody>
            </table>
          </div>

          {/* Derived Insights */}
          <h2>المؤشرات والتحليلات المشتقة</h2>

          <div className="cmp-insights-grid">
            <article className="cmp-insight-card">
              <h3>المسافات الجغرافية بين القرى</h3>
              <ul>
                {comparison.insights.pairwiseDistances.map(pair => (
                  <li key={`${pair.fromVillageId}-${pair.toVillageId}`}>
                    <span>{pair.fromNameAr} ↔ {pair.toNameAr}</span>
                    <strong>
                      {pair.comparable
                        ? formatDistanceKm(pair.distanceKm)
                        : 'غير قابلة للحساب (إحداثيات مفقودة)'}
                    </strong>
                  </li>
                ))}
              </ul>
            </article>

            <article className="cmp-insight-card">
              <h3>الكثافة السكانية التقريبية (نسمة / كم²)</h3>
              <ul>
                {comparison.insights.populationDensities.map(item => (
                  <li key={item.villageId}>
                    <span>{item.nameAr}</span>
                    {item.densityPerKm2 != null ? (
                      <>
                        <strong>
                          {item.densityPerKm2.toLocaleString()} نسمة/كم² ({item.referenceYear})
                        </strong>
                        {!item.boundaryAndPeriodVerified && (
                          <small className="cmp-caveat-note">
                            نسبة تقريبية — تطابق حدود المساحة والفترة الزمنية مع السجل السكاني غير متحقق
                          </small>
                        )}
                      </>
                    ) : (
                      <strong>{DENSITY_STATUS_AR[item.status] || item.status}</strong>
                    )}
                  </li>
                ))}
              </ul>
              <p className="cmp-small-meta">
                تنبيه منهجي: مساحة الأراضي الموثقة لا تحمل سنة مرجعية أو تعريف حدود جغرافية محدد،
                لذا لا تُعد الكثافة المحسوبة متحققة التطابق مع حدود أو سنة التعداد السكاني.
              </p>
            </article>

            <article className="cmp-insight-card">
              <h3>النمو السكاني ضمن نفس السياق</h3>
              <ul>
                {comparison.insights.populationGrowths.map(item => (
                  <li key={item.villageId}>
                    <span>{item.nameAr}</span>
                    <strong>
                      {item.comparable
                        ? `${item.percentageChange > 0 ? '+' : ''}${item.percentageChange}% (${item.earliestYear} ← ${item.latestYear})`
                        : GROWTH_STATUS_AR[item.status] || item.status}
                    </strong>
                  </li>
                ))}
              </ul>
            </article>

            <article className="cmp-insight-card">
              <h3>الخصائص المشتركة وفروق التغطية</h3>
              <p className="cmp-small-meta">
                نفس المحافظة: <strong>{comparison.insights.sameGovernorate ? 'نعم' : 'لا'}</strong>
              </p>
              <p className="cmp-small-meta">
                تباين تغطية البيانات: <strong>{comparison.insights.coverageComparison.coverageSpreadPercentage}%</strong>{' '}
                (من {comparison.insights.coverageComparison.lowestCoveragePercentage}% إلى{' '}
                {comparison.insights.coverageComparison.highestCoveragePercentage}%)
              </p>
              <p className="cmp-small-meta">
                الأنشطة الاقتصادية المشتركة:{' '}
                <strong>
                  {comparison.insights.sharedCharacteristics.economicCategories.length > 0
                    ? comparison.insights.sharedCharacteristics.economicCategories.map(formatCategoryAr).join('، ')
                    : 'لا توجد فئات مشتركة بين جميع القرى المختارة'}
                </strong>
              </p>
              <p className="cmp-small-meta">
                أقسام مغطاة في جميع القرى:{' '}
                <strong>
                  {comparison.insights.coverageComparison.dimensionsCoveredByAll.length > 0
                    ? comparison.insights.coverageComparison.dimensionsCoveredByAll
                        .map(d => COVERAGE_LABELS_AR[d] || d)
                        .join('، ')
                    : 'لا يوجد'}
                </strong>
              </p>
            </article>
          </div>

          <p className="cmp-disclaimer">
            تعتمد هذه المقارنة على البيانات والسجلات المعتمدة فقط. عند وجود عدة ادعاءات سكانية متنافسة
            أو سياقات مقارنة مختلفة، تُعرض جميعها بشفافية دون اختيار قيمة وحيدة تلقائياً.
          </p>
        </div>
      )}
    </section>
  )
}

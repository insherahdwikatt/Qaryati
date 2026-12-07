import VillageDataQuality from './VillageDataQuality'
import DataQualityDashboard from './DataQualityDashboard'
import VillageRecommendations from './VillageRecommendations'
import VillageComparison from './VillageComparison'
import VillageTimeline from './VillageTimeline'
import NeighborSuggestions from './NeighborSuggestions'
import { useEffect, useState } from 'react'
import './App.css'
import VillagePrintCard from './VillagePrintCard'
import { loadVillageCard } from './villageCard'
import VillageAtlas from './map/VillageAtlas'
import VillageImage from './map/VillageImage'

const API = import.meta.env.VITE_API_URL ?? 'http://localhost:8080/api/v1'

const tabs = [
  ['overview', 'نظرة عامة'],
  ['population-records', 'السكان'],
  ['history-entries', 'التاريخ'],
  ['timeline', 'الخط الزمني'],
  ['heritage-items', 'التراث'],
  ['economic-activities', 'الاقتصاد'],
  ['facilities', 'المرافق'],
  ['names', 'الأسماء البديلة'],
  ['neighbors', 'القرى المجاورة'],
]

const reviewModules = [
  'population-records',
  'history-entries',
  'heritage-items',
  'economic-activities',
  'facilities',
]

const statusLabels = {
  APPROVED: 'معتمد',
  PENDING: 'قيد المراجعة',
  REJECTED: 'مرفوض',
  LEGACY_UNREVIEWED: 'غير مراجع',
}

const roleLabels = {
  ADMINISTRATOR: 'مدير النظام',
  CONTRIBUTOR: 'مساهم',
  VERIFIER: 'مراجع',
}

const emptyVillage = {
  nameAr: '',
  nameEn: '',
  governorateId: '',
  locationDescription: '',
  nameOrigin: '',
  localAffiliation: '',
  latitude: '',
  longitude: '',
  elevationM: '',
  landAreaKm2: '',
}

async function request(path, options = {}) {
  const response = await fetch(`${API}${path}`, {
    credentials: 'include',
    ...options,
  })

  if (!response.ok) {
    const error = await response.json().catch(() => ({}))

    const details = error.errors
      ?.map(e => `${e.field}: ${e.message}`)
      .join(' - ')

    const message = new Error(
      details || error.detail || `HTTP ${response.status}`
    )

    message.status = response.status
    throw message
  }

  if (response.status === 204) return null

  return response.json()
}

async function secureRequest(path, method, body, form = false) {
  const csrf = await request('/auth/csrf')

  const headers = {
    [csrf.headerName]: csrf.token,
  }

  if (body) {
    headers['Content-Type'] = form
      ? 'application/x-www-form-urlencoded'
      : 'application/json'
  }

  return request(path, {
    method,
    headers,
    body: body
      ? form
        ? new URLSearchParams(body)
        : JSON.stringify(body)
      : undefined,
  })
}

function getRows(data) {
  return Array.isArray(data) ? data : data?.content || []
}

function App() {
  const [villages, setVillages] = useState([])
  const [governorates, setGovernorates] = useState([])
  const [summary, setSummary] = useState([])

  const [search, setSearch] = useState('')
  const [governorate, setGovernorate] = useState('')

  const [page, setPage] = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [total, setTotal] = useState(0)

  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [refresh, setRefresh] = useState(0)

  const [view, setView] = useState('home')
  const [selected, setSelected] = useState(null)
  const [tab, setTab] = useState('overview')

  const [records, setRecords] = useState([])
  const [recordLoading, setRecordLoading] = useState(false)
  const [recordError, setRecordError] = useState('')
  const [recordPage, setRecordPage] = useState(0)
  const [recordPages, setRecordPages] = useState(0)
  const [pendingOnly, setPendingOnly] = useState(false)
  const [reviewBusy, setReviewBusy] = useState(false)

  const [user, setUser] = useState(null)
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [showPassword, setShowPassword] = useState(false)

  const [authError, setAuthError] = useState('')
  const [authNotice, setAuthNotice] = useState('')
  const [busy, setBusy] = useState(false)

  const [editing, setEditing] = useState(null)
  const [form, setForm] = useState(emptyVillage)
  const [adminError, setAdminError] = useState('')
  const [notice, setNotice] = useState('')
  const [printCard, setPrintCard] = useState(null)
  const [printLoading, setPrintLoading] = useState(false)
  const [printError, setPrintError] = useState('')
  const [compareSeedIds, setCompareSeedIds] = useState([])

  const isAdmin = user?.roles?.includes('ADMINISTRATOR')
  const isVerifier = user?.roles?.includes('VERIFIER')

  const canReview =
    isAdmin ||
    (isVerifier && tab === 'population-records')

  useEffect(() => {
    request('/auth/me')
      .then(setUser)
      .catch(() => setUser(null))
  }, [])

  useEffect(() => {
    request('/governorates')
      .then(setGovernorates)
      .catch(() => {})

    request('/population-summaries/governorates')
      .then(setSummary)
      .catch(() => {})
  }, [refresh])

  useEffect(() => {
    const controller = new AbortController()

    const timer = setTimeout(async () => {
      setLoading(true)
      setError('')

      try {
        const params = new URLSearchParams({
          page: String(page),
          size: '12',
          sort: 'nameAr',
          direction: 'asc',
        })

        if (search.trim()) {
          params.set('q', search.trim())
        }

        if (governorate) {
          params.set('governorateId', governorate)
        }

        const endpoint = search.trim() || governorate
          ? '/villages/search'
          : '/villages'

        const data = await request(
          `${endpoint}?${params}`,
          { signal: controller.signal }
        )

        if (controller.signal.aborted) return

        setVillages(data.content || [])
        setTotalPages(data.totalPages || 0)
        setTotal(data.totalElements || 0)

      } catch (err) {
        if (!controller.signal.aborted) {
          setError('تعذر تحميل القرى: ' + err.message)
        }
      } finally {
        if (!controller.signal.aborted) {
          setLoading(false)
        }
      }
    }, 300)

    return () => {
      clearTimeout(timer)
      controller.abort()
    }
  }, [search, governorate, page, refresh])

  useEffect(() => {
    if (!selected || tab === 'overview' || tab === 'timeline' || view !== 'details') {
      return
    }

    const controller = new AbortController()

    async function loadRecords() {
      setRecordLoading(true)
      setRecordError('')
      setRecords([])

      try {
        const params = new URLSearchParams({
          page: String(recordPage),
          size: '20',
        })

        if (
          pendingOnly &&
          canReview &&
          reviewModules.includes(tab)
        ) {
          params.set(
            tab === 'population-records'
              ? 'status'
              : 'verificationStatus',
            'PENDING'
          )
        }

        const query = ['names', 'neighbors'].includes(tab)
          ? ''
          : `?${params}`

        const data = await request(
          `/villages/${selected.id}/${tab}${query}`,
          { signal: controller.signal }
        )

        if (controller.signal.aborted) return

        setRecords(getRows(data))
        setRecordPages(data.totalPages || 0)

      } catch (err) {
        if (!controller.signal.aborted) {
          setRecordError(err.message)
        }
      } finally {
        if (!controller.signal.aborted) {
          setRecordLoading(false)
        }
      }
    }

    loadRecords()

    return () => controller.abort()

  }, [
    selected, tab, view, user,
    recordPage, pendingOnly, refresh, canReview,
  ])

  function governorateName(id) {
    return governorates.find(g => g.id === id)?.nameAr
      || 'غير محددة'
  }

  function navigate(destination) {
    setView(destination)

    window.scrollTo({
      top: 0,
      behavior: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'instant' : 'smooth',
    })
  }

  function openAuth(destination) {
    setAuthError('')
    setAuthNotice('')
    setPassword('')
    setConfirmPassword('')
    setShowPassword(false)

    navigate(destination)
  }

  function openCompare(ids = []) {
    setCompareSeedIds(ids)
    navigate('compare')
  }

  async function openVillage(id) {
    setError('')
    setPrintError('')
    setPrintCard(null)

    try {
      const data = await request(`/villages/${id}`)

      setSelected(data)
      setTab('overview')
      setRecordPage(0)
      setPendingOnly(false)

      navigate('details')

    } catch (err) {
      setError(err.message)
    }
  }

  async function openPrintCard() {
    setPrintLoading(true)
    setPrintError('')
    try {
      setPrintCard(await loadVillageCard(request, selected.id, governorates))
    } catch {
      setPrintError('تعذر تجهيز البطاقة. يرجى إعادة المحاولة؛ لم تُصدر بطاقة ببيانات جزئية.')
    } finally {
      setPrintLoading(false)
    }
  }

  async function login(event) {
    event.preventDefault()

    setBusy(true)
    setAuthError('')
    setAuthNotice('')

    try {
      const profile = await secureRequest(
        '/auth/login',
        'POST',
        { username, password },
        true
      )

      setUser(profile)
      setPassword('')
      setConfirmPassword('')
      setRefresh(value => value + 1)

      navigate('home')

    } catch (err) {
      setAuthError(
        err.status === 401
          ? 'اسم المستخدم أو كلمة المرور غير صحيحة.'
          : err.message
      )
    } finally {
      setBusy(false)
    }
  }

  async function register(event) {
    event.preventDefault()

    setAuthError('')
    setAuthNotice('')

    if (!/^[a-zA-Z0-9_.-]{3,50}$/.test(username)) {
      setAuthError(
        'اسم المستخدم يجب أن يكون من 3 إلى 50 حرفاً إنجليزياً أو رقماً.'
      )
      return
    }

    if (password.length < 8) {
      setAuthError('كلمة المرور يجب ألا تقل عن 8 أحرف.')
      return
    }

    if (new TextEncoder().encode(password).length > 72) {
      setAuthError('كلمة المرور طويلة جداً.')
      return
    }

    if (password !== confirmPassword) {
      setAuthError('كلمتا المرور غير متطابقتين.')
      return
    }

    setBusy(true)

    try {
      await secureRequest(
        '/auth/register',
        'POST',
        { username, password }
      )

      setPassword('')
      setConfirmPassword('')
      setShowPassword(false)

      setAuthNotice(
        'تم إنشاء حسابك بنجاح! يمكنك تسجيل الدخول الآن.'
      )

      navigate('login')

    } catch (err) {
      setAuthError(
        err.status === 409
          ? 'اسم المستخدم مستخدم بالفعل أو يوجد تعارض في البيانات.'
          : err.message
      )

    } finally {
      setBusy(false)
    }
  }

  async function logout() {
    try {
      await secureRequest('/auth/logout', 'POST')

      setUser(null)
      setSelected(null)
      setRecords([])
      setPendingOnly(false)
      setPassword('')
      setRefresh(value => value + 1)

      navigate('home')

    } catch (err) {
      setError(err.message)
    }
  }

  async function reviewRecord(record, decision) {
    if (!canReview || record.version == null) return

    let reason = null

    if (decision === 'REJECT') {
      reason = window.prompt('أدخلي سبب رفض البيانات:')

      if (!reason || !reason.trim()) return

      reason = reason.trim()

    } else {
      const confirmed = window.confirm(
        'هل تحققت من المعلومات ومصدرها وتريد اعتمادها؟'
      )

      if (!confirmed) return
    }

    setReviewBusy(true)

    try {
      await secureRequest(
        `/villages/${selected.id}/${tab}/${record.id}/review`,
        'POST',
        {
          expectedVersion: record.version,
          decision,
          reason,
        }
      )

      setRecordPage(0)
      setRefresh(value => value + 1)

      window.alert(
        decision === 'APPROVE'
          ? 'تم اعتماد البيانات بنجاح.'
          : 'تم رفض البيانات بنجاح.'
      )

    } catch (err) {
      window.alert(
        'تعذرت مراجعة البيانات: ' + err.message
      )

      setRefresh(value => value + 1)

    } finally {
      setReviewBusy(false)
    }
  }

  function openAdmin(village = null) {
    if (!isAdmin) return

    setEditing(village?.id || null)
    setAdminError('')
    setNotice('')

    setForm(Object.fromEntries(
      Object.keys(emptyVillage).map(key => [
        key,
        village?.[key] ?? '',
      ])
    ))

    navigate('admin')
  }

  async function saveVillage(event) {
    event.preventDefault()

    if (!isAdmin) return

    setBusy(true)
    setAdminError('')
    setNotice('')

    const numeric = [
      'governorateId',
      'latitude',
      'longitude',
      'elevationM',
      'landAreaKm2',
    ]

    const payload = Object.fromEntries(
      Object.entries(form).map(([key, value]) => [
        key,
        value === '' ? null
          : numeric.includes(key)
            ? Number(value)
            : String(value).trim(),
      ])
    )

    try {
      const result = await secureRequest(
        editing ? `/villages/${editing}` : '/villages',
        editing ? 'PUT' : 'POST',
        payload
      )

      setNotice('تم حفظ بيانات القرية بنجاح.')
      setRefresh(value => value + 1)
      setEditing(result.id)
      setSelected(result)

    } catch (err) {
      setAdminError(err.message)

    } finally {
      setBusy(false)
    }
  }

  function changeField(key, value) {
    setForm(previous => ({
      ...previous,
      [key]: value,
    }))
  }

  function changeTab(key) {
    setTab(key)
    setRecords([])
    setRecordPage(0)
    setPendingOnly(false)
  }

  const fields = [
    ['nameAr', 'الاسم بالعربية', 'text'],
    ['nameEn', 'الاسم بالإنجليزية', 'text'],
    ['nameOrigin', 'أصل التسمية', 'text'],
    ['localAffiliation', 'التبعية المحلية', 'text'],
    ['latitude', 'خط العرض', 'number'],
    ['longitude', 'خط الطول', 'number'],
    ['elevationM', 'الارتفاع بالمتر', 'number'],
    ['landAreaKm2', 'المساحة كم²', 'number'],
  ]

  return (
    <div className="app" dir="rtl">

      {/* NAVIGATION */}

      <nav className="navbar">

        <button className="brand"
          onClick={() => navigate('home')}>
          <span className="brand-icon">🌿</span>
          <span>قريتي <small>Qaryati</small></span>
        </button>

        <div className="nav-links">

          <button onClick={() => navigate('home')}>
            الرئيسية
          </button>

          <button onClick={() => navigate('villages')}>
            القرى
          </button>

          <button onClick={() => openCompare([])}>
            مقارنة القرى
          </button>

          <button onClick={() => navigate('about')}>
            عن المشروع
          </button>

          {isAdmin && (
            <button onClick={() => openAdmin()}>
              إدارة القرى
            </button>
          )}
          {isAdmin && (
  <button onClick={() => navigate('data-quality')}>
    جودة البيانات
  </button>
)}

          {user ? (
            <>
              <button className="user-profile"
                onClick={() => navigate('profile')}>
                👤 {user.username}
              </button>

              <button className="nav-login"
                onClick={logout}>
                خروج
              </button>
            </>
          ) : (
            <>
              <button onClick={() => openAuth('login')}>
                تسجيل الدخول
              </button>

              <button className="nav-login"
                onClick={() => openAuth('register')}>
                إنشاء حساب
              </button>
            </>
          )}

        </div>
      </nav>

      {/* HOME */}

      {view === 'home' && (
        <>
          <section className="hero">

            <div className="hero-decoration">🌿</div>

            <span className="eyebrow">
              فلسطين • أرض وذاكرة
            </span>

            <h1>لكل قرية حكاية</h1>

            <p>
              استكشف القرى الفلسطينية وتعرّف على
              تاريخها وتراثها وسكانها وهويتها الجغرافية.
            </p>

            <button className="primary light"
              onClick={() => navigate('villages')}>
              استكشف القرى ←
            </button>

          </section>

          <section className="stats">

            <div>
              <strong>
                {summary.length
                  ? summary.reduce(
                      (n, g) => n + g.villageCount, 0
                    )
                  : '—'}
              </strong>
              <span>قرى ضمن المحافظات</span>
            </div>

            <div>
              <strong>{governorates.length}</strong>
              <span>محافظة</span>
            </div>

            <div>
              <strong>
                {summary.reduce(
                  (n, g) =>
                    n + (g.villagesWithApprovedPopulation || 0),
                  0
                )}
              </strong>
              <span>قرى ببيانات سكانية معتمدة</span>
            </div>

          </section>
        </>
      )}

      <main className="container">
{view === 'data-quality' && isAdmin && (
  <DataQualityDashboard
    key={refresh}
    request={request}
    onOpenVillage={openVillage}
  />
)}
        {view === 'compare' && (
          <VillageComparison
            key={`${compareSeedIds.join('-')}-${refresh}`}
            request={request}
            governorates={governorates}
            initialIds={compareSeedIds}
            onOpenVillage={openVillage}
          />
        )}
        {view === 'home' && <VillageAtlas key={refresh} request={request}
          governorates={governorates} onOpen={openVillage} />}

        {error && (
          <div className="error">{error}</div>
        )}

        {/* VILLAGES */}

        {['home', 'villages'].includes(view) && (
          <>
            <div className="section-heading">

              <div>
                <span className="eyebrow">دليل القرى</span>
                <h2>استكشف القرى الفلسطينية</h2>
              </div>

              <span className="result-count">
                {total} قرية
              </span>

            </div>

            <div className="filters">

              <input
                type="search"
                placeholder="ابحث عن قرية..."
                aria-label="البحث عن قرية"
                value={search}
                onChange={event => {
                  setSearch(event.target.value)
                  setPage(0)
                }}
              />

              <select
                aria-label="المحافظة"
                value={governorate}
                onChange={event => {
                  setGovernorate(event.target.value)
                  setPage(0)
                }}>

                <option value="">جميع المحافظات</option>

                {governorates.map(g => (
                  <option key={g.id} value={g.id}>
                    {g.nameAr}
                  </option>
                ))}

              </select>

              <button className="secondary"
                onClick={() => {
                  setSearch('')
                  setGovernorate('')
                  setPage(0)
                }}>
                مسح الفلاتر
              </button>

            </div>

            {loading ? (
              <div className="empty">
                جاري تحميل القرى...
              </div>

            ) : villages.length === 0 ? (
              <div className="empty">
                لا توجد قرى مطابقة للبحث.
              </div>

            ) : (
              <div className="villages-grid">

                {villages.map(village => (
                  <article className="village-card"
                    key={village.id}>

                    <div className="card-cover">
                      <VillageImage name={village.nameAr} governorate={governorateName(village.governorateId)} />
                      <small>
                        {governorateName(village.governorateId)}
                      </small>
                    </div>

                    <div className="card-body">

                      <h3>{village.nameAr}</h3>

                      <span className="english-name">
                        {village.nameEn}
                      </span>

                      <p dir="auto">
                        {village.locationDescription
                          || 'لم تتم إضافة وصف الموقع بعد.'}
                      </p>

                      <button className="card-link"
                        onClick={() => openVillage(village.id)}>
                        اكتشف القرية ←
                      </button>

                    </div>

                  </article>
                ))}

              </div>
            )}

            {totalPages > 1 && (
              <div className="pagination">

                <button className="secondary"
                  disabled={page === 0}
                  onClick={() => setPage(p => p - 1)}>
                  السابق
                </button>

                <span>{page + 1} / {totalPages}</span>

                <button className="secondary"
                  disabled={page + 1 >= totalPages}
                  onClick={() => setPage(p => p + 1)}>
                  التالي
                </button>

              </div>
            )}

          </>
        )}

        {/* VILLAGE DETAILS */}

        {view === 'details' && selected && (
          <>
            <button className="back"
              onClick={() => navigate('villages')}>
              → العودة إلى القرى
            </button>

            <section className="detail-header">

              <span className="eyebrow">
                {governorateName(selected.governorateId)}
              </span>

              <h1>{selected.nameAr}</h1>
              <p>{selected.nameEn}</p>

              <button className="primary light" onClick={openPrintCard} disabled={printLoading}>
                {printLoading ? 'جاري تجهيز البطاقة…' : 'طباعة أو حفظ بطاقة القرية'}
              </button>
              <button
                className="primary light"
                style={{ marginRight: '10px' }}
                onClick={() => openCompare([selected.id])}
              >
                مقارنة مع قرى أخرى
              </button>
              <p><small>تفتح معاينة للطباعة؛ يمكنك اختيار حفظ بتنسيق PDF من نافذة الطباعة.</small></p>
              {printError && <p role="alert">{printError}</p>}

              {isAdmin && (
                <button className="primary light"
                  onClick={() => openAdmin(selected)}>
                  تعديل بيانات القرية
                </button>
              )}

            </section>

            <div className="tabs">

              {tabs.map(([key, label]) => (
                <button key={key}
                  className={tab === key ? 'active' : ''}
                  onClick={() => changeTab(key)}>
                  {label}
                </button>
              ))}

              {isAdmin && (
                <button
                  className={tab === 'sources' ? 'active' : ''}
                  onClick={() => changeTab('sources')}>
                  المصادر
                </button>
              )}

            </div>

            {tab === 'overview' ? (
              <section className="panel">

                <h2>معلومات القرية</h2>
<VillageDataQuality
  key={`${selected.id}-${refresh}`}
  villageId={selected.id}
  request={request}
/>
                <div className="detail-grid">

                  {[
                    ['المحافظة',
                      governorateName(selected.governorateId)],
                    ['أصل التسمية', selected.nameOrigin],
                    ['التبعية المحلية', selected.localAffiliation],
                    ['المساحة كم²', selected.landAreaKm2],
                    ['الارتفاع بالمتر', selected.elevationM],
                    ['خط العرض', selected.latitude],
                    ['خط الطول', selected.longitude],
                  ].map(([label, value]) => (
                    <div className="detail-item" key={label}>
                      <span>{label}</span>
                      <strong>{value ?? 'غير متوفر'}</strong>
                    </div>
                  ))}

                </div>

                <h3>الموقع الجغرافي</h3>

                <p dir="auto">
                  {selected.locationDescription
                    || 'لا يوجد وصف بعد.'}
                </p>

                {selected.latitude != null &&
                 selected.longitude != null && (

                  <a className="card-link"
                    href={`https://www.openstreetmap.org/?mlat=${selected.latitude}&mlon=${selected.longitude}#map=14/${selected.latitude}/${selected.longitude}`}
                    target="_blank"
                    rel="noreferrer">
                    عرض الموقع على الخريطة
                  </a>

                )}

                <VillageRecommendations
                  key={`rec-${selected.id}-${refresh}`}
                  villageId={selected.id}
                  request={request}
                  onOpenVillage={openVillage}
                  onCompareWith={otherId => openCompare([selected.id, otherId])}
                />

              </section>

            ) : tab === 'timeline' ? (
              <section className="panel">
                <VillageTimeline
                  key={`tl-${selected.id}-${refresh}`}
                  villageId={selected.id}
                  request={request}
                />
              </section>

            ) : (
              <section className="panel">

                <div className="section-heading">

                  <h2>
                    {tabs.find(
                      ([key]) => key === tab
                    )?.[1] || 'المصادر'}
                  </h2>

                  {canReview &&
                    reviewModules.includes(tab) && (

                    <label className="pending-filter">
                      <input
                        type="checkbox"
                        checked={pendingOnly}
                        onChange={event => {
                          setPendingOnly(event.target.checked)
                          setRecordPage(0)
                        }}
                      />
                      قيد المراجعة فقط
                    </label>

                  )}

                </div>

                {recordLoading && (
                  <p>جاري تحميل البيانات...</p>
                )}

                {recordError && (
                  <div className="error">{recordError}</div>
                )}

                {!recordLoading &&
                  !recordError &&
                  records.length === 0 && (

                    <div className="empty">
                      لا توجد بيانات متاحة في هذا القسم حالياً.
                    </div>

                )}

                {records.map((record, index) => {
                  const status =
                    record.status || record.verificationStatus

                  return (
                    <article className="record"
                      key={record.id ?? index}>

                      <div className="record-heading">

                        <h3>
                          {record.populationValue != null
                            ? `${record.populationValue.toLocaleString()} نسمة`
                            : record.title
                              || record.name
                              || record.nameAr
                              || record.neighborVillage?.nameAr
                              || record.source?.title
                              || `سجل ${index + 1}`}
                        </h3>

                        {status && (
                          <span className={
                            `status ${status.toLowerCase()}`
                          }>
                            {statusLabels[status] || status}
                          </span>
                        )}

                      </div>

                      {record.referenceYear != null && (
                        <p>
                          السنة المرجعية: {record.referenceYear}
                        </p>
                      )}

                      {record.eventYear != null && (
                        <p>السنة: {record.eventYear}</p>
                      )}

                      <p dir="auto">
                        {record.description
                          || record.comparisonContext
                          || ''}
                      </p>

                      {record.citationDetails && (
                        <p className="citation" dir="auto">
                          {record.citationDetails}
                        </p>
                      )}

                      {record.source?.title && (
                        <small>
                          المصدر: {record.source.title}
                        </small>
                      )}

                      {record.decisionReason && (
                        <p>
                          سبب القرار: {record.decisionReason}
                        </p>
                      )}

                      {canReview &&
                        reviewModules.includes(tab) &&
                        status === 'PENDING' &&
                        record.version != null && (

                          <div className="review-actions">

                            <button className="approve-btn"
                              disabled={reviewBusy}
                              onClick={() =>
                                reviewRecord(record, 'APPROVE')
                              }>
                              ✓ اعتماد البيانات
                            </button>

                            <button className="reject-btn"
                              disabled={reviewBusy}
                              onClick={() =>
                                reviewRecord(record, 'REJECT')
                              }>
                              ✕ رفض البيانات
                            </button>

                          </div>

                      )}

                    </article>
                  )
                })}

                {recordPages > 1 && (
                  <div className="pagination">

                    <button className="secondary"
                      disabled={recordPage === 0}
                      onClick={() =>
                        setRecordPage(p => p - 1)
                      }>
                      السابق
                    </button>

                    <span>
                      {recordPage + 1} / {recordPages}
                    </span>

                    <button className="secondary"
                      disabled={recordPage + 1 >= recordPages}
                      onClick={() =>
                        setRecordPage(p => p + 1)
                      }>
                      التالي
                    </button>

                  </div>
                )}

                {tab === 'neighbors' && (
                  <NeighborSuggestions
                    key={`ns-${selected.id}-${refresh}`}
                    villageId={selected.id}
                    request={request}
                    onOpenVillage={openVillage}
                  />
                )}

              </section>
            )}

          </>
        )}

        {/* LOGIN AND REGISTRATION */}

        {['login', 'register'].includes(view) && (

          <form className="login-card"
            onSubmit={view === 'login' ? login : register}>

            <div className="login-icon">🌿</div>

            <h2>
              {view === 'login'
                ? 'أهلاً بك في قريتي'
                : 'انضم إلى قريتي'}
            </h2>

            <p className="auth-subtitle">
              {view === 'login'
                ? 'سجّل الدخول إلى حسابك'
                : 'أنشئ حسابك وكن جزءاً من حفظ الذاكرة الفلسطينية'}
            </p>

            {authError && (
              <div className="error">{authError}</div>
            )}

            {authNotice && (
              <div className="success">{authNotice}</div>
            )}

            <label htmlFor="username">اسم المستخدم</label>

            <input
              id="username"
              value={username}
              dir="ltr"
              placeholder="Username"
              onChange={event =>
                setUsername(event.target.value)
              }
              autoComplete="username"
              required
            />

            <label htmlFor="password">كلمة المرور</label>

            <input
              id="password"
              type={showPassword ? 'text' : 'password'}
              value={password}
              dir="ltr"
              placeholder="Password"
              onChange={event =>
                setPassword(event.target.value)
              }
              autoComplete={
                view === 'register'
                  ? 'new-password'
                  : 'current-password'
              }
              required
            />

            {view === 'register' && (
              <>
                <small className="hint">
                  يجب أن تتكون كلمة المرور من 8 أحرف على الأقل.
                </small>

                <label htmlFor="confirmPassword">
                  تأكيد كلمة المرور
                </label>

                <input
                  id="confirmPassword"
                  type={showPassword ? 'text' : 'password'}
                  value={confirmPassword}
                  dir="ltr"
                  placeholder="Confirm password"
                  onChange={event =>
                    setConfirmPassword(event.target.value)
                  }
                  autoComplete="new-password"
                  required
                />
              </>
            )}

            <label className="show-password">
              <input
                type="checkbox"
                checked={showPassword}
                onChange={event =>
                  setShowPassword(event.target.checked)
                }
              />
              إظهار كلمة المرور
            </label>

            <button className="primary" disabled={busy}>

              {busy
                ? 'جاري المعالجة...'
                : view === 'login'
                  ? 'تسجيل الدخول'
                  : 'إنشاء حساب'}

            </button>

            <div className="auth-switch">

              {view === 'login' ? (
                <>
                  ليس لديك حساب؟
                  <button type="button"
                    onClick={() => openAuth('register')}>
                    أنشئ حساباً جديداً
                  </button>
                </>
              ) : (
                <>
                  لديك حساب بالفعل؟
                  <button type="button"
                    onClick={() => openAuth('login')}>
                    تسجيل الدخول
                  </button>
                </>
              )}

            </div>

          </form>

        )}

        {/* PROFILE */}

        {view === 'profile' && user && (

          <section className="panel profile-card">

            <div className="profile-avatar">👤</div>

            <h1>{user.username}</h1>

            <p>حسابك الشخصي في قريتي</p>

            <div className="profile-roles">

              {user.roles.map(role => (
                <span className="role-badge" key={role}>
                  {roleLabels[role] || role}
                </span>
              ))}

            </div>

            <div className="detail-item">
              <span>اسم المستخدم</span>
              <strong>{user.username}</strong>
            </div>

            {isAdmin && (
              <button className="primary"
                onClick={() => openAdmin()}>
                إدارة القرى
              </button>
            )}

            <button className="secondary" onClick={logout}>
              تسجيل الخروج
            </button>

          </section>

        )}

        {/* ADMINISTRATION */}

        {view === 'admin' && isAdmin && (

          <section className="panel">

            <span className="eyebrow">لوحة الإدارة</span>

            <h2>
              {editing
                ? 'تعديل بيانات القرية'
                : 'إضافة قرية جديدة'}
            </h2>

            {adminError && (
              <div className="error">{adminError}</div>
            )}

            {notice && (
              <div className="success">{notice}</div>
            )}

            <form onSubmit={saveVillage}>

              <div className="admin-grid">

                {fields.map(([key, label, type]) => (
                  <label key={key}>

                    {label}

                    <input
                      type={type}
                      step={
                        type === 'number' ? 'any' : undefined
                      }
                      value={form[key]}
                      required={key === 'nameAr'}
                      onChange={event =>
                        changeField(key, event.target.value)
                      }
                    />

                  </label>
                ))}

                <label>
                  المحافظة

                  <select
                    value={form.governorateId}
                    onChange={event =>
                      changeField(
                        'governorateId',
                        event.target.value
                      )
                    }>

                    <option value="">اختر المحافظة</option>

                    {governorates.map(g => (
                      <option key={g.id} value={g.id}>
                        {g.nameAr}
                      </option>
                    ))}

                  </select>

                </label>

              </div>

              <label className="description-field">

                وصف الموقع الجغرافي

                <textarea
                  rows="4"
                  value={form.locationDescription}
                  onChange={event =>
                    changeField(
                      'locationDescription',
                      event.target.value
                    )
                  }
                />

              </label>

              <div className="form-actions">

                <button className="primary" disabled={busy}>
                  {busy ? 'جاري الحفظ...' : 'حفظ البيانات'}
                </button>

                <button type="button"
                  className="secondary"
                  onClick={() => navigate('villages')}>
                  العودة للقرى
                </button>

              </div>

            </form>

          </section>

        )}

        {/* ABOUT */}

        {view === 'about' && (

          <section className="panel about">

            <span className="eyebrow">هويتنا ورسالتنا</span>

            <h1>عن مشروع قريتي</h1>

            <p>
              قريتي منصة رقمية تهدف إلى توثيق القرى
              الفلسطينية والحفاظ على هويتها التاريخية
              والجغرافية والثقافية.
            </p>

            <p>
              يجمع المشروع المعلومات السكانية والتاريخية
              والتراثية والاقتصادية والمرافق العامة،
              مع الاعتماد على المصادر وآليات التحقق والمراجعة.
            </p>

            <h2>أهداف المشروع</h2>

            <div className="goals-grid">

              <div className="detail-item">
                <h3>📚 التوثيق</h3>
                <p>جمع المعلومات عن القرى الفلسطينية.</p>
              </div>

              <div className="detail-item">
                <h3>🌿 الحفاظ على التراث</h3>
                <p>توثيق الهوية والمعالم التاريخية.</p>
              </div>

              <div className="detail-item">
                <h3>✓ الموثوقية</h3>
                <p>الاعتماد على المصادر ومراجعة المعلومات.</p>
              </div>

            </div>

            <h2>فريق المشروع</h2>

            <div className="team">

              {['Insherah', 'Raya', 'Meera', 'Masoud']
                .map(name => (
                  <div key={name}>
                    <span>👤</span>
                    <strong>{name}</strong>
                  </div>
                ))}

            </div>

          </section>

        )}

      </main>

      <footer>
        <h3>🌿 قريتي | Qaryati</h3>
        <p>نوثّق المكان، ونحفظ الذاكرة.</p>
        <small>
          Palestinian Villages Information Platform
        </small>
      </footer>

      {view === 'details' && printCard && printCard.village.id === selected?.id && (
        <VillagePrintCard card={printCard} onClose={() => setPrintCard(null)} />
      )}

    </div>
  )
}

export default App

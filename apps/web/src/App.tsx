import { useEffect, useRef, useState } from 'react'
import type { FormEvent, PointerEvent as ReactPointerEvent, ReactNode } from 'react'
import { LinkedText, MarkdownContent } from './MarkdownContent'
import { CalculatorGauge, SliderMoneyField, SliderNumberField } from './CalculatorGauge'
import { CopilotDrawer } from './CopilotDrawer'
import type { CopilotApiResponse, CopilotTurn } from './CopilotDrawer'

const apiBaseUrl = (import.meta.env.VITE_API_BASE_URL ?? (import.meta.env.DEV ? 'http://localhost:8080' : '')).replace(/\/$/, '')
const fdRateSource = 'https://www.icici.bank.in/personal-banking/deposits/fixed-deposit/fd-interest-rates'
const fdRatePublished = '5 October 2026'

type PageKey = 'overview' | 'profile' | 'goals' | 'fd' | 'sip' | 'research' | 'assistant'
type UserSummary = { id: string; email: string }
type AuthResponse = { expiresAt?: string; user: UserSummary }
type Profile = { fullName: string; preferredName: string; city: string; state: string; ageRange: string; companyName: string; jobTitle: string; industry: string; dependentsCount: string; monthlyIncome: string; monthlyExpenses: string; savingsBalance: string; liabilitiesBalance: string; monthlyObligations: string; employmentType: string | null }
type Goal = { id: string; title: string; targetAmount: string; targetDate: string; priority: 'LOW' | 'MEDIUM' | 'HIGH' }
type GoalForm = Omit<Goal, 'id'>
type InvestmentType = 'FIXED_DEPOSIT' | 'SIP'
type InvestmentFrequency = 'MONTHLY' | 'YEARLY' | 'ONE_TIME'
type TrackedInvestment = { id: string; type: InvestmentType; name: string; amount: string; frequency: InvestmentFrequency; annualRatePercent: string | null; tenureMonths: number | null; startDate: string | null }
type FdInvestmentForm = { name: string; amount: string; annualRatePercent: string; tenureMonths: string; startDate: string }
type SipInvestmentForm = { name: string; amount: string; frequency: InvestmentFrequency; startDate: string }
type FinancialSummary = { monthlySurplus: string; savingsRatePercent: string | null; monthlyObligations: string; netWorth: string; emergencyTargetMonths: number; emergencyFundTarget: string; emergencyFundGap: string; emergencyCoverageMonths: string | null; healthStatus: string; assumptions: string }
type GoalProjection = { projectedBalance: string; remainingGap: string; requiredMonthlyContribution: string; monthsToTarget: number | null; feasible: boolean; assumptions: string }
type FixedDepositScenario = { maturityAmount: string; interestEarned: string; assumptions: string }
type SipScenario = { investedAmount: string; estimatedValue: string; estimatedGain: string; assumptions: string }
type FundSummary = { schemeCode: string; schemeName: string; fundHouse: string; planType: string; optionType: string; isin: string | null; category: string; subCategory: string; marketCapGroup: string | null; latestNav: string | null; latestNavDate: string | null; dormant: boolean }
type FundPage = { items: FundSummary[]; page: number; size: number; totalItems: number; sourceName: string; sourceTermsUrl: string; selectionNote: string }
type FundPerformance = { years: number; startDate: string | null; endDate: string; fundCagrPercent: string | null; fundTotalReturnPercent: string | null; sipXirrPercent: string | null; sipInvestedAmount: string | null; sipValueAtEnd: string | null; chart: { date: string; indexedNav: string; nav: string }[] }
type RiskPeriod = { years: number; volatilityPercent: string | null; maxDrawdownPercent: string | null; sharpeRatio: string | null; sortinoRatio: string | null }
type ProviderMetrics = { asOfDate: string | null; cagr7yPercent: string | null; cagr10yPercent: string | null; cagrInceptionPercent: string | null; riskPeriods: RiskPeriod[] }
type FundDetail = { scheme: FundSummary; fundStructure: string | null; earliestNavDate: string | null; launchDate: string | null; averageAumRupees: string | null; aumPeriod: string | null; aumPeriodEnd: string | null; performance: FundPerformance[]; sourceName: string; sourceUrl: string; methodology: { title: string; detail: string }[]; limitations: string; providerMetrics?: ProviderMetrics | null }
type FollowUpQuestion = { question: string; options: string[] }
type AssistantResponse = { conversationId: string; answer: string; assumptions: string[]; sources: string[]; warnings: string[]; clarificationQuestion: string | null; researchExamples?: FundDetail[]; followUpQuestions?: FollowUpQuestion[]; run: { runId: string; model: string; toolsUsed: string[]; durationMillis: number } }

const navItems: { key: PageKey; label: string; icon: string; description: string }[] = [
  { key: 'overview', label: 'Overview', icon: '⌂', description: 'Your financial snapshot and next steps' },
  { key: 'profile', label: 'My profile', icon: '◉', description: 'Your profile and life goals' },
  { key: 'goals', label: 'Goal planner', icon: '◎', description: 'Plan contributions against a target' },
  { key: 'fd', label: 'FD calculator', icon: '▤', description: 'Estimate a fixed deposit maturity' },
  { key: 'sip', label: 'SIP planner', icon: '↗', description: 'Explore a monthly investing scenario' },
  { key: 'research', label: 'Product research', icon: '⌕', description: 'Browse and compare product data' },
  { key: 'assistant', label: 'Assistant', icon: '✳', description: 'Ask about your plan and research' },
]

const emptyProfile: Profile = { fullName: '', preferredName: '', city: '', state: '', ageRange: '', companyName: '', jobTitle: '', industry: '', dependentsCount: '', monthlyIncome: '0', monthlyExpenses: '0', savingsBalance: '0', liabilitiesBalance: '0', monthlyObligations: '0', employmentType: '' }
const normalizeProfile = (saved: Partial<Profile> & { dependentsCount?: number | string | null }): Profile => ({
  fullName: saved.fullName ?? '',
  preferredName: saved.preferredName ?? '',
  city: saved.city ?? '',
  state: saved.state ?? '',
  ageRange: saved.ageRange ?? '',
  companyName: saved.companyName ?? '',
  jobTitle: saved.jobTitle ?? '',
  industry: saved.industry ?? '',
  dependentsCount: saved.dependentsCount == null ? '' : String(saved.dependentsCount),
  monthlyIncome: saved.monthlyIncome ?? '0',
  monthlyExpenses: saved.monthlyExpenses ?? '0',
  savingsBalance: saved.savingsBalance ?? '0',
  liabilitiesBalance: saved.liabilitiesBalance ?? '0',
  monthlyObligations: saved.monthlyObligations ?? '0',
  employmentType: saved.employmentType ?? '',
})
const emptyGoal: GoalForm = { title: '', targetAmount: '', targetDate: '', priority: 'MEDIUM' }
const emptyFdInvestment: FdInvestmentForm = { name: '', amount: '', annualRatePercent: '', tenureMonths: '', startDate: '' }
const emptySipInvestment: SipInvestmentForm = { name: '', amount: '', frequency: 'MONTHLY', startDate: '' }
const money = (value: string | number) => `₹${Number(value).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`
const formatNav = (value: string | null) => value == null ? 'Unavailable' : `₹${Number(value).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 4 })}`
const todayLocalIso = () => {
  const now = new Date()
  const year = now.getFullYear()
  const month = String(now.getMonth() + 1).padStart(2, '0')
  const day = String(now.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}
const scrollPageTop = (behavior: ScrollBehavior = 'smooth') => {
  if (typeof window !== 'undefined' && typeof window.scrollTo === 'function') {
    window.scrollTo({ top: 0, behavior })
  }
}
const scrollToElement = (element: HTMLElement | null, block: ScrollLogicalPosition = 'start') => {
  if (element && typeof element.scrollIntoView === 'function') {
    element.scrollIntoView({ behavior: 'smooth', block })
  }
}
const pageFromHash = (): PageKey => {
  const candidate = window.location.hash.replace(/^#\/?/, '') as PageKey
  return navItems.some(item => item.key === candidate) ? candidate : 'overview'
}

function App() {
  const [authenticated, setAuthenticated] = useState(false)
  const [sessionChecking, setSessionChecking] = useState(true)
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [isRegister, setIsRegister] = useState(true)
  const [page, setPage] = useState<PageKey>(pageFromHash)
  const [profile, setProfile] = useState<Profile>(emptyProfile)
  const [goals, setGoals] = useState<Goal[]>([])
  const [fdInvestments, setFdInvestments] = useState<TrackedInvestment[]>([])
  const [sipInvestments, setSipInvestments] = useState<TrackedInvestment[]>([])
  const [fdInvestmentForm, setFdInvestmentForm] = useState<FdInvestmentForm>(emptyFdInvestment)
  const [sipInvestmentForm, setSipInvestmentForm] = useState<SipInvestmentForm>(emptySipInvestment)
  const [editingFdInvestmentId, setEditingFdInvestmentId] = useState<string | null>(null)
  const [editingSipInvestmentId, setEditingSipInvestmentId] = useState<string | null>(null)
  const [fundCatalogue, setFundCatalogue] = useState<FundPage | null>(null)
  const [fundQuery, setFundQuery] = useState('')
  const [fundCategory, setFundCategory] = useState('')
  const [fundPlan, setFundPlan] = useState('')
  const [fundOption, setFundOption] = useState('')
  const [fundPageNumber, setFundPageNumber] = useState(0)
  const [fundLoading, setFundLoading] = useState(false)
  const [fundError, setFundError] = useState('')
  const [selectedFundCode, setSelectedFundCode] = useState<string | null>(null)
  const [fundDetail, setFundDetail] = useState<FundDetail | null>(null)
  const [fundDetailLoading, setFundDetailLoading] = useState(false)
  const [performanceYears, setPerformanceYears] = useState(5)
  const [selectedFundCodes, setSelectedFundCodes] = useState<string[]>([])
  const [fundComparison, setFundComparison] = useState<FundDetail[]>([])
  const [showComparison, setShowComparison] = useState(false)
  const [comparisonLoading, setComparisonLoading] = useState(false)
  const [comparisonError, setComparisonError] = useState('')
  const [pendingFocus, setPendingFocus] = useState<'goals' | 'composer' | null>(null)
  const [summary, setSummary] = useState<FinancialSummary | null>(null)
  const [goalProjection, setGoalProjection] = useState<GoalProjection | null>(null)
  const [fdScenario, setFdScenario] = useState<FixedDepositScenario | null>(null)
  const [sipScenario, setSipScenario] = useState<SipScenario | null>(null)
  const [calculating, setCalculating] = useState(false)
  const [goalScenarioForm, setGoalScenarioForm] = useState({ targetAmount: '100000', currentSavings: '0', monthlyContribution: '5000', months: '24' })
  const [fdForm, setFdForm] = useState({ principal: '100000', annualRatePercent: '6.25', tenureMonths: '12' })
  const [fdRateChoice, setFdRateChoice] = useState('icici')
  const [sipForm, setSipForm] = useState({ monthlyContribution: '5000', annualRatePercent: '12', tenureMonths: '120' })
  const [goalForm, setGoalForm] = useState<GoalForm>(emptyGoal)
  const [editingGoalId, setEditingGoalId] = useState<string | null>(null)
  const [savingProfile, setSavingProfile] = useState(false)
  const [loading, setLoading] = useState(false)
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const [assistantPrompt, setAssistantPrompt] = useState('')
  const [assistantConversationId, setAssistantConversationId] = useState<string | null>(null)
  const [assistantTurns, setAssistantTurns] = useState<{ question: string; response: AssistantResponse }[]>([])
  const [assistantError, setAssistantError] = useState('')
  const [assistantLoading, setAssistantLoading] = useState(false)
  const [copilotOpen, setCopilotOpen] = useState(false)
  const [copilotConversationId, setCopilotConversationId] = useState<string | null>(null)
  const [copilotTurns, setCopilotTurns] = useState<CopilotTurn[]>([])
  const [copilotLoading, setCopilotLoading] = useState(false)
  const [copilotError, setCopilotError] = useState('')

  async function api<T>(path: string, options: RequestInit = {}): Promise<T> {
    const headers = new Headers(options.headers)
    if (options.body != null && !headers.has('Content-Type')) headers.set('Content-Type', 'application/json')
    const response = await fetch(`${apiBaseUrl}${path}`, { ...options, headers, credentials: 'include' })
    if (!response.ok) {
      if (response.status === 401 && !path.startsWith('/api/v1/auth/')) {
        setAuthenticated(false); setEmail(''); setAssistantConversationId(null); setAssistantTurns([])
        setCopilotOpen(false); setCopilotConversationId(null); setCopilotTurns([])
      }
      const body = await response.json().catch(() => null) as { detail?: string; message?: string } | null
      throw new Error(body?.detail || body?.message || `Request failed (${response.status})`)
    }
    if (response.status === 204) return undefined as T
    return response.json() as Promise<T>
  }

  async function loadWorkspace() {
    setLoading(true); setError('')
    try {
      const [savedProfile, savedGoals, savedSummary, savedFds, savedSips] = await Promise.all([api<Profile>('/api/v1/profile'), api<Goal[]>('/api/v1/goals'), api<FinancialSummary>('/api/v1/financial/summary'), api<TrackedInvestment[]>('/api/v1/investments?type=FIXED_DEPOSIT'), api<TrackedInvestment[]>('/api/v1/investments?type=SIP')])
      setProfile(normalizeProfile(savedProfile))
      setGoals(savedGoals); setSummary(savedSummary); setFdInvestments(savedFds); setSipInvestments(savedSips)
    } catch (cause) { setError(cause instanceof Error ? cause.message : 'Could not load your workspace.') }
    finally { setLoading(false) }
  }

  useEffect(() => {
    let cancelled = false
    void fetch(`${apiBaseUrl}/api/v1/auth/me`, { credentials: 'include' })
      .then(async response => {
        if (!response.ok) return null
        return response.json() as Promise<UserSummary>
      })
      .then(user => {
        if (cancelled) return
        if (user?.email) { setEmail(user.email); setAuthenticated(true) }
      })
      .catch(() => undefined)
      .finally(() => { if (!cancelled) setSessionChecking(false) })
    return () => { cancelled = true }
  }, [])
  useEffect(() => { if (authenticated) void loadWorkspace() }, [authenticated])
  useEffect(() => {
    const syncPage = () => setPage(pageFromHash())
    window.addEventListener('hashchange', syncPage)
    return () => window.removeEventListener('hashchange', syncPage)
  }, [])

  useEffect(() => {
    if (!authenticated || page !== 'research' || selectedFundCode) return
    let cancelled = false
    const timer = window.setTimeout(() => {
      setFundLoading(true); setFundError(''); setFundCatalogue(null)
      const params = new URLSearchParams({ page: String(fundPageNumber), size: '30' })
      if (fundQuery.trim()) params.set('q', fundQuery.trim())
      if (fundCategory) params.set('category', fundCategory)
      if (fundPlan) params.set('plan', fundPlan)
      if (fundOption) params.set('option', fundOption)
      void api<FundPage>(`/api/v1/research/funds?${params.toString()}`)
        .then(result => { if (!cancelled) setFundCatalogue(result) })
        .catch(cause => { if (!cancelled) setFundError(cause instanceof Error ? cause.message : 'Could not load mutual-fund data.') })
        .finally(() => { if (!cancelled) setFundLoading(false) })
    }, fundQuery.trim() ? 300 : 0)
    return () => { cancelled = true; window.clearTimeout(timer) }
  }, [authenticated, page, selectedFundCode, fundQuery, fundCategory, fundPlan, fundOption, fundPageNumber])

  useEffect(() => {
    if (!authenticated || !selectedFundCode) { setFundDetail(null); return }
    let cancelled = false
    setFundDetailLoading(true); setFundDetail(null); setFundError('')
    void api<FundDetail>(`/api/v1/research/funds/${encodeURIComponent(selectedFundCode)}`)
      .then(result => { if (!cancelled) setFundDetail(result) })
      .catch(cause => { if (!cancelled) setFundError(cause instanceof Error ? cause.message : 'Could not load fund details.') })
      .finally(() => { if (!cancelled) setFundDetailLoading(false) })
    return () => { cancelled = true }
  }, [authenticated, selectedFundCode])

  function navigate(next: PageKey, focusSection: 'goals' | 'composer' | null = null) {
    setMessage(''); setError('')
    setPendingFocus(focusSection)
    if (next === 'research' && page === 'research' && (selectedFundCode || showComparison)) {
      setSelectedFundCode(null); setShowComparison(false); scrollPageTop()
      return
    }
    if (page === next) {
      if (!focusSection) scrollPageTop()
      return
    }
    window.location.hash = `/${next}`
    setPage(next)
    if (!focusSection) scrollPageTop('instant')
  }
  async function authenticate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); setLoading(true); setError('')
    try {
      const result = await api<AuthResponse>(`/api/v1/auth/${isRegister ? 'register' : 'login'}`, { method: 'POST', body: JSON.stringify({ email, password }) })
      setEmail(result.user.email); setPassword(''); setAuthenticated(true); navigate('overview')
    } catch (cause) { setError(cause instanceof Error ? cause.message : 'Could not sign in.') }
    finally { setLoading(false) }
  }
  async function saveProfile(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); setMessage(''); setError(''); setSavingProfile(true)
    try {
      const saved = await api<Profile>('/api/v1/profile', { method: 'PUT', body: JSON.stringify({ ...profile, ageRange: profile.ageRange || null, dependentsCount: profile.dependentsCount === '' ? null : Number(profile.dependentsCount), employmentType: profile.employmentType || null }) })
      setProfile(normalizeProfile(saved)); setSummary(await api<FinancialSummary>('/api/v1/financial/summary')); setMessage('Your profile is saved.')
    } catch (cause) { setError(cause instanceof Error ? cause.message : 'Could not save your profile.') }
    finally { setSavingProfile(false) }
  }
  async function saveGoal(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); setMessage(''); setError('')
    try {
      const wasEditing = Boolean(editingGoalId)
      const saved = await api<Goal>(editingGoalId ? `/api/v1/goals/${editingGoalId}` : '/api/v1/goals', { method: editingGoalId ? 'PUT' : 'POST', body: JSON.stringify(goalForm) })
      setGoals(current => editingGoalId ? current.map(goal => goal.id === saved.id ? saved : goal) : [...current, saved])
      setGoalForm(emptyGoal); setEditingGoalId(null); setMessage(wasEditing ? 'Goal updated.' : 'Goal added.')
    } catch (cause) { setError(cause instanceof Error ? cause.message : 'Could not save this goal.') }
  }
  function editGoal(goal: Goal) {
    setEditingGoalId(goal.id)
    setGoalForm({ title: goal.title, targetAmount: goal.targetAmount, targetDate: goal.targetDate, priority: goal.priority })
    navigate('profile', 'goals')
  }
  async function deleteGoal(id: string) {
    setMessage(''); setError('')
    try { await api<void>(`/api/v1/goals/${id}`, { method: 'DELETE' }); setGoals(current => current.filter(goal => goal.id !== id)); setMessage('Goal deleted.') }
    catch (cause) { setError(cause instanceof Error ? cause.message : 'Could not delete this goal.') }
  }
  async function saveFdInvestment(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); setMessage(''); setError('')
    const body = { type: 'FIXED_DEPOSIT', name: fdInvestmentForm.name, amount: fdInvestmentForm.amount, frequency: 'ONE_TIME', annualRatePercent: fdInvestmentForm.annualRatePercent, tenureMonths: Number(fdInvestmentForm.tenureMonths), startDate: fdInvestmentForm.startDate || null }
    try {
      const saved = await api<TrackedInvestment>(editingFdInvestmentId ? `/api/v1/investments/${editingFdInvestmentId}` : '/api/v1/investments', { method: editingFdInvestmentId ? 'PUT' : 'POST', body: JSON.stringify(body) })
      setFdInvestments(current => editingFdInvestmentId ? current.map(item => item.id === saved.id ? saved : item) : [saved, ...current]); setFdInvestmentForm(emptyFdInvestment); setEditingFdInvestmentId(null); setMessage('FD details saved.')
    } catch (cause) { setError(cause instanceof Error ? cause.message : 'Could not save FD details.') }
  }
  async function saveSipInvestment(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); setMessage(''); setError('')
    const body = { type: 'SIP', name: sipInvestmentForm.name, amount: sipInvestmentForm.amount, frequency: sipInvestmentForm.frequency, startDate: sipInvestmentForm.startDate || null }
    try {
      const saved = await api<TrackedInvestment>(editingSipInvestmentId ? `/api/v1/investments/${editingSipInvestmentId}` : '/api/v1/investments', { method: editingSipInvestmentId ? 'PUT' : 'POST', body: JSON.stringify(body) })
      setSipInvestments(current => editingSipInvestmentId ? current.map(item => item.id === saved.id ? saved : item) : [saved, ...current]); setSipInvestmentForm(emptySipInvestment); setEditingSipInvestmentId(null); setMessage('Investment details saved.')
    } catch (cause) { setError(cause instanceof Error ? cause.message : 'Could not save investment details.') }
  }
  async function deleteInvestment(id: string, type: InvestmentType) {
    setMessage(''); setError('')
    try {
      await api<void>(`/api/v1/investments/${id}`, { method: 'DELETE' })
      if (type === 'FIXED_DEPOSIT') setFdInvestments(current => current.filter(item => item.id !== id)); else setSipInvestments(current => current.filter(item => item.id !== id))
      setMessage(type === 'FIXED_DEPOSIT' ? 'FD entry removed.' : 'Investment entry removed.')
    } catch (cause) { setError(cause instanceof Error ? cause.message : 'Could not remove this entry.') }
  }
  function editInvestment(item: TrackedInvestment) {
    if (item.type === 'FIXED_DEPOSIT') {
      setFdInvestmentForm({ name: item.name, amount: item.amount, annualRatePercent: item.annualRatePercent || '', tenureMonths: item.tenureMonths == null ? '' : String(item.tenureMonths), startDate: item.startDate || '' }); setEditingFdInvestmentId(item.id)
    } else {
      setSipInvestmentForm({ name: item.name, amount: item.amount, frequency: item.frequency, startDate: item.startDate || '' }); setEditingSipInvestmentId(item.id)
    }
  }
  async function calculate<T>(path: string, body: object, update: (result: T) => void) {
    setError(''); setMessage(''); setCalculating(true)
    try { update(await api<T>(path, { method: 'POST', body: JSON.stringify(body) })) }
    catch (cause) { setError(cause instanceof Error ? cause.message : 'Could not calculate this scenario.') }
    finally { setCalculating(false) }
  }

  async function sendAssistantMessage(question: string) {
    const trimmed = question.trim()
    if (!trimmed) return
    setAssistantLoading(true); setAssistantError('')
    try {
      const response = await api<AssistantResponse>('/api/v1/assistant', { method: 'POST', body: JSON.stringify({ message: trimmed, conversationId: assistantConversationId }) })
      setAssistantConversationId(response.conversationId); setAssistantTurns(current => [...current, { question: trimmed, response }]); setAssistantPrompt('')
    }
    catch (cause) { setAssistantError(cause instanceof Error ? cause.message : 'The assistant could not answer. Try again or use a calculator directly.') }
    finally { setAssistantLoading(false) }
  }
  async function askAssistant(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    await sendAssistantMessage(assistantPrompt)
  }
  async function newAssistantConversation() {
    const activeId = assistantConversationId
    setAssistantConversationId(null); setAssistantTurns([]); setAssistantError(''); setAssistantPrompt('')
    if (activeId) { try { await api<void>(`/api/v1/assistant/${activeId}`, { method: 'DELETE' }) } catch { /* server-side idle expiry clears an unavailable session */ } }
  }
  async function sendCopilotMessage(question: string) {
    const trimmed = question.trim()
    if (!trimmed) return
    const currentLabel = copilotContextLabel()
    setCopilotLoading(true); setCopilotError('')
    try {
      const response = await api<CopilotApiResponse>('/api/v1/assistant/copilot', {
        method: 'POST',
        body: JSON.stringify({
          message: trimmed,
          conversationId: copilotConversationId,
          pageContext: page,
          screenSnapshot: buildScreenSnapshot(),
        }),
      })
      setCopilotConversationId(response.conversationId)
      setCopilotTurns(current => [...current, { question: trimmed, answer: response.answer, warnings: response.warnings, sources: response.sources, pageLabel: currentLabel }])
    } catch (cause) {
      setCopilotError(cause instanceof Error ? cause.message : 'Finn could not answer right now.')
    } finally {
      setCopilotLoading(false)
    }
  }
  async function clearCopilotConversation() {
    const activeId = copilotConversationId
    setCopilotConversationId(null); setCopilotTurns([]); setCopilotError('')
    if (activeId) { try { await api<void>(`/api/v1/assistant/${activeId}`, { method: 'DELETE' }) } catch { /* ignore expired session */ } }
  }
  function escalateFromCopilot(prefill: string) {
    setCopilotOpen(false)
    if (prefill) setAssistantPrompt(prefill)
    navigate('assistant', 'composer')
  }
  function copilotContextLabel(): string {
    if (page === 'research' && fundDetail && selectedFundCode) return fundDetail.scheme.subCategory || 'Fund details'
    if (page === 'research' && showComparison) return 'Fund comparison'
    return navItems.find(item => item.key === page)?.label || 'Workspace'
  }
  function buildScreenSnapshot(): string {
    if (page === 'overview') {
      return summary ? `Surplus ${money(summary.monthlySurplus)}, savings rate ${summary.savingsRatePercent ?? 'N/A'}%, net worth ${money(summary.netWorth)}, 6m emergency gap ${money(summary.emergencyFundGap)}` : 'Overview dashboard'
    }
    if (page === 'profile') {
      return `Income ${money(profile.monthlyIncome)}, expenses ${money(profile.monthlyExpenses)}, EMI ${money(profile.monthlyObligations)}, savings ${money(profile.savingsBalance)}, ${goals.length} saved goal(s)`
    }
    if (page === 'goals') {
      return `Target ${money(goalScenarioForm.targetAmount)}, starting ${money(goalScenarioForm.currentSavings)}, ${money(goalScenarioForm.monthlyContribution)}/mo, ${goalScenarioForm.months}m${goalProjection ? `, projected ${money(goalProjection.projectedBalance)}, gap ${money(goalProjection.remainingGap)}` : ''}`
    }
    if (page === 'fd') {
      return `FD principal ${money(fdForm.principal)}, rate ${fdForm.annualRatePercent}% p.a., ${fdForm.tenureMonths}m${fdScenario ? `, maturity ${money(fdScenario.maturityAmount)}, interest ${money(fdScenario.interestEarned)}` : ''}`
    }
    if (page === 'sip') {
      return `SIP ${money(sipForm.monthlyContribution)}/mo, ${sipForm.annualRatePercent}% hypothetical, ${sipForm.tenureMonths}m${sipScenario ? `, est. value ${money(sipScenario.estimatedValue)}, gain ${money(sipScenario.estimatedGain)}` : ''}`
    }
    if (page === 'research' && fundDetail && selectedFundCode) {
      return `${fundDetail.scheme.schemeName} (code ${fundDetail.scheme.schemeCode}), NAV ${formatNav(fundDetail.scheme.latestNav)} (${fundDetail.scheme.latestNavDate ?? 'unknown'})`
    }
    if (page === 'research' && showComparison && fundComparison.length > 1) {
      return `Comparing ${fundComparison.map(d => `${d.scheme.schemeName} (${d.scheme.schemeCode})`).join(' vs ')}`.slice(0, 580)
    }
    if (page === 'research') {
      return `Mutual fund catalogue${fundCategory ? ` · category ${fundCategory}` : ''}${fundQuery ? ` · search "${fundQuery}"` : ''}`
    }
    return ''
  }
  function copilotStarters(): string[] {
    if (page === 'overview') return ['Explain my monthly surplus', 'How urgent is my emergency gap?', 'What should I prioritize first?']
    if (page === 'profile') return ['What does net worth include?', 'Why count EMI separate from expenses?', 'How should I prioritize goals?']
    if (page === 'goals') return ['How can I close this goal gap faster?', 'Why no return in Goal Planner?', 'Explain months to target']
    if (page === 'fd') return ['Explain quarterly compounding here', 'Are FD returns guaranteed?', 'FD vs liquid fund for emergencies?']
    if (page === 'sip') return ['What does hypothetical gain mean?', 'SIP vs lump sum for beginners?', 'How does volatility affect SIP?']
    if (page === 'research' && selectedFundCode) return ['Explain this fund’s drawdown & risk', 'CAGR vs SIP XIRR here?', 'What does Direct-Growth mean?']
    if (page === 'research' && showComparison) return ['Key differences to compare here?', 'Why check drawdown, not just return?', 'Direct vs Regular plan?']
    return ['Direct vs Regular plan?', 'Growth vs IDCW option?', 'Large vs Mid vs Small cap risk?']
  }
  function toggleProduct(slug: string) {
    setFundComparison([])
    setComparisonError('')
    setSelectedFundCodes(current => {
      const next = current.includes(slug) ? current.filter(item => item !== slug) : current.length < 4 ? [...current, slug] : current
      if (next.length < 2) setShowComparison(false)
      return next
    })
  }
  function clearSelectedFunds() { setSelectedFundCodes([]); setFundComparison([]); setComparisonError(''); setShowComparison(false) }
  function selectFundWithScroll(code: string | null) {
    setSelectedFundCode(code)
    scrollPageTop()
  }
  function changeFundPage(nextPage: number) {
    setFundPageNumber(nextPage)
    scrollPageTop()
  }
  function askAboutFund(detail: FundDetail) {
    setAssistantPrompt(`Tell me about ${detail.scheme.schemeName} (scheme code ${detail.scheme.schemeCode}): explain its latest NAV, 1/3/5-year historical returns, risk metrics (volatility and max drawdown), and what role this category can play in a diversified mutual fund portfolio.`)
    navigate('assistant', 'composer')
  }
  async function compareFunds() {
    if (selectedFundCodes.length < 2) return
    setFundError(''); setComparisonError(''); setFundComparison([]); setSelectedFundCode(null)
    setShowComparison(true); setComparisonLoading(true)
    scrollPageTop()
    try {
      const details = await Promise.all(selectedFundCodes.map(code => api<FundDetail>(`/api/v1/research/funds/${encodeURIComponent(code)}`)))
      setFundComparison(details)
    } catch (cause) { setComparisonError(cause instanceof Error ? cause.message : 'Could not compare these funds.') }
    finally { setComparisonLoading(false) }
  }
  function signOut() {
    if (assistantConversationId && authenticated) { void fetch(`${apiBaseUrl}/api/v1/assistant/${assistantConversationId}`, { method: 'DELETE', credentials: 'include' }).catch(() => undefined) }
    if (copilotConversationId && authenticated) { void fetch(`${apiBaseUrl}/api/v1/assistant/${copilotConversationId}`, { method: 'DELETE', credentials: 'include' }).catch(() => undefined) }
    void fetch(`${apiBaseUrl}/api/v1/auth/logout`, { method: 'POST', credentials: 'include' }).catch(() => undefined)
    setAssistantConversationId(null); setAssistantTurns([]); setAssistantPrompt('')
    setCopilotOpen(false); setCopilotConversationId(null); setCopilotTurns([]); setCopilotError('')
    setAuthenticated(false); setEmail(''); setGoals([]); setFdInvestments([]); setSipInvestments([]); setProfile(emptyProfile); setSummary(null); setGoalProjection(null); setFdScenario(null); setSipScenario(null); setFundCatalogue(null); setSelectedFundCodes([]); setFundComparison([]); setShowComparison(false); setComparisonLoading(false); setComparisonError(''); setSelectedFundCode(null); setFundDetail(null); setMessage(''); setPendingFocus(null); navigate('overview')
  }

  if (sessionChecking) {
    return <main className="app-frame"><div className="panel loading-card" role="status">Checking session…</div></main>
  }

  return <main className={authenticated ? 'app-frame signed-in' : 'app-frame'}>
    {!authenticated ? <>
      <header className="public-header"><a className="brand" href="#/overview"><span className="brand-mark">F</span><span>finpilot<span className="brand-ai"> AI</span></span></a></header>
      <section className="auth-layout">
        <div className="welcome-copy"><p className="eyebrow">YOUR FINANCIAL CLARITY, IN ONE PLACE</p><h1>Build a clearer picture of your money.</h1><p className="intro">Start with your financial profile and goals. FinPilot helps you organize and research your options with assumptions in view.</p><div className="notice"><span aria-hidden="true">i</span><p>FinPilot supports planning and research. It does not buy investments, place trades, or move money.</p></div></div>
        <form className="panel auth-card" onSubmit={authenticate}>
          <p className="eyebrow">YOUR WORKSPACE</p><h2>{isRegister ? 'Create your account' : 'Welcome back'}</h2><p className="muted">{isRegister ? 'Use an email and a password with at least 10 characters.' : 'Sign in to continue to your financial workspace.'}</p>
          <label>Email address<input type="email" autoComplete="email" required maxLength={254} value={email} onChange={event => setEmail(event.target.value)} /></label>
          <label>Password<input type="password" autoComplete={isRegister ? 'new-password' : 'current-password'} required minLength={10} maxLength={72} value={password} onChange={event => setPassword(event.target.value)} /></label>
          {error && <p className="alert error" role="alert">{error}</p>}<button className="primary-button" disabled={loading}>{loading ? 'Please wait…' : isRegister ? 'Create account' : 'Sign in'}</button>
          <p className="switch-auth">{isRegister ? 'Already have an account?' : 'New to FinPilot?'} <button type="button" className="text-button" onClick={() => { setIsRegister(!isRegister); setError('') }}>{isRegister ? 'Sign in' : 'Create account'}</button></p>
        </form>
      </section>
      <footer className="footer public-footer"><span>Built for thoughtful financial decisions.</span><span>India · Personal finance</span></footer>
    </> : <div className="workspace-layout">
      <aside className="sidebar">
        <a className="brand sidebar-brand" href="#/overview" onClick={event => { event.preventDefault(); navigate('overview') }}><span className="brand-mark">F</span><span>finpilot<span className="brand-ai"> AI</span></span></a>
        <div className="nav-label">WORKSPACE</div>
        <nav className="side-nav" aria-label="Main navigation">{navItems.map(item => <button key={item.key} className={`nav-item ${page === item.key ? 'active' : ''}`} aria-current={page === item.key ? 'page' : undefined} onClick={() => navigate(item.key)}><span className="nav-icon" aria-hidden="true">{item.icon}</span><span>{item.label}</span></button>)}</nav>
        <div className="sidebar-bottom"><div className="sidebar-note"><span className="tiny-orb" /> Planning tools for real life</div><button className="signout-button" onClick={signOut}>↪ <span>Sign out</span></button></div>
      </aside>
      <div className="workspace-main">
        <header className="workspace-topbar"><div className="mobile-brand"><span className="brand-mark">F</span><span>finpilot<span className="brand-ai"> AI</span></span></div><div className="breadcrumb"><span>Workspace</span><span className="breadcrumb-divider">/</span><strong>{navItems.find(item => item.key === page)?.label}</strong></div><div className="account"><span className="avatar">{(profile.preferredName || profile.fullName || email).trim().slice(0, 1).toUpperCase()}</span><span className="account-email">{profile.preferredName || profile.fullName || email}</span></div></header>
        <main className="page-content">
          {error && <div className="alert error global-alert" role="alert"><span>{error}</span><button type="button" className="alert-dismiss" aria-label="Dismiss error" onClick={() => setError('')}>×</button></div>}
          {message && <div className="alert success global-alert" role="status"><span>{message}</span><button type="button" className="alert-dismiss" aria-label="Dismiss message" onClick={() => setMessage('')}>×</button></div>}
          {loading ? <div className="panel loading-card" role="status">Loading your workspace…</div> : <>
            {page === 'overview' && <OverviewPage summary={summary} profile={profile} goals={goals} navigate={navigate} />}
            {page === 'profile' && <ProfilePage email={email} profile={profile} summary={summary} saving={savingProfile} updateProfile={(field, value) => setProfile(current => ({ ...current, [field]: value }))} saveProfile={saveProfile} goals={goals} goalForm={goalForm} updateGoal={(field, value) => setGoalForm(current => ({ ...current, [field]: value }))} saveGoal={saveGoal} editingGoalId={editingGoalId} cancelEdit={() => { setEditingGoalId(null); setGoalForm(emptyGoal) }} editGoal={editGoal} deleteGoal={deleteGoal} planGoal={goal => { const monthsLeft = Math.max(1, Math.min(1200, Math.round((new Date(`${goal.targetDate}T00:00:00`).getTime() - Date.now()) / (30.4375 * 86_400_000)))); setGoalScenarioForm({ targetAmount: goal.targetAmount, currentSavings: profile.savingsBalance || '0', monthlyContribution: summary && Number(summary.monthlySurplus) > 0 ? summary.monthlySurplus : '5000', months: String(monthsLeft) }); navigate('goals') }} focusGoals={pendingFocus === 'goals'} onFocusHandled={() => setPendingFocus(null)} />}
            {page === 'goals' && <GoalPlannerPage goals={goals} scenario={goalScenarioForm} setScenario={setGoalScenarioForm} projection={goalProjection} setProjection={setGoalProjection} calculating={calculating} calculate={calculate} api={api} navigate={navigate} />}
            {page === 'fd' && <FdPage form={fdForm} setForm={setFdForm} rateChoice={fdRateChoice} setRateChoice={setFdRateChoice} scenario={fdScenario} setScenario={setFdScenario} calculating={calculating} calculate={calculate} api={api} investments={fdInvestments} investmentForm={fdInvestmentForm} setInvestmentForm={setFdInvestmentForm} saveInvestment={saveFdInvestment} editingId={editingFdInvestmentId} cancelEdit={() => { setEditingFdInvestmentId(null); setFdInvestmentForm(emptyFdInvestment) }} editInvestment={editInvestment} deleteInvestment={id => void deleteInvestment(id, 'FIXED_DEPOSIT')} />}
            {page === 'sip' && <SipPage form={sipForm} setForm={setSipForm} scenario={sipScenario} setScenario={setSipScenario} calculating={calculating} calculate={calculate} api={api} investments={sipInvestments} investmentForm={sipInvestmentForm} setInvestmentForm={setSipInvestmentForm} saveInvestment={saveSipInvestment} editingId={editingSipInvestmentId} cancelEdit={() => { setEditingSipInvestmentId(null); setSipInvestmentForm(emptySipInvestment) }} editInvestment={editInvestment} deleteInvestment={id => void deleteInvestment(id, 'SIP')} />}
            {page === 'research' && <ResearchPage catalogue={fundCatalogue} loading={fundLoading} error={fundError} query={fundQuery} setQuery={value => { setFundQuery(value); setFundPageNumber(0); setSelectedFundCode(null); setShowComparison(false) }} category={fundCategory} setCategory={value => { setFundCategory(value); setFundPageNumber(0); setSelectedFundCode(null); setShowComparison(false) }} plan={fundPlan} setPlan={value => { setFundPlan(value); setFundPageNumber(0); setShowComparison(false) }} option={fundOption} setOption={value => { setFundOption(value); setFundPageNumber(0); setShowComparison(false) }} page={fundPageNumber} setPage={changeFundPage} selected={selectedFundCodes} toggle={toggleProduct} clearSelected={clearSelectedFunds} comparison={fundComparison} showComparison={showComparison} comparisonLoading={comparisonLoading} comparisonError={comparisonError} closeComparison={() => { setShowComparison(false); scrollPageTop() }} compare={() => void compareFunds()} askAboutFund={askAboutFund} selectedFund={fundDetail} selectedFundCode={selectedFundCode} selectFund={selectFundWithScroll} detailLoading={fundDetailLoading} years={performanceYears} setYears={setPerformanceYears} />}
            {page === 'assistant' && <AssistantPage prompt={assistantPrompt} setPrompt={setAssistantPrompt} turns={assistantTurns} error={assistantError} loading={assistantLoading} ask={askAssistant} sendMessage={text => void sendAssistantMessage(text)} newConversation={() => void newAssistantConversation()} focusComposer={pendingFocus === 'composer'} onFocusHandled={() => setPendingFocus(null)} />}
          </>}
        </main>
        <footer className="workspace-footer"><span>FinPilot supports planning and research.</span><span>India · Personal finance</span></footer>
      </div>
      {page !== 'assistant' && (
        <CopilotDrawer
          open={copilotOpen}
          setOpen={setCopilotOpen}
          pageKey={page}
          pageLabel={copilotContextLabel()}
          screenSnapshot={buildScreenSnapshot()}
          starters={copilotStarters()}
          liftAboveBar={page === 'research' && !selectedFundCode && !showComparison && selectedFundCodes.length > 0}
          turns={copilotTurns}
          loading={copilotLoading}
          error={copilotError}
          onSend={text => void sendCopilotMessage(text)}
          onClear={() => void clearCopilotConversation()}
          onEscalate={escalateFromCopilot}
        />
      )}
    </div>}
  </main>
}

function PageHeading({ eyebrow, title, description, action }: { eyebrow: string; title: string; description: string; action?: ReactNode }) {
  return <div className="page-heading"><div><p className="eyebrow">{eyebrow}</p><h1>{title}</h1><p className="page-description">{description}</p></div>{action && <div className="heading-action">{action}</div>}</div>
}

function OverviewPage({ summary, profile, goals, navigate }: { summary: FinancialSummary | null; profile: Profile; goals: Goal[]; navigate: (page: PageKey, focusSection?: 'goals' | 'composer' | null) => void }) {
  const isProfileReady = Number(profile.monthlyIncome) > 0 || Number(profile.monthlyExpenses) > 0
  return <>
    <PageHeading eyebrow="YOUR FINANCIAL WORKSPACE" title="A clearer view of your money." description="See where you stand, then choose one useful next step." action={<span className="live-label"><span /> Personal snapshot</span>} />
    <section className="hero-dashboard panel">
      <div className="hero-copy"><p className="eyebrow">FINANCIAL HEALTH SNAPSHOT</p><h2>{summary ? statusTitle(summary.healthStatus) : 'Your money, at a glance'}</h2><p>{summary ? 'A quick read of your monthly cash flow and financial position.' : 'Add your income and expenses to create your first snapshot.'}</p><button className="hero-button" onClick={() => navigate(isProfileReady ? 'goals' : 'profile')}>{isProfileReady ? 'Explore a goal plan' : 'Complete your profile'} <span aria-hidden="true">→</span></button></div>
      <div className="hero-primary-metric"><span>Monthly surplus</span><strong>{summary ? money(summary.monthlySurplus) : '—'}</strong><small>Income after expenses and debt payments</small></div>
      <div className="hero-orbit orbit-one" /><div className="hero-orbit orbit-two" /><span className="hero-spark spark-one" /><span className="hero-spark spark-two" />
    </section>
    <section className="overview-metrics" aria-label="Financial summary">
      <Metric label="Savings rate" value={summary?.savingsRatePercent == null ? '—' : `${summary.savingsRatePercent}%`} hint="Of monthly income" icon="↗" />
      <Metric label="Net worth" value={summary ? money(summary.netWorth) : '—'} hint="Savings less liabilities" icon="◈" />
      <Metric label="Emergency fund" value={summary ? money(summary.emergencyFundGap) : '—'} hint="Still needed to reach target" icon="⌂" />
      <Metric label="Goals in progress" value={String(goals.length)} hint={goals.length ? 'Saved to your profile' : 'Add a goal to get started'} icon="◎" />
    </section>
    <section className="overview-section">
      <div className="section-heading"><div><p className="eyebrow">HOW IT FLOWS</p><h2>Your monthly money flow</h2></div><button className="subtle-link" onClick={() => navigate('profile')}>Edit profile <span>→</span></button></div>
      <div className="flow-card panel"><div className="flow-node income-node"><span className="flow-icon">↓</span><small>MONTHLY INCOME</small><strong>{money(profile.monthlyIncome)}</strong></div><div className="flow-connector"><span>−</span></div><div className="flow-node cost-node"><span className="flow-icon">↗</span><small>EXPENSES + DEBT</small><strong>{money(Number(profile.monthlyExpenses) + Number(profile.monthlyObligations))}</strong><em>{money(profile.monthlyExpenses)} expenses · {money(profile.monthlyObligations)} debt</em></div><div className="flow-connector"><span>=</span></div><div className="flow-node surplus-node"><span className="flow-icon">✳</span><small>MONTHLY SURPLUS</small><strong>{summary ? money(summary.monthlySurplus) : '—'}</strong></div><div className="flow-branch"><span /><div><small>PUT IT TOWARD</small><button onClick={() => navigate('goals')}>Your goals <span>↗</span></button><button onClick={() => navigate('fd')}>FD estimate <span>↗</span></button><button onClick={() => navigate('sip')}>SIP scenario <span>↗</span></button></div></div></div>
      <p className="flow-note">This view uses the figures in your profile. Debt payments are counted separately from expenses.</p>
    </section>
    <section className="overview-section feature-section"><div className="section-heading"><div><p className="eyebrow">YOUR TOOLS</p><h2>Where would you like to go?</h2></div><span className="muted-inline">Choose a workspace</span></div><div className="feature-grid">
      <FeatureCard icon="◉" title="My profile" text="Update the numbers and goals behind your snapshot." tone="mint" action="Open profile" onClick={() => navigate('profile')} />
      <FeatureCard icon="◎" title="Goal planner" text="Set a contribution and see how it tracks against your target." tone="sand" action="Plan a goal" onClick={() => navigate('goals')} />
      <FeatureCard icon="▤" title="Fixed deposit" text="Estimate maturity using a bank rate you can change." tone="blue" action="Open calculator" onClick={() => navigate('fd')} />
      <FeatureCard icon="↗" title="SIP planner" text="Explore a monthly investment scenario with clear assumptions." tone="lilac" action="Open planner" onClick={() => navigate('sip')} />
      <FeatureCard icon="⌕" title="Product research" text="Browse sourced mutual-fund schemes, historical NAV, and official data sources." tone="peach" action="Browse funds" onClick={() => navigate('research')} />
    </div></section>
  </>
}

const assistantStarters = [
  'Build a complete mutual fund investment plan for me with specific scheme names, SIP amounts, time horizon, wealth projections, emergency fund, and why each category is included.',
  'Give me a general mutual fund investment plan for a completely new investor in India with Conservative/Moderate/Aggressive allocations, ₹5k/₹10k/₹20k example SIP plans, schemes to research, projections, and rules. Do not use my profile.',
  'Suggest mutual fund schemes across Nifty 50 Index, Flexi Cap, Mid Cap, Small Cap, Debt, and Gold with NAV, 1/3/5-year returns, SIP illustration, and explain how equity funds relate to stocks.',
  'Explain my monthly surplus, savings rate, tracked SIPs, and emergency fund gap.',
]

const formatCrores = (rupees: string | null) => rupees == null ? 'Unavailable' : `₹${(Number(rupees) / 10_000_000).toLocaleString('en-IN', { maximumFractionDigits: 0 })} Cr`

function AssistantFollowUpForm({ questions, disabled, onSubmit }: { questions: FollowUpQuestion[]; disabled: boolean; onSubmit: (answer: string) => void }) {
  const [selected, setSelected] = useState<Record<number, string>>({})
  const chosenCount = Object.values(selected).filter(Boolean).length

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!chosenCount || disabled) return
    const lines = questions
      .map((item, idx) => selected[idx] ? `- ${item.question}: ${selected[idx]}` : null)
      .filter((line): line is string => Boolean(line))
    onSubmit(`Here are my answers to personalize the investment plan:\n${lines.join('\n')}\nPlease refine my complete mutual fund and financial plan using these details.`)
  }

  return <form className="assistant-followup-card" onSubmit={handleSubmit}>
    <p className="eyebrow">PERSONALIZE YOUR PLAN</p>
    <h3>Answer a few quick details to refine this plan</h3>
    <div className="assistant-followup-list">
      {questions.map((item, qIdx) => <div className="assistant-followup-item" key={`${qIdx}-${item.question}`}>
        <p>{qIdx + 1}. {item.question}</p>
        <div className="assistant-option-pills" role="group" aria-label={item.question}>
          {item.options.map(option => <button type="button" key={option} disabled={disabled}
            className={`assistant-option-pill ${selected[qIdx] === option ? 'selected' : ''}`}
            aria-pressed={selected[qIdx] === option}
            onClick={() => setSelected(current => ({ ...current, [qIdx]: current[qIdx] === option ? '' : option }))}>
            {option}
          </button>)}
        </div>
      </div>)}
    </div>
    <div className="assistant-submit-row">
      <small>{chosenCount} of {questions.length} answered</small>
      <button className="primary-button" type="submit" disabled={disabled || chosenCount === 0}>Submit answers</button>
    </div>
  </form>
}

function AssistantPage({ prompt, setPrompt, turns, error, loading, ask, sendMessage, newConversation, focusComposer, onFocusHandled }: {
  prompt: string; setPrompt: (value: string) => void; turns: { question: string; response: AssistantResponse }[]; error: string;
  loading: boolean; ask: (event: FormEvent<HTMLFormElement>) => void; sendMessage: (text: string) => void; newConversation: () => void;
  focusComposer: boolean; onFocusHandled: () => void
}) {
  const latestAnswerRef = useRef<HTMLElement>(null)
  const composerInputRef = useRef<HTMLTextAreaElement>(null)
  const prevTurnCount = useRef(turns.length)
  useEffect(() => {
    if (turns.length > prevTurnCount.current) {
      scrollToElement(latestAnswerRef.current, 'start')
    }
    prevTurnCount.current = turns.length
  }, [turns.length])
  useEffect(() => {
    if (focusComposer) {
      scrollToElement(composerInputRef.current, 'center')
      composerInputRef.current?.focus({ preventScroll: true })
      onFocusHandled()
    }
  }, [focusComposer, onFocusHandled])

  return <>
    <PageHeading eyebrow="GROUNDED FINANCIAL HELP" title="Ask FinPilot." description="Build structured plans grounded in your saved profile, tracked SIPs, deterministic calculators, and sourced AMFI/mfnav.in mutual-fund data." />
    {turns.length === 0 && <section className="panel assistant-starters">
      <p className="eyebrow">TRY ASKING</p>
      <div className="assistant-starter-grid">{assistantStarters.map(starter => <button type="button" className="assistant-starter-chip" key={starter} disabled={loading} onClick={() => sendMessage(starter)}>{starter}</button>)}</div>
    </section>}
    {turns.length > 0 && <div className="assistant-submit-row"><small>Current conversation · context expires after 30 minutes of inactivity</small><button className="secondary-button" type="button" disabled={loading} onClick={newConversation}>New chat</button></div>}
    {error && <p className="alert error" role="alert">{error}</p>}
    {turns.map(({ question, response }, turnIndex) => {
      const isLatestTurn = turnIndex === turns.length - 1
      return <section className="panel assistant-answer scroll-target" aria-live="polite" key={response.run.runId} ref={isLatestTurn ? latestAnswerRef : undefined}>
        <p className="eyebrow">YOU ASKED · {turnIndex + 1}</p><p className="assistant-question-text">{question}</p>
        <p className="eyebrow">FINPILOT RESPONSE</p>
        <MarkdownContent text={response.answer} />
        {response.followUpQuestions && response.followUpQuestions.length > 0 && isLatestTurn && (
          <AssistantFollowUpForm questions={response.followUpQuestions} disabled={loading} onSubmit={sendMessage} />
        )}
        {response.researchExamples && response.researchExamples.length > 0 && <div className="assistant-research-examples">
          <h2>Sourced scheme data cards ({response.researchExamples.length})</h2><p>Active Direct-Growth records fetched from mfnav.in / AMFI. These are unranked research examples, not forecasts or a "best" list.</p>
          <div className="assistant-research-grid">{response.researchExamples.map(detail => <article className="assistant-research-card" key={detail.scheme.schemeCode}>
            <div className="assistant-research-head"><span className="status-chip">{detail.scheme.subCategory}</span><span className="assistant-plan-tag">{detail.scheme.planType} · {detail.scheme.optionType}</span></div>
            <h3>{detail.scheme.schemeName}</h3>
            <p className="assistant-scheme-meta">{detail.scheme.fundHouse} · Code {detail.scheme.schemeCode} · {detail.fundStructure ?? 'Structure unavailable'}</p>
            <div className="assistant-scheme-nav-row">
              <div><small>Latest NAV</small><strong>{formatNav(detail.scheme.latestNav)}</strong><span>{detail.scheme.latestNavDate ?? 'Date unknown'}</span></div>
              <div><small>Avg AUM</small><strong>{formatCrores(detail.averageAumRupees)}</strong><span>{detail.launchDate ? `Launched ${detail.launchDate}` : 'Launch date unavailable'}</span></div>
            </div>
            <div className="assistant-research-periods">{detail.performance.map(period => <div key={period.years}>
              <strong>{period.years}-year</strong><span>Fund CAGR: {period.fundCagrPercent == null ? 'Unavailable' : `${period.fundCagrPercent}%`}</span>
              <span>SIP XIRR: {period.sipXirrPercent == null ? 'Unavailable' : `${period.sipXirrPercent}%`}</span>
              <span>₹5k/mo: {period.sipInvestedAmount == null || period.sipValueAtEnd == null ? 'Unavailable' : `${money(period.sipInvestedAmount)} → ${money(period.sipValueAtEnd)}`}</span>
            </div>)}</div>
            <p className="assistant-scheme-links"><a href={detail.sourceUrl} target="_blank" rel="noreferrer">View NAV history ↗</a> · <a href="https://www.amfiindia.com/net-asset-value" target="_blank" rel="noreferrer">Verify NAV on AMFI ↗</a></p>
          </article>)}</div>
        </div>}
        {response.clarificationQuestion && <p className="assistant-clarification"><strong>To make this more useful:</strong> {response.clarificationQuestion}</p>}
        {response.assumptions.length > 0 && <details className="assistant-details"><summary>Assumptions ({response.assumptions.length})</summary><ul>{response.assumptions.map((item, index) => <li key={`${index}-${item}`}>{item}</li>)}</ul></details>}
        {response.sources.length > 0 && <details className="assistant-details"><summary>Sources used ({response.sources.length})</summary><ul>{response.sources.map(source => <li key={source}><LinkedText text={source} /></li>)}</ul></details>}
        <ul className="assistant-warnings">{response.warnings.map(warning => <li key={warning}>{warning}</li>)}</ul>
        <small className="assistant-run-meta">Run {response.run.runId} · {response.run.model} · {response.run.durationMillis} ms{response.run.toolsUsed.length > 0 ? ` · Tools: ${response.run.toolsUsed.join(', ')}` : ''}</small>
      </section>
    })}
    <section className="panel assistant-form-panel">
      <form onSubmit={ask}>
        <label htmlFor="assistant-question">{turns.length ? 'Ask a follow-up' : 'What would you like to understand?'}</label>
        <textarea id="assistant-question" ref={composerInputRef} rows={4} maxLength={2000} required value={prompt} onChange={event => setPrompt(event.target.value)} placeholder="For example: build my complete mutual fund & SIP plan, or ask for a general guide for a new investor." />
        <div className="assistant-submit-row"><small>Answers are decision support. Do not include account credentials or identity numbers.</small><button className="primary-button" disabled={loading}>{loading ? 'Thinking…' : 'Ask FinPilot'}</button></div>
      </form>
    </section>
    <p className="fine-print">FinPilot does not execute trades, purchase products, transfer money, or guarantee returns. Scheme availability and terms should be confirmed with the fund house.</p>
  </>
}

const employmentLabels: Record<string, string> = { FULL_TIME: 'Full time', PART_TIME: 'Part time', SELF_EMPLOYED: 'Self employed', STUDENT: 'Student', OTHER: 'Other' }
const goalSuggestions = ['Emergency fund', 'Home down payment', 'Car purchase', 'Retirement corpus', 'Higher education']

function ProfilePage({ email, profile, summary, saving, updateProfile, saveProfile, goals, goalForm, updateGoal, saveGoal, editingGoalId, cancelEdit, editGoal, deleteGoal, planGoal, focusGoals, onFocusHandled }: { email: string; profile: Profile; summary: FinancialSummary | null; saving: boolean; updateProfile: (field: keyof Profile, value: string) => void; saveProfile: (event: FormEvent<HTMLFormElement>) => void; goals: Goal[]; goalForm: GoalForm; updateGoal: (field: keyof GoalForm, value: string) => void; saveGoal: (event: FormEvent<HTMLFormElement>) => void; editingGoalId: string | null; cancelEdit: () => void; editGoal: (goal: Goal) => void; deleteGoal: (id: string) => void; planGoal: (goal: Goal) => void; focusGoals: boolean; onFocusHandled: () => void }) {
  const aboutRef = useRef<HTMLFormElement>(null)
  const financeRef = useRef<HTMLFormElement>(null)
  const goalSectionRef = useRef<HTMLElement>(null)
  const goalTitleRef = useRef<HTMLInputElement>(null)
  useEffect(() => {
    if (focusGoals || editingGoalId) {
      scrollToElement(goalSectionRef.current, 'start')
      if (editingGoalId) goalTitleRef.current?.focus({ preventScroll: true })
      if (focusGoals) onFocusHandled()
    }
  }, [focusGoals, editingGoalId, onFocusHandled])

  const displayName = (profile.preferredName || profile.fullName || email || 'FinPilot User').trim()
  const initials = displayName.split(/\s+/).slice(0, 2).map(part => part.slice(0, 1).toUpperCase()).join('') || 'F'
  const metaParts = [
    [profile.city, profile.state].filter(Boolean).join(', '),
    profile.jobTitle,
    profile.employmentType ? employmentLabels[profile.employmentType] : '',
  ].filter(Boolean)

  const aboutDone = Boolean((profile.fullName || profile.preferredName) && (profile.city || profile.employmentType))
  const financeDone = Number(profile.monthlyIncome) > 0
  const goalsDone = goals.length > 0
  const completedSteps = [aboutDone, financeDone, goalsDone].filter(Boolean).length
  const readinessPercent = Math.round((completedSteps / 3) * 100)
  const ringCircumference = 2 * Math.PI * 26
  const ringOffset = ringCircumference - (readinessPercent / 100) * ringCircumference

  const highCount = goals.filter(goal => goal.priority === 'HIGH').length
  const mediumCount = goals.filter(goal => goal.priority === 'MEDIUM').length
  const lowCount = goals.filter(goal => goal.priority === 'LOW').length

  return <>
    <PageHeading eyebrow="YOUR DETAILS" title="My profile" description="Manage your personal context, monthly cash-flow numbers, and saved goals in one place." />

    <section className="profile-hero panel" aria-label="Profile overview">
      <div className="profile-hero-main">
        <div className="profile-hero-avatar" aria-hidden="true">{initials}</div>
        <div className="profile-hero-copy">
          <p className="eyebrow">FINPILOT MEMBER PROFILE</p>
          <h2>{displayName}</h2>
          <p className="profile-hero-meta">{metaParts.length ? metaParts.join(' · ') : email || 'Add your personal and work details below.'}</p>
          <div className="profile-hero-badges">
            <span className="profile-privacy-pill">Privacy-first · no PAN, Aadhaar, exact DOB, or bank numbers</span>
            {profile.dependentsCount !== '' && <span className="profile-info-pill">{profile.dependentsCount} dependent{profile.dependentsCount === '1' ? '' : 's'}</span>}
          </div>
        </div>
      </div>
      <div className="profile-readiness" aria-label={`Profile completeness ${readinessPercent} percent`}>
        <svg viewBox="0 0 64 64" width="64" height="64" aria-hidden="true">
          <circle cx="32" cy="32" r="26" fill="none" stroke="rgba(255,255,255,0.22)" strokeWidth="6" />
          <circle cx="32" cy="32" r="26" fill="none" stroke="#c8e7b7" strokeWidth="6" strokeLinecap="round"
            strokeDasharray={ringCircumference} strokeDashoffset={ringOffset} transform="rotate(-90 32 32)"
            style={{ transition: 'stroke-dashoffset 400ms cubic-bezier(.22,1,.36,1)' }} />
        </svg>
        <div>
          <strong>{readinessPercent}%</strong>
          <small>{completedSteps}/3 steps ready</small>
        </div>
      </div>
    </section>

    <nav className="stepper profile-stepper" aria-label="Profile sections">
      <button type="button" className={`stepper-step stepper-btn ${aboutDone ? 'complete' : 'active'}`} onClick={() => scrollToElement(aboutRef.current, 'start')}>
        <span>{aboutDone ? '✓' : '01'}</span>
        <div><strong>About you</strong><small>{aboutDone ? 'Personal & work saved' : 'Add name & context'}</small></div>
      </button>
      <div className={`stepper-line ${aboutDone ? 'filled' : ''}`} />
      <button type="button" className={`stepper-step stepper-btn ${financeDone ? 'complete' : 'active'}`} onClick={() => scrollToElement(financeRef.current, 'start')}>
        <span>{financeDone ? '✓' : '02'}</span>
        <div><strong>Your finances</strong><small>{financeDone ? `${money(profile.monthlyIncome)}/mo` : 'Add income & costs'}</small></div>
      </button>
      <div className={`stepper-line ${financeDone ? 'filled' : ''}`} />
      <button type="button" className={`stepper-step stepper-btn ${goalsDone ? 'complete' : 'active'}`} onClick={() => scrollToElement(goalSectionRef.current, 'start')}>
        <span>{goalsDone ? '✓' : '03'}</span>
        <div><strong>Your goals</strong><small>{goalsDone ? `${goals.length} saved goal${goals.length === 1 ? '' : 's'}` : 'Add your first target'}</small></div>
      </button>
    </nav>

    <div className="profile-stack">
      <form className="panel page-card profile-card scroll-target" id="profile-about-section" ref={aboutRef} onSubmit={saveProfile}>
        <CardHeading number="STEP 1" title="About you" description="Optional personal and work context used to personalize explanations and planning suggestions." />
        <div className="profile-subgroup">
          <h3 className="profile-section-label">Personal details</h3>
          <div className="form-grid profile-fields"><label>Full name<input autoComplete="name" maxLength={100} placeholder="Your full name" value={profile.fullName} onChange={event => updateProfile('fullName', event.target.value)} /></label><label>Preferred name<input maxLength={60} placeholder="What should we call you?" value={profile.preferredName} onChange={event => updateProfile('preferredName', event.target.value)} /></label><label>City<input autoComplete="address-level2" maxLength={100} placeholder="For example, Pune" value={profile.city} onChange={event => updateProfile('city', event.target.value)} /></label><label>State<input autoComplete="address-level1" maxLength={100} placeholder="For example, Maharashtra" value={profile.state} onChange={event => updateProfile('state', event.target.value)} /></label><label>Age range<select value={profile.ageRange} onChange={event => updateProfile('ageRange', event.target.value)}><option value="">Prefer not to say</option><option value="AGE_18_24">18–24</option><option value="AGE_25_34">25–34</option><option value="AGE_35_44">35–44</option><option value="AGE_45_54">45–54</option><option value="AGE_55_PLUS">55+</option></select></label><label>People who depend on your income<input type="number" min="0" max="20" step="1" inputMode="numeric" value={profile.dependentsCount} onChange={event => updateProfile('dependentsCount', event.target.value)} /><small className="field-hint">Optional, including 0 if none.</small></label></div>
        </div>
        <div className="profile-subgroup">
          <h3 className="profile-section-label">Work details</h3>
          <div className="form-grid profile-fields"><label>Employment type<select value={profile.employmentType || ''} onChange={event => updateProfile('employmentType', event.target.value)}><option value="">Choose one</option><option value="FULL_TIME">Full time</option><option value="PART_TIME">Part time</option><option value="SELF_EMPLOYED">Self employed</option><option value="STUDENT">Student</option><option value="OTHER">Other</option></select></label><label>Company or employer<input autoComplete="organization" maxLength={160} placeholder="Optional" value={profile.companyName} onChange={event => updateProfile('companyName', event.target.value)} /></label><label>Job title<input autoComplete="organization-title" maxLength={100} placeholder="For example, Analyst" value={profile.jobTitle} onChange={event => updateProfile('jobTitle', event.target.value)} /></label><label>Industry<input maxLength={100} placeholder="For example, technology" value={profile.industry} onChange={event => updateProfile('industry', event.target.value)} /></label></div>
        </div>
        <div className="profile-save-bar">
          <small className="field-hint">Both Step 1 and Step 2 save your full profile securely.</small>
          <button className="primary-button" type="submit" disabled={saving}>{saving ? 'Saving…' : 'Save profile'}</button>
        </div>
      </form>

      <div className="profile-finance-layout scroll-target" id="profile-finance-section">
        <form className="panel page-card profile-card" ref={financeRef} onSubmit={saveProfile}>
          <CardHeading number="STEP 2" title="Your financial profile" description="Use monthly amounts in Indian rupees. Monthly debt payments/EMIs are counted separately from living expenses." />
          <div className="form-grid profile-fields"><MoneyField label="Monthly income" value={profile.monthlyIncome} onChange={value => updateProfile('monthlyIncome', value)} /><MoneyField label="Monthly expenses" value={profile.monthlyExpenses} onChange={value => updateProfile('monthlyExpenses', value)} /><MoneyField label="Current savings" value={profile.savingsBalance} onChange={value => updateProfile('savingsBalance', value)} /><MoneyField label="Total liabilities" value={profile.liabilitiesBalance} onChange={value => updateProfile('liabilitiesBalance', value)} /><MoneyField label="Monthly debt payments" value={profile.monthlyObligations} onChange={value => updateProfile('monthlyObligations', value)} /></div>
          <div className="profile-save-bar">
            <small className="field-hint">Save to refresh your financial snapshot and AI planning context.</small>
            <button className="primary-button" type="submit" disabled={saving}>{saving ? 'Saving…' : 'Save profile'}</button>
          </div>
        </form>

        <aside className="panel profile-snapshot-card" aria-label="Saved financial snapshot">
          <p className="eyebrow">SAVED SNAPSHOT (API)</p>
          <h3>{summary ? statusTitle(summary.healthStatus) : 'Add your figures'}</h3>
          <div className="profile-snapshot-grid">
            <div><span>Monthly surplus</span><strong>{summary ? money(summary.monthlySurplus) : '—'}</strong></div>
            <div><span>Savings rate</span><strong>{summary?.savingsRatePercent == null ? '—' : `${summary.savingsRatePercent}%`}</strong></div>
            <div><span>Net worth</span><strong>{summary ? money(summary.netWorth) : '—'}</strong></div>
            <div><span>6m emergency gap</span><strong>{summary ? money(summary.emergencyFundGap) : '—'}</strong></div>
            <div><span>Emergency coverage</span><strong>{summary?.emergencyCoverageMonths == null ? '—' : `${summary.emergencyCoverageMonths} mo`}</strong></div>
            <div><span>Monthly debt / EMI</span><strong>{summary ? money(summary.monthlyObligations) : '—'}</strong></div>
          </div>
          <p className="fine-print">Calculated deterministically by the backend from your last saved profile. Save Step 2 after edits to update these figures.</p>
        </aside>
      </div>

      <section className="panel page-card profile-card scroll-target" id="profile-goals-section" ref={goalSectionRef}>
        <CardHeading number="STEP 3" title="Your goals" description="Give each goal a target and date. Jump straight into Goal Planner anytime to test timelines." />
        {goals.length > 0 && <div className="profile-goal-summary" aria-label="Goal priority summary">
          <span className="priority priority-high">{highCount} High</span>
          <span className="priority priority-medium">{mediumCount} Medium</span>
          <span className="priority priority-low">{lowCount} Low</span>
        </div>}
        <form className="goal-form profile-goal-form" onSubmit={saveGoal}>
          <div className="goal-suggestion-row" aria-label="Quick goal ideas">
            {goalSuggestions.map(idea => <button type="button" key={idea} className={`preset-pill ${goalForm.title === idea ? 'selected' : ''}`} onClick={() => updateGoal('title', idea)}>{idea}</button>)}
          </div>
          <label>Goal name<input ref={goalTitleRef} required maxLength={100} placeholder="For example, emergency fund" value={goalForm.title} onChange={event => updateGoal('title', event.target.value)} /></label>
          <div className="form-grid goal-fields"><MoneyField label="Target amount" value={goalForm.targetAmount} onChange={value => updateGoal('targetAmount', value)} /><label>Target date<input type="date" required min={todayLocalIso()} value={goalForm.targetDate} onChange={event => updateGoal('targetDate', event.target.value)} /></label><label>Priority<select value={goalForm.priority} onChange={event => updateGoal('priority', event.target.value as GoalForm['priority'])}><option value="LOW">Low</option><option value="MEDIUM">Medium</option><option value="HIGH">High</option></select></label></div>
          <div className="button-row"><button className="primary-button" type="submit">{editingGoalId ? 'Update goal' : 'Add goal'}</button>{editingGoalId && <button className="secondary-button" type="button" onClick={cancelEdit}>Cancel edit</button>}</div>
        </form>
        <GoalList goals={goals} editGoal={editGoal} deleteGoal={deleteGoal} onPlanGoal={planGoal} />
      </section>
    </div>
  </>
}

function GoalPlannerPage({ goals, scenario, setScenario, projection, setProjection, calculating, calculate, api, navigate }: { goals: Goal[]; scenario: { targetAmount: string; currentSavings: string; monthlyContribution: string; months: string }; setScenario: (value: { targetAmount: string; currentSavings: string; monthlyContribution: string; months: string }) => void; projection: GoalProjection | null; setProjection: (value: GoalProjection) => void; calculating: boolean; calculate: <T,>(path: string, body: object, update: (result: T) => void) => Promise<void>; api: <T,>(path: string, options?: RequestInit) => Promise<T>; navigate: (page: PageKey, focusSection?: 'goals' | 'composer' | null) => void }) {
  const resultRef = useRef<HTMLDivElement>(null)
  const [liveUpdating, setLiveUpdating] = useState(false)
  const requestSeq = useRef(0)

  // Live debounced backend calculation so sliders animate the gauge using authoritative API figures.
  useEffect(() => {
    const target = Number(scenario.targetAmount)
    const savings = Number(scenario.currentSavings)
    const monthly = Number(scenario.monthlyContribution)
    const months = Number(scenario.months)
    if (!Number.isFinite(target) || target < 0 || !Number.isFinite(savings) || savings < 0
      || !Number.isFinite(monthly) || monthly < 0 || !Number.isInteger(months) || months < 1 || months > 1200) {
      return
    }
    const seq = ++requestSeq.current
    const timer = window.setTimeout(() => {
      setLiveUpdating(true)
      void api<GoalProjection>('/api/v1/financial/goal-projection', {
        method: 'POST',
        body: JSON.stringify({ ...scenario, months }),
      })
        .then(result => { if (requestSeq.current === seq) setProjection(result) })
        .catch(() => { /* explicit submit button surfaces validation/network errors */ })
        .finally(() => { if (requestSeq.current === seq) setLiveUpdating(false) })
    }, 220)
    return () => window.clearTimeout(timer)
  }, [scenario.targetAmount, scenario.currentSavings, scenario.monthlyContribution, scenario.months])

  const targetNum = Math.max(0, Number(scenario.targetAmount) || 0)
  const projectedNum = projection ? Number(projection.projectedBalance) : 0
  const gapNum = projection ? Number(projection.remainingGap) : 0
  const gaugeTotal = Math.max(targetNum, projectedNum, 1)

  return <>
    <PageHeading eyebrow="PLAN AHEAD" title="Goal planner" description="Drag the sliders or enter exact amounts to preview your savings timeline with live API calculations." action={<button type="button" className="secondary-button" onClick={() => navigate('profile', 'goals')}>Manage goals</button>} />
    <div className="goal-dashboard-grid calc-interactive-grid">
      <section className="panel page-card calculator-card">
        <CardHeading number="SCENARIO" title="Build a timeline" description="No investment return is included. Contributions are added at month-end." />
        <GoalScenarioForm scenario={scenario} setScenario={setScenario} calculating={calculating} onCalculate={() => void calculate<GoalProjection>('/api/v1/financial/goal-projection', { ...scenario, months: Number(scenario.months) }, result => { setProjection(result); scrollToElement(resultRef.current, 'nearest') })} />
      </section>
      <div ref={resultRef} className="calc-gauge-shell">
        {projection ? <CalculatorGauge
          eyebrow="GOAL PROGRESS"
          primaryLabel={`Projected toward ${money(targetNum)}`}
          primaryValue={money(projection.projectedBalance)}
          statusText={projection.feasible ? 'On track' : 'Gap remaining'}
          statusTone={projection.feasible ? 'good' : 'warn'}
          centerIcon="◎"
          loading={calculating || liveUpdating}
          totalForArc={gaugeTotal}
          segments={[
            {
              id: 'projected',
              label: 'Projected balance',
              amount: projectedNum,
              formatted: money(projection.projectedBalance),
              color: '#1d624c',
              hint: projection.monthsToTarget == null ? 'Add a monthly contribution' : `${projection.monthsToTarget} months to target`,
            },
            {
              id: 'gap',
              label: 'Remaining gap',
              amount: gapNum,
              formatted: money(projection.remainingGap),
              color: '#d4a259',
              hint: `Need ${money(projection.requiredMonthlyContribution)}/mo`,
            },
          ]}
          footer={<p className="calc-gauge-note">{projection.assumptions}</p>}
        /> : <div className="panel calc-gauge-placeholder" role="status"><strong>Preparing your goal gauge…</strong><p>Enter your target and monthly contribution to visualize progress.</p></div>}
      </div>
    </div>
    <section className="overview-section"><section className="panel page-card saved-goals-card"><CardHeading number="YOUR PLAN" title="Saved goals" description="Targets from Step 3 of your profile." />{goals.length ? <GoalList goals={goals} editGoal={() => navigate('profile', 'goals')} deleteGoal={() => navigate('profile', 'goals')} compact readOnly /> : <div className="empty-panel"><span>◎</span><strong>No goals yet</strong><p>Add a goal to your profile to see it here.</p><button type="button" className="subtle-link" onClick={() => navigate('profile', 'goals')}>Add a goal →</button></div>}</section></section>
  </>
}

function FdPage({ form, setForm, rateChoice, setRateChoice, scenario, setScenario, calculating, calculate, api, investments, investmentForm, setInvestmentForm, saveInvestment, editingId, cancelEdit, editInvestment, deleteInvestment }: { form: { principal: string; annualRatePercent: string; tenureMonths: string }; setForm: (value: { principal: string; annualRatePercent: string; tenureMonths: string }) => void; rateChoice: string; setRateChoice: (value: string) => void; scenario: FixedDepositScenario | null; setScenario: (value: FixedDepositScenario) => void; calculating: boolean; calculate: <T,>(path: string, body: object, update: (result: T) => void) => Promise<void>; api: <T,>(path: string, options?: RequestInit) => Promise<T>; investments: TrackedInvestment[]; investmentForm: FdInvestmentForm; setInvestmentForm: (value: FdInvestmentForm) => void; saveInvestment: (event: FormEvent<HTMLFormElement>) => void; editingId: string | null; cancelEdit: () => void; editInvestment: (item: TrackedInvestment) => void; deleteInvestment: (id: string) => void }) {
  const resultRef = useRef<HTMLDivElement>(null)
  const formRef = useRef<HTMLFormElement>(null)
  const nameRef = useRef<HTMLInputElement>(null)
  const [liveUpdating, setLiveUpdating] = useState(false)
  const requestSeq = useRef(0)

  useEffect(() => {
    const principal = Number(form.principal)
    const rate = Number(form.annualRatePercent)
    const tenure = Number(form.tenureMonths)
    if (!Number.isFinite(principal) || principal <= 0 || !Number.isFinite(rate) || rate < 0 || rate > 100
      || !Number.isInteger(tenure) || tenure < 3 || tenure > 600 || tenure % 3 !== 0) {
      return
    }
    const seq = ++requestSeq.current
    const timer = window.setTimeout(() => {
      setLiveUpdating(true)
      void api<FixedDepositScenario>('/api/v1/financial/fd-scenario', {
        method: 'POST',
        body: JSON.stringify({ ...form, tenureMonths: tenure }),
      })
        .then(result => { if (requestSeq.current === seq) setScenario(result) })
        .catch(() => { /* explicit submit button surfaces validation/network errors */ })
        .finally(() => { if (requestSeq.current === seq) setLiveUpdating(false) })
    }, 220)
    return () => window.clearTimeout(timer)
  }, [form.principal, form.annualRatePercent, form.tenureMonths])

  useEffect(() => { if (editingId) { scrollToElement(formRef.current, 'start'); nameRef.current?.focus({ preventScroll: true }) } }, [editingId])

  const principalNum = Number(form.principal) || 0
  const interestNum = scenario ? Number(scenario.interestEarned) : 0
  const maturityNum = scenario ? Number(scenario.maturityAmount) : 0

  return <>
    <PageHeading eyebrow="FIXED DEPOSIT" title="Estimate your FD" description="Adjust deposit amount, rate, or tenure to see the principal vs interest breakdown live." />
    <div className="calculator-page-grid calc-interactive-grid">
      <form className="panel page-card calculator-card" onSubmit={event => { event.preventDefault(); void calculate<FixedDepositScenario>('/api/v1/financial/fd-scenario', { ...form, tenureMonths: Number(form.tenureMonths) }, result => { setScenario(result); scrollToElement(resultRef.current, 'nearest') }) }}>
        <CardHeading number="CALCULATOR" title="Your deposit details" description="Compounds the nominal annual rate quarterly. Tenure must be a multiple of three months." />
        <FdScenarioForm form={form} setForm={setForm} rateChoice={rateChoice} setRateChoice={setRateChoice} calculating={calculating} />
      </form>
      <div ref={resultRef} className="calc-gauge-shell">
        {scenario ? <CalculatorGauge
          eyebrow="FD MATURITY BREAKDOWN"
          primaryLabel={`Maturity: ${money(scenario.maturityAmount)}`}
          primaryValue={money(scenario.maturityAmount)}
          statusText={`${form.annualRatePercent}% p.a.`}
          statusTone="good"
          centerIcon="▤"
          loading={calculating || liveUpdating}
          totalForArc={Math.max(maturityNum, 1)}
          segments={[
            {
              id: 'principal',
              label: 'Principal deposited',
              amount: principalNum,
              formatted: money(principalNum),
              color: '#1d624c',
              hint: `${form.tenureMonths} months tenure`,
            },
            {
              id: 'interest',
              label: 'Estimated interest',
              amount: interestNum,
              formatted: money(scenario.interestEarned),
              color: '#cf9a3c',
              hint: 'Quarterly compounded',
            },
          ]}
          footer={<>
            <p className="calc-gauge-note">{scenario.assumptions}</p>
            <p className="calc-gauge-ref">ICICI Bank reference: <strong>6.25%</strong> (effective {fdRatePublished}). <a href={fdRateSource} target="_blank" rel="noreferrer">Check current bank rates ↗</a></p>
          </>}
        /> : <div className="panel calc-gauge-placeholder" role="status"><strong>Preparing your FD breakdown…</strong><p>Enter principal, annual rate, and a whole-quarter tenure.</p></div>}
      </div>
    </div>
    <section className="overview-section tracked-section"><div className="section-heading"><div><p className="eyebrow">YOUR DEPOSITS</p><h2>Track an existing FD</h2></div><span className="muted-inline">Details entered by you</span></div><div className="tracker-grid"><form className="panel page-card tracker-form scroll-target" ref={formRef} onSubmit={saveInvestment}><CardHeading number="SAVED FD" title={editingId ? 'Edit deposit details' : 'Add an FD'} description="Save the bank, amount, rate and tenure you currently have. These details are user-entered and do not connect to your bank." /><div className="form-grid"><label>Bank name<input ref={nameRef} required maxLength={160} value={investmentForm.name} onChange={event => setInvestmentForm({ ...investmentForm, name: event.target.value })} /></label><MoneyField label="Deposit amount" value={investmentForm.amount} onChange={value => setInvestmentForm({ ...investmentForm, amount: value })} /><label>Annual interest rate (%)<input required type="number" min="0" max="100" step="0.01" value={investmentForm.annualRatePercent} onChange={event => setInvestmentForm({ ...investmentForm, annualRatePercent: event.target.value })} /></label><label>Tenure (months)<input required type="number" min="1" max="600" step="1" value={investmentForm.tenureMonths} onChange={event => setInvestmentForm({ ...investmentForm, tenureMonths: event.target.value })} /></label><label>Deposit start date (optional)<input type="date" value={investmentForm.startDate} onChange={event => setInvestmentForm({ ...investmentForm, startDate: event.target.value })} /></label></div><div className="button-row"><button className="primary-button" type="submit">{editingId ? 'Update FD' : 'Save FD details'}</button>{editingId && <button className="secondary-button" type="button" onClick={cancelEdit}>Cancel</button>}</div></form><div className="panel page-card tracker-list-panel"><CardHeading number="YOUR LIST" title="Saved fixed deposits" description="Your saved FD details stay private to your account." /><InvestmentList investments={investments} editInvestment={editInvestment} deleteInvestment={deleteInvestment} /></div></div></section>
  </>
}

function FdScenarioForm({ form, setForm, rateChoice, setRateChoice, calculating }: { form: { principal: string; annualRatePercent: string; tenureMonths: string }; setForm: (value: { principal: string; annualRatePercent: string; tenureMonths: string }) => void; rateChoice: string; setRateChoice: (value: string) => void; calculating: boolean }) {
  const ratePresets = [{ label: '6.25% (ICICI ref)', value: '6.25', choice: 'icici' }, { label: '7.0%', value: '7', choice: 'custom' }, { label: '7.5%', value: '7.5', choice: 'custom' }, { label: '8.0%', value: '8', choice: 'custom' }]
  return <div className="scenario-form-content">
    <SliderMoneyField label="Principal" value={form.principal} onChange={value => setForm({ ...form, principal: value })} min={10000} max={2500000} step={10000} minLabel="₹10k" maxLabel="₹25L" />
    <div className="preset-row" role="group" aria-label="Quick FD interest rates">
      {ratePresets.map(preset => <button type="button" key={preset.label} className={`preset-pill ${Number(form.annualRatePercent) === Number(preset.value) ? 'selected' : ''}`} onClick={() => { setRateChoice(preset.choice); setForm({ ...form, annualRatePercent: preset.value }) }}>{preset.label}</button>)}
    </div>
    <div className="form-grid slider-grid-pair">
      <SliderNumberField label="Annual rate (%)" value={form.annualRatePercent} onChange={value => { setRateChoice('custom'); setForm({ ...form, annualRatePercent: value }) }} min={0} max={100} sliderMax={15} step={0.25} inputStep="0.01" minLabel="0" maxLabel="15" unit="%" />
      <SliderNumberField label="Tenure (months, multiple of 3)" value={form.tenureMonths} onChange={value => setForm({ ...form, tenureMonths: value })} min={3} max={600} sliderMax={120} step={3} minLabel="3m" maxLabel="120m" />
    </div>
    <label className="compact-select-label">Rate source<select value={rateChoice} onChange={event => { const choice = event.target.value; setRateChoice(choice); if (choice === 'icici') setForm({ ...form, annualRatePercent: '6.25' }) }}><option value="icici">ICICI Bank · general · 1 year (6.25%)</option><option value="custom">My bank / another rate</option></select></label>
    <p className="rate-provenance">Your bank may offer a different rate based on tenure and deposit terms. <a href={fdRateSource} target="_blank" rel="noreferrer">Verify the current rate</a>.</p>
    <button className="primary-button" disabled={calculating}>{calculating ? 'Calculating…' : 'Calculate estimate'}</button>
  </div>
}

function SipPage({ form, setForm, scenario, setScenario, calculating, calculate, api, investments, investmentForm, setInvestmentForm, saveInvestment, editingId, cancelEdit, editInvestment, deleteInvestment }: { form: { monthlyContribution: string; annualRatePercent: string; tenureMonths: string }; setForm: (value: { monthlyContribution: string; annualRatePercent: string; tenureMonths: string }) => void; scenario: SipScenario | null; setScenario: (result: SipScenario) => void; calculating: boolean; calculate: <T,>(path: string, body: object, update: (result: T) => void) => Promise<void>; api: <T,>(path: string, options?: RequestInit) => Promise<T>; investments: TrackedInvestment[]; investmentForm: SipInvestmentForm; setInvestmentForm: (value: SipInvestmentForm) => void; saveInvestment: (event: FormEvent<HTMLFormElement>) => void; editingId: string | null; cancelEdit: () => void; editInvestment: (item: TrackedInvestment) => void; deleteInvestment: (id: string) => void }) {
  const resultRef = useRef<HTMLDivElement>(null)
  const formRef = useRef<HTMLFormElement>(null)
  const nameRef = useRef<HTMLInputElement>(null)
  const [liveUpdating, setLiveUpdating] = useState(false)
  const requestSeq = useRef(0)

  useEffect(() => {
    const monthly = Number(form.monthlyContribution)
    const rate = Number(form.annualRatePercent)
    const tenure = Number(form.tenureMonths)
    if (!Number.isFinite(monthly) || monthly <= 0 || !Number.isFinite(rate) || rate < 0 || rate > 100
      || !Number.isInteger(tenure) || tenure < 1 || tenure > 1200) {
      return
    }
    const seq = ++requestSeq.current
    const timer = window.setTimeout(() => {
      setLiveUpdating(true)
      void api<SipScenario>('/api/v1/financial/sip-scenario', {
        method: 'POST',
        body: JSON.stringify({ ...form, tenureMonths: tenure }),
      })
        .then(result => { if (requestSeq.current === seq) setScenario(result) })
        .catch(() => { /* explicit submit button surfaces validation/network errors */ })
        .finally(() => { if (requestSeq.current === seq) setLiveUpdating(false) })
    }, 220)
    return () => window.clearTimeout(timer)
  }, [form.monthlyContribution, form.annualRatePercent, form.tenureMonths])

  useEffect(() => { if (editingId) { scrollToElement(formRef.current, 'start'); nameRef.current?.focus({ preventScroll: true }) } }, [editingId])

  const investedNum = scenario ? Number(scenario.investedAmount) : 0
  const gainNum = scenario ? Number(scenario.estimatedGain) : 0
  const totalNum = scenario ? Number(scenario.estimatedValue) : 0
  const returnPresets = ['8', '10', '12', '15']

  return <>
    <PageHeading eyebrow="SYSTEMATIC INVESTMENT PLAN" title="Explore a SIP scenario" description="Adjust monthly SIP, hypothetical return, and duration to visualize invested capital vs compounding." />
    <div className="calculator-page-grid calc-interactive-grid">
      <form className="panel page-card calculator-card" onSubmit={event => { event.preventDefault(); void calculate<SipScenario>('/api/v1/financial/sip-scenario', { ...form, tenureMonths: Number(form.tenureMonths) }, result => { setScenario(result); scrollToElement(resultRef.current, 'nearest') }) }}>
        <CardHeading number="SCENARIO" title="Your monthly plan" description="A SIP invests regularly in a mutual fund. It is not a bank deposit and has no guaranteed return." />
        <div className="scenario-form-content">
          <SliderMoneyField label="Monthly contribution" value={form.monthlyContribution} onChange={value => setForm({ ...form, monthlyContribution: value })} min={500} max={100000} step={500} minLabel="₹500" maxLabel="₹1L" />
          <div className="preset-row" role="group" aria-label="Illustrative annual return assumptions">
            {returnPresets.map(rate => <button type="button" key={rate} className={`preset-pill lilac-pill ${Number(form.annualRatePercent) === Number(rate) ? 'selected' : ''}`} onClick={() => setForm({ ...form, annualRatePercent: rate })}>{rate}% p.a. (illustrative)</button>)}
          </div>
          <div className="form-grid slider-grid-pair">
            <SliderNumberField label="Hypothetical annual return (%)" value={form.annualRatePercent} onChange={value => setForm({ ...form, annualRatePercent: value })} min={0} max={100} sliderMax={20} step={0.5} inputStep="0.01" minLabel="0" maxLabel="20" unit="%" />
            <SliderNumberField label="Tenure (months)" value={form.tenureMonths} onChange={value => setForm({ ...form, tenureMonths: value })} min={1} max={1200} sliderMax={360} step={12} minLabel="1m" maxLabel="30y" />
          </div>
          <p className="rate-provenance">Returns move with the market; the selected rate is only a hypothetical assumption. NAV is published daily after market close. <a href="https://www.amfiindia.com/net-asset-value/nav-download" target="_blank" rel="noreferrer">See AMFI NAV data</a>.</p>
          <button className="primary-button" disabled={calculating}>{calculating ? 'Calculating…' : 'Calculate SIP estimate'}</button>
        </div>
      </form>
      <div ref={resultRef} className="calc-gauge-shell">
        {scenario ? <CalculatorGauge
          eyebrow="SIP GROWTH PROJECTION"
          primaryLabel={`Estimated value (${form.tenureMonths}m)`}
          primaryValue={money(scenario.estimatedValue)}
          statusText={`${form.annualRatePercent}% hypothetical`}
          statusTone="neutral"
          centerIcon="↗"
          loading={calculating || liveUpdating}
          totalForArc={Math.max(totalNum, 1)}
          segments={[
            {
              id: 'invested',
              label: 'Total invested',
              amount: investedNum,
              formatted: money(scenario.investedAmount),
              color: '#1d624c',
              hint: `${money(form.monthlyContribution)}/mo × ${form.tenureMonths}m`,
            },
            {
              id: 'gain',
              label: 'Hypothetical gain',
              amount: gainNum,
              formatted: money(scenario.estimatedGain),
              color: '#6d5fa7',
              hint: 'Not guaranteed',
            },
          ]}
          footer={<>
            <p className="calc-gauge-note">{scenario.assumptions}</p>
            <p className="calc-gauge-ref">Official daily NAV (not intraday): <a href="https://www.amfiindia.com/net-asset-value/nav-download" target="_blank" rel="noreferrer">Look up AMFI NAV data ↗</a></p>
          </>}
        /> : <div className="panel calc-gauge-placeholder" role="status"><strong>Preparing your SIP projection…</strong><p>Enter monthly contribution, hypothetical return, and tenure.</p></div>}
      </div>
    </div>
    <section className="overview-section tracked-section"><div className="section-heading"><div><p className="eyebrow">YOUR INVESTMENTS</p><h2>Track an existing SIP or investment</h2></div><span className="muted-inline">Details entered by you</span></div><div className="tracker-grid"><form className="panel page-card tracker-form scroll-target" ref={formRef} onSubmit={saveInvestment}><CardHeading number="SAVED INVESTMENT" title={editingId ? 'Edit investment details' : 'Add an investment'} description="Record a recurring contribution or a one-time mutual-fund investment. One-time means lump sum, not a SIP." /><div className="form-grid"><label>Fund or scheme name<input ref={nameRef} required maxLength={160} value={investmentForm.name} onChange={event => setInvestmentForm({ ...investmentForm, name: event.target.value })} /></label><MoneyField label={investmentForm.frequency === 'MONTHLY' ? 'Monthly contribution' : investmentForm.frequency === 'YEARLY' ? 'Yearly contribution' : 'One-time amount'} value={investmentForm.amount} onChange={value => setInvestmentForm({ ...investmentForm, amount: value })} /><label>Contribution frequency<select value={investmentForm.frequency} onChange={event => setInvestmentForm({ ...investmentForm, frequency: event.target.value as InvestmentFrequency })}><option value="MONTHLY">Monthly</option><option value="YEARLY">Yearly</option><option value="ONE_TIME">One time (lump sum)</option></select></label><label>Start date (optional)<input type="date" value={investmentForm.startDate} onChange={event => setInvestmentForm({ ...investmentForm, startDate: event.target.value })} /></label></div><div className="button-row"><button className="primary-button" type="submit">{editingId ? 'Update investment' : 'Save investment details'}</button>{editingId && <button className="secondary-button" type="button" onClick={cancelEdit}>Cancel</button>}</div></form><div className="panel page-card tracker-list-panel"><CardHeading number="YOUR LIST" title="Saved investments" description="These entries are not linked to a mutual fund account or live valuation." /><InvestmentList investments={investments} editInvestment={editInvestment} deleteInvestment={deleteInvestment} /></div></div></section>
  </>
}

function InvestmentList({ investments, editInvestment, deleteInvestment }: { investments: TrackedInvestment[]; editInvestment: (item: TrackedInvestment) => void; deleteInvestment: (id: string) => void }) {
  if (!investments.length) return <div className="tracker-empty"><strong>No entries yet</strong><p>Add your current details using the form.</p></div>
  return <div className="tracked-list">{investments.map(item => <article className="tracked-item" key={item.id}><div className="tracked-item-copy"><h3>{item.name}</h3><p>{money(item.amount)}{item.type === 'SIP' ? ` · ${item.frequency === 'ONE_TIME' ? 'One-time amount' : item.frequency.toLowerCase()}` : ` · ${item.annualRatePercent}% p.a. · ${item.tenureMonths} months`}</p>{item.startDate && <small>Started {new Date(`${item.startDate}T00:00:00`).toLocaleDateString('en-IN')}</small>}</div><div className="goal-actions"><button className="text-button" type="button" onClick={() => editInvestment(item)}>Edit</button><button className="text-button danger-button" type="button" onClick={() => deleteInvestment(item.id)}>Delete</button></div></article>)}</div>
}

function ResearchPage({ catalogue, loading, error, query, setQuery, category, setCategory, plan, setPlan, option, setOption, page, setPage, selected, toggle, clearSelected, comparison, showComparison, comparisonLoading, comparisonError, closeComparison, compare, askAboutFund, selectedFund, selectedFundCode, selectFund, detailLoading, years, setYears }: {
  catalogue: FundPage | null; loading: boolean; error: string; query: string; setQuery: (value: string) => void; category: string; setCategory: (value: string) => void; plan: string; setPlan: (value: string) => void; option: string; setOption: (value: string) => void; page: number; setPage: (value: number) => void; selected: string[]; toggle: (code: string) => void; clearSelected: () => void; comparison: FundDetail[]; showComparison: boolean; comparisonLoading: boolean; comparisonError: string; closeComparison: () => void; compare: () => void; askAboutFund: (detail: FundDetail) => void; selectedFund: FundDetail | null; selectedFundCode: string | null; selectFund: (code: string | null) => void; detailLoading: boolean; years: number; setYears: (value: number) => void
}) {
  const activePeriod = (detail: FundDetail) => detail.performance.find(period => period.years === years)
  const activeRisk = (detail: FundDetail) => detail.providerMetrics?.riskPeriods?.find(period => period.years === years)
  const formatPercent = (value: string | null | undefined) => value == null ? 'Unavailable' : `${Number(value).toFixed(2)}%`
  const formatRatio = (value: string | null | undefined) => value == null ? 'Unavailable' : Number(value).toFixed(2)
  const formatAum = (rupees: string | null | undefined) => {
    if (rupees == null) return 'Unavailable'
    const num = Number(rupees)
    if (num >= 10_000_000) return `₹${(num / 10_000_000).toLocaleString('en-IN', { maximumFractionDigits: num >= 1_000_000_000 ? 0 : 1 })} Cr`
    if (num >= 100_000) return `₹${(num / 100_000).toLocaleString('en-IN', { maximumFractionDigits: 1 })} lakh`
    return money(num)
  }
  const isStaleNav = (navDate: string | null) => {
    if (!navDate) return false
    const ageDays = (Date.now() - new Date(`${navDate}T00:00:00`).getTime()) / 86_400_000
    return ageDays > 30
  }
  const hasFilters = Boolean(query || category || plan || option)
  const isDirectGrowthPreset = plan === 'Direct' && option === 'Growth'
  if (selectedFundCode) return <>
    <button className="text-button research-back" type="button" onClick={() => selectFund(null)}>{showComparison ? '← Back to comparison' : '← Back to fund catalogue'}</button>
    {detailLoading && <div className="panel loading-card" role="status">Loading scheme details and historical NAV…</div>}
    {error && <p className="alert error" role="alert">{error}</p>}
    {selectedFund && <>
      <PageHeading eyebrow={`${selectedFund.scheme.marketCapGroup || selectedFund.scheme.subCategory} · ${selectedFund.scheme.fundHouse}`} title={selectedFund.scheme.schemeName} description={`${selectedFund.scheme.planType} plan · ${selectedFund.scheme.optionType} · Scheme code ${selectedFund.scheme.schemeCode}`} action={<button className="primary-button" type="button" onClick={() => askAboutFund(selectedFund)}>Ask FinPilot about this fund →</button>} />
      <div className="panel fund-detail-summary"><div><span className="eyebrow">LATEST AVAILABLE NAV</span><strong>{formatNav(selectedFund.scheme.latestNav)}</strong><span>As of {selectedFund.scheme.latestNavDate ? new Date(`${selectedFund.scheme.latestNavDate}T00:00:00`).toLocaleDateString('en-IN') : 'date unavailable'}{isStaleNav(selectedFund.scheme.latestNavDate) ? ' (stale / older than 30 days)' : ''}</span></div><div><span className="eyebrow">CATEGORY</span><strong>{selectedFund.scheme.category}</strong><span>{selectedFund.scheme.subCategory}</span></div><div><span className="eyebrow">SCHEME DETAILS</span><strong>{selectedFund.fundStructure || 'Structure unavailable'}</strong><span>ISIN: {selectedFund.scheme.isin || 'Unavailable'}</span></div><div><span className="eyebrow">AVERAGE AUM</span><strong>{formatAum(selectedFund.averageAumRupees)}</strong><span>{selectedFund.aumPeriod || 'Period unavailable'}{selectedFund.aumPeriodEnd ? ` · through ${selectedFund.aumPeriodEnd}` : ''}</span></div></div>
      <div className="panel fund-chart-panel"><div className="fund-chart-heading"><div><p className="eyebrow">HISTORICAL PERFORMANCE</p><h2>{years}-year NAV history</h2><p className="muted-inline">₹100 indexed from {activePeriod(selectedFund)?.startDate || 'the nearest available date'} to {activePeriod(selectedFund)?.endDate || 'latest NAV'}</p></div><div className="period-selector" aria-label="Performance period">{[1, 3, 5].map(item => <button type="button" key={item} className={years === item ? 'selected' : ''} onClick={() => setYears(item)}>{item}Y</button>)}</div></div>
        <FundPerformanceChart points={activePeriod(selectedFund)?.chart || []} />
        <div className="fund-metric-grid"><div><span>Fund CAGR ({years}Y)</span><strong>{formatPercent(activePeriod(selectedFund)?.fundCagrPercent)}</strong></div><div><span>Total NAV return ({years}Y)</span><strong>{formatPercent(activePeriod(selectedFund)?.fundTotalReturnPercent)}</strong></div><div><span>Historical SIP XIRR ({years}Y)</span><strong>{formatPercent(activePeriod(selectedFund)?.sipXirrPercent)}</strong></div><div><span>₹5,000/mo SIP invested / value</span><strong>{activePeriod(selectedFund)?.sipInvestedAmount == null ? 'Unavailable' : `${money(activePeriod(selectedFund)!.sipInvestedAmount!)} / ${money(activePeriod(selectedFund)!.sipValueAtEnd!)}`}</strong></div></div>
      </div>
      {selectedFund.providerMetrics && <section className="panel fund-risk-panel" aria-labelledby="fund-risk-heading">
        <div className="fund-method-heading"><div><p className="eyebrow">PROVIDER-REPORTED METRICS</p><h2 id="fund-risk-heading">Risk &amp; long-term history</h2></div><span className="fund-source-name">mfnav.in{selectedFund.providerMetrics.asOfDate ? ` · as of ${selectedFund.providerMetrics.asOfDate}` : ''}</span></div>
        <div className="fund-metric-grid">
          <div><span>Volatility ({years}Y annualized)</span><strong>{formatPercent(activeRisk(selectedFund)?.volatilityPercent)}</strong></div>
          <div><span>Max drawdown ({years}Y)</span><strong>{formatPercent(activeRisk(selectedFund)?.maxDrawdownPercent)}</strong></div>
          <div><span>Sharpe ratio ({years}Y)</span><strong>{formatRatio(activeRisk(selectedFund)?.sharpeRatio)}</strong></div>
          <div><span>Sortino ratio ({years}Y)</span><strong>{formatRatio(activeRisk(selectedFund)?.sortinoRatio)}</strong></div>
        </div>
        <div className="fund-metric-grid fund-long-cagr-grid">
          <div><span>7-year CAGR</span><strong>{formatPercent(selectedFund.providerMetrics.cagr7yPercent)}</strong></div>
          <div><span>10-year CAGR</span><strong>{formatPercent(selectedFund.providerMetrics.cagr10yPercent)}</strong></div>
          <div><span>Since inception CAGR</span><strong>{formatPercent(selectedFund.providerMetrics.cagrInceptionPercent)}</strong></div>
        </div>
        <p className="fine-print">Reported directly by mfnav.in daily_metrics (not recalculated by FinPilot). Lower volatility and smaller drawdowns still do not guarantee future stability.</p>
      </section>}
      <section className="panel fund-method-panel" aria-labelledby="fund-source-heading"><div className="fund-method-heading"><div><p className="eyebrow">DATA AND CALCULATION</p><h2 id="fund-source-heading">Source and method</h2></div><span className="fund-source-name">{selectedFund.sourceName}</span></div><div className="fund-method-grid"><section className="fund-method-card"><h3>Data source</h3><p>Published mutual fund NAV data supplied by AMFI and distributed by mfnav.in. NAV values are published after market close, not intraday.</p><dl><div><dt>Earliest NAV in source</dt><dd>{selectedFund.earliestNavDate || 'Unavailable'}</dd></div><div><dt>Scheme launch date</dt><dd>{selectedFund.launchDate || 'Unavailable'}</dd></div><div><dt>AUM reported through</dt><dd>{selectedFund.aumPeriodEnd || 'Unavailable'}</dd></div></dl><div className="source-links"><a href={selectedFund.sourceUrl} target="_blank" rel="noreferrer">Provider scheme page ↗</a><a href="https://www.amfiindia.com/net-asset-value" target="_blank" rel="noreferrer">Verify NAV on AMFI ↗</a><a href="https://mfnav.in/terms" target="_blank" rel="noreferrer">Data-use terms ↗</a><a href="https://mfnav.in/about" target="_blank" rel="noreferrer">Provider methodology ↗</a></div></section><section className="fund-method-card"><h3>How to read these figures</h3><ul className="fund-method-list">{selectedFund.methodology.map(item => <li key={item.title}><strong>{item.title}</strong><span>{item.detail}</span></li>)}</ul></section></div><p className="fund-limitations"><strong>Important:</strong> {selectedFund.limitations}</p></section>
    </>}
  </>
  if (showComparison) return <>
    <div className="research-view-bar">
      <button className="text-button research-back" type="button" onClick={closeComparison}>← Back to fund catalogue</button>
      <div className="fund-toolbar-actions">
        <div className="period-selector" aria-label="Comparison period">{[1, 3, 5].map(item => <button type="button" key={item} className={years === item ? 'selected' : ''} onClick={() => setYears(item)}>{item}Y</button>)}</div>
        <button className="secondary-button" type="button" onClick={clearSelected}>Clear &amp; exit</button>
      </div>
    </div>
    <PageHeading eyebrow="SIDE-BY-SIDE RESEARCH" title={`Compare ${selected.length} mutual-fund schemes`} description="Sourced historical performance and provider-reported risk metrics across the same time horizon. This is not a ranking." />
    {comparisonLoading && <div className="panel loading-card" role="status">Loading comparison for {selected.length} schemes…</div>}
    {comparisonError && <div className="alert error comparison-error" role="alert"><span>{comparisonError}</span><button className="secondary-button" type="button" onClick={compare}>Retry</button></div>}
    {!comparisonLoading && !comparisonError && comparison.length > 1 && <FundComparison details={comparison} years={years} formatAum={formatAum} onOpenFund={selectFund} />}
  </>
  return <>
    <PageHeading eyebrow="PRODUCT RESEARCH" title="Mutual fund research" description="Search scheme names, browse categories, and inspect sourced NAV history and return measures." />
    <div className="panel research-source-banner"><div><p className="eyebrow">MUTUAL FUND NAV DATA</p><h2>Latest published data from {catalogue?.sourceName || 'mfnav.in'}</h2><p>Updated after NAV publication; values are not intraday. Scheme examples are alphabetical and unranked. Confirm current scheme and SIP terms with the fund house.</p></div><div className="source-links"><a href="https://www.amfiindia.com/net-asset-value" target="_blank" rel="noreferrer">Official AMFI NAV ↗</a><a href="https://mfnav.in/terms" target="_blank" rel="noreferrer">Data-use terms ↗</a><a href="https://mfnav.in/about" target="_blank" rel="noreferrer">Data methodology ↗</a></div></div>
    <section className="panel fund-search-panel"><div className="fund-search-fields"><label>Search scheme or fund house<input type="search" placeholder="For example, Parag Parikh or HDFC" value={query} onChange={event => setQuery(event.target.value)} /></label><label>Category<select value={category} onChange={event => setCategory(event.target.value)}><option value="">Representative catalogue (30)</option><option value="large-cap">Large Cap</option><option value="mid-cap">Mid Cap</option><option value="small-cap">Small Cap</option><option value="flexi-cap">Flexi Cap</option><option value="index">Index Funds</option><option value="elss">ELSS – Tax Saver</option><option value="hybrid">Aggressive Hybrid</option><option value="short-term-debt">Short Term Debt</option><option value="liquid">Liquid Fund</option><option value="gold">Gold Funds</option></select></label><label>Plan<select value={plan} onChange={event => setPlan(event.target.value)}><option value="">All plans</option><option value="Direct">Direct</option><option value="Regular">Regular</option></select></label><label>Option<select value={option} onChange={event => setOption(event.target.value)}><option value="">All options</option><option value="Growth">Growth</option><option value="IDCW">IDCW</option></select></label></div><div className="fund-filter-actions"><button type="button" className={`assistant-option-pill ${isDirectGrowthPreset ? 'selected' : ''}`} onClick={() => { if (isDirectGrowthPreset) { setPlan(''); setOption('') } else { setPlan('Direct'); setOption('Growth') } }}>Direct · Growth only</button>{hasFilters && <button type="button" className="text-button" onClick={() => { setQuery(''); setCategory(''); setPlan(''); setOption(''); setPage(0) }}>Reset filters</button>}<span className="fine-print">Default view: 30 representative active Direct-Growth schemes across large, mid, and small cap (alphabetical, not a ranking).</span></div></section>
    {error && <p className="alert error" role="alert">{error}</p>}
    <div className="catalogue-toolbar"><div><h2>{hasFilters ? 'Matching schemes' : 'Representative schemes'}</h2><p className="muted-inline">{catalogue ? `${catalogue.totalItems} available · ${catalogue.sourceName}` : error ? 'Scheme data could not be loaded.' : 'Loading live scheme data…'}</p>{catalogue?.selectionNote && <p className="fine-print">{catalogue.selectionNote}</p>}</div><div className="fund-toolbar-actions">{selected.length > 0 && <button className="secondary-button" type="button" onClick={clearSelected}>Clear selection</button>}<button className="primary-button" type="button" disabled={selected.length < 2} onClick={compare}>Compare selected ({selected.length}/4)</button></div></div>
    {loading && <div className="panel loading-card" role="status">Loading mutual-fund schemes…</div>}
    <div className="catalogue-grid">{(catalogue?.items || []).map(fund => <article className="panel product-card fund-card" key={fund.schemeCode}>
      <div className="product-card-heading"><span className="status-chip">{fund.marketCapGroup || fund.subCategory}</span>{isStaleNav(fund.latestNavDate) && <span className="status-chip stale-chip">Stale NAV</span>}<label className="compare-check"><input type="checkbox" checked={selected.includes(fund.schemeCode)} onChange={() => toggle(fund.schemeCode)} aria-label={`Compare ${fund.schemeName}`} /> Compare</label></div>
      <p className="eyebrow">{fund.fundHouse}</p><button className="fund-name-button" type="button" onClick={() => selectFund(fund.schemeCode)}><h3>{fund.schemeName}</h3></button><p className="product-provider">{fund.category} · {fund.subCategory}</p>
      <dl className="product-details"><div><dt>Latest NAV</dt><dd>{formatNav(fund.latestNav)}</dd></div><div><dt>NAV date</dt><dd>{fund.latestNavDate ? new Date(`${fund.latestNavDate}T00:00:00`).toLocaleDateString('en-IN') : 'Unavailable'}</dd></div><div><dt>Plan / option</dt><dd>{fund.planType} · {fund.optionType}</dd></div></dl>
      <button className="feature-action fund-details-action" type="button" onClick={() => selectFund(fund.schemeCode)}>View performance and details <span>→</span></button>
    </article>)}</div>
    {!loading && catalogue && catalogue.items.length === 0 && <p className="empty-state panel">No schemes match these filters. Try another name or category.</p>}
    {catalogue && catalogue.totalItems > catalogue.size && <div className="catalogue-pagination"><button className="secondary-button" type="button" disabled={page === 0 || loading} onClick={() => setPage(page - 1)}>Previous</button><span>Page {page + 1} of {Math.ceil(catalogue.totalItems / catalogue.size)}</span><button className="secondary-button" type="button" disabled={(page + 1) * catalogue.size >= catalogue.totalItems || loading} onClick={() => setPage(page + 1)}>Next</button></div>}
    {selected.length > 0 && <div className="sticky-compare-bar" role="region" aria-label="Selected schemes for comparison">
      <span><strong>{selected.length}/4</strong> selected {selected.length < 2 ? '· pick at least 2 to compare' : '· ready to compare'}</span>
      <div className="fund-toolbar-actions">
        <button className="secondary-button" type="button" onClick={clearSelected}>Clear</button>
        <button className="primary-button" type="button" disabled={selected.length < 2} onClick={compare}>Compare selected →</button>
      </div>
    </div>}
  </>
}

function FundPerformanceChart({ points }: { points: FundPerformance['chart'] }) {
  const [activeIndex, setActiveIndex] = useState<number | null>(null)
  if (points.length < 2) return <div className="fund-chart-empty">Historical NAV history is unavailable for this period for this scheme.</div>
  const values = points.map(point => Number(point.indexedNav)); const low = Math.min(...values); const high = Math.max(...values); const span = high - low || 1
  const plotted = points.map((point, index) => ({ point, x: 24 + index * 652 / (points.length - 1), y: 206 - (Number(point.indexedNav) - low) * 174 / span }))
  const coordinates = plotted.map(({ x, y }) => `${x.toFixed(1)},${y.toFixed(1)}`).join(' ')
  const selectNearest = (event: ReactPointerEvent<SVGSVGElement>) => { const bounds = event.currentTarget.getBoundingClientRect(); const x = (event.clientX - bounds.left) * 700 / bounds.width; setActiveIndex(plotted.reduce((closest, item, index) => Math.abs(item.x - x) < Math.abs(plotted[closest].x - x) ? index : closest, 0)) }
  const active = activeIndex == null ? null : plotted[activeIndex]
  const tooltipX = active ? Math.min(496, Math.max(24, active.x + 12)) : 0
  const tooltipY = active ? Math.max(38, active.y - 42) : 0
  return <div className="fund-chart-wrap"><svg className="fund-chart" viewBox="0 0 700 240" role="img" aria-label={`Indexed NAV chart from ${points[0].date} to ${points[points.length - 1].date}`} onPointerMove={selectNearest} onPointerLeave={() => setActiveIndex(null)} onFocus={event => { if (event.target instanceof SVGCircleElement) { const index = Number(event.target.dataset.index); if (!Number.isNaN(index)) setActiveIndex(index) } }}><line x1="24" y1="32" x2="676" y2="32" /><line x1="24" y1="119" x2="676" y2="119" /><line x1="24" y1="206" x2="676" y2="206" /><polyline points={coordinates} /><text x="24" y="228">{points[0].date}</text><text x="676" y="228" textAnchor="end">{points[points.length - 1].date}</text><text x="28" y="25">{high.toFixed(0)}</text><text x="28" y="112">{((low + high) / 2).toFixed(0)}</text><text x="28" y="199">{low.toFixed(0)}</text>{plotted.map(({ point, x, y }, index) => <circle key={point.date} className={`fund-chart-point ${index === activeIndex ? 'active' : ''}`} cx={x} cy={y} r={index === activeIndex ? 5 : 3} tabIndex={0} role="button" data-index={index} aria-label={`${point.date}: indexed value ₹${Number(point.indexedNav).toFixed(2)}, NAV ₹${Number(point.nav).toFixed(4)}`} onFocus={() => setActiveIndex(index)} onPointerEnter={() => setActiveIndex(index)}><title>{`${point.date} · Index ₹${Number(point.indexedNav).toFixed(2)} · NAV ₹${Number(point.nav).toFixed(4)}`}</title></circle>)}{active && <g className="fund-chart-tooltip" aria-hidden="true"><line x1={active.x} y1="32" x2={active.x} y2="206" /><circle cx={active.x} cy={active.y} r="5" /><rect x={tooltipX} y={tooltipY} width="180" height="38" rx="6" /><text x={tooltipX + 7} y={tooltipY + 14}>{active.point.date}</text><text x={tooltipX + 7} y={tooltipY + 29}>Index ₹{Number(active.point.indexedNav).toFixed(2)} · NAV ₹{Number(active.point.nav).toFixed(4)}</text></g>}</svg><p className="fine-print">Hover or focus a point to see its date, indexed value, and NAV. The indexed series starts at ₹100. Past performance does not predict future returns.</p></div>
}

function FundComparison({ details, years, formatAum, onOpenFund }: { details: FundDetail[]; years: number; formatAum: (value: string | null | undefined) => string; onOpenFund: (code: string) => void }) {
  const cagrFor = (detail: FundDetail, y: number) => { const value = detail.performance.find(period => period.years === y)?.fundCagrPercent; return value == null ? 'Unavailable' : `${Number(value).toFixed(2)}%` }
  return <div className="panel comparison-panel"><div className="section-heading"><div><p className="eyebrow">SIDE BY SIDE</p><h2>Scheme comparison · {years}-year view</h2></div></div><div className="comparison-scroll"><table><thead><tr><th scope="col">Measure</th>{details.map(detail => <th scope="col" key={detail.scheme.schemeCode}><button type="button" className="fund-name-button comparison-fund-link" onClick={() => onOpenFund(detail.scheme.schemeCode)}>{detail.scheme.schemeName}</button><small>{detail.scheme.fundHouse} · Code {detail.scheme.schemeCode}</small></th>)}</tr></thead><tbody>{[
    ['Category', (detail: FundDetail) => detail.scheme.subCategory],
    ['Plan / option', (detail: FundDetail) => `${detail.scheme.planType} · ${detail.scheme.optionType}`],
    ['Structure', (detail: FundDetail) => detail.fundStructure || 'Unavailable'],
    ['Latest NAV (date)', (detail: FundDetail) => `${formatNav(detail.scheme.latestNav)}${detail.scheme.latestNavDate ? ` (${detail.scheme.latestNavDate})` : ''}`],
    ['Average AUM', (detail: FundDetail) => formatAum(detail.averageAumRupees)],
    ['Launch date', (detail: FundDetail) => detail.launchDate || 'Unavailable'],
    ['1Y Fund CAGR', (detail: FundDetail) => cagrFor(detail, 1)],
    ['3Y Fund CAGR', (detail: FundDetail) => cagrFor(detail, 3)],
    ['5Y Fund CAGR', (detail: FundDetail) => cagrFor(detail, 5)],
    ['7Y CAGR (mfnav)', (detail: FundDetail) => detail.providerMetrics?.cagr7yPercent == null ? 'Unavailable' : `${Number(detail.providerMetrics.cagr7yPercent).toFixed(2)}%`],
    ['10Y CAGR (mfnav)', (detail: FundDetail) => detail.providerMetrics?.cagr10yPercent == null ? 'Unavailable' : `${Number(detail.providerMetrics.cagr10yPercent).toFixed(2)}%`],
    [`${years}Y Volatility (mfnav)`, (detail: FundDetail) => { const v = detail.providerMetrics?.riskPeriods?.find(p => p.years === years)?.volatilityPercent; return v == null ? 'Unavailable' : `${Number(v).toFixed(2)}%` }],
    [`${years}Y Max Drawdown (mfnav)`, (detail: FundDetail) => { const v = detail.providerMetrics?.riskPeriods?.find(p => p.years === years)?.maxDrawdownPercent; return v == null ? 'Unavailable' : `${Number(v).toFixed(2)}%` }],
    [`${years}Y Historical SIP XIRR`, (detail: FundDetail) => { const value = detail.performance.find(period => period.years === years)?.sipXirrPercent; return value == null ? 'Unavailable' : `${Number(value).toFixed(2)}%` }],
    [`${years}Y ₹5k/mo SIP`, (detail: FundDetail) => { const p = detail.performance.find(period => period.years === years); return p?.sipInvestedAmount == null || p?.sipValueAtEnd == null ? 'Unavailable' : `${money(p.sipInvestedAmount)} → ${money(p.sipValueAtEnd)}` }],
  ].map(([label, value]) => <tr key={String(label)}><th scope="row">{String(label)}</th>{details.map(detail => <td key={detail.scheme.schemeCode}>{(value as (item: FundDetail) => string)(detail)}</td>)}</tr>)}<tr><th scope="row">Verify links</th>{details.map(detail => <td key={detail.scheme.schemeCode}><a href={detail.sourceUrl} target="_blank" rel="noreferrer">mfnav ↗</a> · <a href="https://www.amfiindia.com/net-asset-value" target="_blank" rel="noreferrer">AMFI ↗</a></td>)}</tr></tbody></table></div><p className="muted comparison-limits">Comparison presents sourced historical measures side by side using the same periods. It does not rank schemes or forecast outcomes. Verify current terms and NAV on AMFI or with the fund house.</p></div>
}

function CardHeading({ number, title, description }: { number: string; title: string; description: string }) { return <div className="card-heading"><div><p className="eyebrow">{number}</p><h2>{title}</h2><p className="card-description">{description}</p></div><span className="card-heading-mark">↗</span></div> }
function Metric({ label, value, hint, icon }: { label: string; value: string; hint: string; icon: string }) { return <article className="metric-card panel"><span className="metric-icon">{icon}</span><span className="metric-label">{label}</span><strong>{value}</strong><small>{hint}</small></article> }
function FeatureCard({ icon, title, text, tone, action, onClick }: { icon: string; title: string; text: string; tone: string; action: string; onClick: () => void }) { return <article className="feature-card panel"><span className={`feature-icon ${tone}`}>{icon}</span><div className="feature-copy"><h3>{title}</h3><p>{text}</p></div><button className="feature-action" onClick={onClick}>{action}<span>→</span></button></article> }
function GoalList({ goals, editGoal, deleteGoal, onPlanGoal, compact = false, readOnly = false }: { goals: Goal[]; editGoal: (goal: Goal) => void; deleteGoal: (id: string) => void; onPlanGoal?: (goal: Goal) => void; compact?: boolean; readOnly?: boolean }) {
  if (goals.length === 0) return <div className="empty-panel"><span>◎</span><strong>No goals saved yet</strong><p>Create a goal above to keep your plan in view.</p></div>
  return <div className={`goal-list ${compact ? 'compact' : ''}`}>{goals.map(goal => <article className="goal-item" key={goal.id}><div className="goal-item-main"><span className={`priority priority-${goal.priority.toLowerCase()}`}>{goal.priority}</span><h3>{goal.title}</h3><p>{money(goal.targetAmount)} <span>·</span> by {new Date(`${goal.targetDate}T00:00:00`).toLocaleDateString('en-IN')}</p></div>{!readOnly && <div className="goal-actions">{onPlanGoal && <button className="text-button" type="button" onClick={() => onPlanGoal(goal)}>Plan →</button>}<button className="text-button" type="button" onClick={() => editGoal(goal)}>Edit</button><button className="text-button danger-button" type="button" onClick={() => deleteGoal(goal.id)}>Delete</button></div>}</article>)}</div>
}
function GoalScenarioForm({ scenario, setScenario, calculating, onCalculate }: { scenario: { targetAmount: string; currentSavings: string; monthlyContribution: string; months: string }; setScenario: (value: { targetAmount: string; currentSavings: string; monthlyContribution: string; months: string }) => void; calculating: boolean; onCalculate: () => void }) {
  return <form className="scenario-form-content" onSubmit={event => { event.preventDefault(); onCalculate() }}>
    <SliderMoneyField label="Target amount" value={scenario.targetAmount} onChange={value => setScenario({ ...scenario, targetAmount: value })} min={10000} max={5000000} step={10000} minLabel="₹10k" maxLabel="₹50L" />
    <SliderMoneyField label="Savings for this goal" value={scenario.currentSavings} onChange={value => setScenario({ ...scenario, currentSavings: value })} min={0} max={2000000} step={5000} minLabel="₹0" maxLabel="₹20L" />
    <div className="form-grid slider-grid-pair">
      <SliderMoneyField label="Monthly contribution" value={scenario.monthlyContribution} onChange={value => setScenario({ ...scenario, monthlyContribution: value })} min={0} max={100000} step={1000} minLabel="₹0" maxLabel="₹1L" />
      <SliderNumberField label="Months" value={scenario.months} onChange={value => setScenario({ ...scenario, months: value })} min={1} max={1200} sliderMax={240} step={1} minLabel="1m" maxLabel="20y" />
    </div>
    <button className="primary-button" disabled={calculating}>{calculating ? 'Calculating…' : 'Calculate timeline'}</button>
  </form>
}
function MoneyField({ label, value, onChange }: { label: string; value: string; onChange: (value: string) => void }) { return <label>{label} (₹)<input type="number" min="0" step="0.01" inputMode="decimal" required value={value} onChange={event => onChange(event.target.value)} /></label> }
function statusTitle(status: string) { return ({ NEGATIVE_SURPLUS: 'Let’s review your monthly cash flow', BUILDING_RESERVES: 'You’re building your financial buffer', POSITIVE_SURPLUS: 'You have room to plan ahead' } as Record<string, string>)[status] || 'Your financial snapshot is ready' }
export default App

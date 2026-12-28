import '@testing-library/jest-dom/vitest'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import App from '../src/App'

const mockProfile = {
  fullName: 'Asha',
  preferredName: 'Asha',
  city: 'Pune',
  state: 'Maharashtra',
  ageRange: 'AGE_25_34',
  companyName: 'FinLabs',
  jobTitle: 'Analyst',
  industry: 'Tech',
  dependentsCount: 0,
  monthlyIncome: '80000',
  monthlyExpenses: '15000',
  savingsBalance: '40000',
  liabilitiesBalance: '500000',
  monthlyObligations: '30000',
  employmentType: 'FULL_TIME',
}

const mockGoals = [
  { id: 'g-1', title: 'Emergency fund', targetAmount: '300000', targetDate: '2027-12-31', priority: 'HIGH' },
]

const mockSummary = {
  monthlySurplus: '35000',
  savingsRatePercent: '43.75',
  monthlyObligations: '30000',
  netWorth: '-460000',
  emergencyTargetMonths: 6,
  emergencyFundTarget: '90000',
  emergencyFundGap: '50000',
  emergencyCoverageMonths: '2.67',
  healthStatus: 'BUILDING_RESERVES',
  assumptions: 'Test assumptions.',
}

const mockFds = [
  { id: 'fd-1', type: 'FIXED_DEPOSIT', name: 'ICICI Bank', amount: '100000', frequency: 'ONE_TIME', annualRatePercent: '6.5', tenureMonths: 24, startDate: '2025-01-01' },
]

const mockSips = [
  { id: 'sip-1', type: 'SIP', name: 'Parag Parikh Flexi Cap Fund', amount: '5000', frequency: 'MONTHLY', annualRatePercent: null, tenureMonths: null, startDate: '2025-01-01' },
]

const fundA = {
  schemeCode: '122639',
  schemeName: 'Parag Parikh Flexi Cap Fund - Direct Plan - Growth',
  fundHouse: 'PPFAS Mutual Fund',
  planType: 'Direct',
  optionType: 'Growth',
  isin: 'INF879O01027',
  category: 'Equity Scheme',
  subCategory: 'Flexi Cap Fund',
  marketCapGroup: 'Flexi Cap Fund',
  latestNav: '95.6431',
  latestNavDate: '2026-12-24',
  dormant: false,
}

const fundB = {
  schemeCode: '118778',
  schemeName: 'Nippon India Small Cap Fund - Direct Plan Growth Plan - Growth Option',
  fundHouse: 'Nippon India Mutual Fund',
  planType: 'Direct',
  optionType: 'Growth',
  isin: 'INF204K01K15',
  category: 'Equity Scheme',
  subCategory: 'Small Cap Fund',
  marketCapGroup: 'Small Cap Fund',
  latestNav: '204.8225',
  latestNavDate: '2026-12-24',
  dormant: false,
}

function makeDetail(scheme: typeof fundA) {
  return {
    scheme,
    fundStructure: 'Open Ended',
    earliestNavDate: '2013-05-28',
    launchDate: '2013-05-13',
    averageAumRupees: '985446133000',
    aumPeriod: 'Jul - Sep 2026',
    aumPeriodEnd: '2026-09-30',
    performance: [1, 3, 5].map(years => ({
      years,
      startDate: '2021-12-24',
      endDate: '2026-12-24',
      fundCagrPercent: String(10 + years),
      fundTotalReturnPercent: String(10 * years),
      sipXirrPercent: String(11 + years),
      sipInvestedAmount: String(60000 * years),
      sipValueAtEnd: String(80000 * years),
      chart: [
        { date: '2021-12-24', indexedNav: '100', nav: '50' },
        { date: '2026-12-24', indexedNav: '160', nav: '80' },
      ],
    })),
    sourceName: 'mfnav.in · NAV data from AMFI',
    sourceUrl: `https://mfnav.in/html/fund/${scheme.schemeCode}`,
    methodology: [{ title: 'Fund return', detail: 'NAV-only annualized return.' }],
    limitations: 'Historical data only.',
    providerMetrics: {
      asOfDate: '2026-12-24',
      cagr7yPercent: '19.40',
      cagr10yPercent: '18.01',
      cagrInceptionPercent: '18.10',
      riskPeriods: [
        { years: 1, volatilityPercent: '10.06', maxDrawdownPercent: '-10.58', sharpeRatio: '-0.69', sortinoRatio: '0.05' },
        { years: 3, volatilityPercent: '10.00', maxDrawdownPercent: '-10.98', sharpeRatio: '0.39', sortinoRatio: '1.63' },
        { years: 5, volatilityPercent: '11.29', maxDrawdownPercent: '-17.49', sharpeRatio: '0.45', sortinoRatio: '1.57' },
      ],
    },
  }
}

function jsonResponse(body: unknown, status = 200) {
  return Promise.resolve(new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } }))
}

describe('FinPilot AI cross-page UX flows', () => {
  let scrollToSpy: ReturnType<typeof vi.fn>
  let scrollIntoViewSpy: ReturnType<typeof vi.fn>

  beforeEach(() => {
    window.location.hash = '#/overview'

    scrollToSpy = vi.fn()
    scrollIntoViewSpy = vi.fn()
    Object.defineProperty(window, 'scrollTo', { value: scrollToSpy, writable: true, configurable: true })
    Element.prototype.scrollIntoView = scrollIntoViewSpy as unknown as typeof Element.prototype.scrollIntoView

    vi.stubGlobal('fetch', vi.fn((input: string | URL | Request) => {
      const url = typeof input === 'string' ? input : input instanceof URL ? input.toString() : input.url
      if (url.endsWith('/api/v1/auth/me')) return jsonResponse({ id: 'u-1', email: 'asha@example.com' })
      if (url.endsWith('/api/v1/auth/logout')) return Promise.resolve(new Response(null, { status: 204 }))
      if (url.endsWith('/api/v1/profile')) return jsonResponse(mockProfile)
      if (url.endsWith('/api/v1/goals')) return jsonResponse(mockGoals)
      if (url.endsWith('/api/v1/financial/summary')) return jsonResponse(mockSummary)
      if (url.includes('/api/v1/investments?type=FIXED_DEPOSIT')) return jsonResponse(mockFds)
      if (url.includes('/api/v1/investments?type=SIP')) return jsonResponse(mockSips)
      if (url.includes('/api/v1/research/funds?')) {
        return jsonResponse({
          items: [fundA, fundB],
          page: url.includes('page=1') ? 1 : 0,
          size: 30,
          totalItems: 35,
          sourceName: 'mfnav.in · NAV data from AMFI',
          sourceTermsUrl: 'https://mfnav.in/terms',
          selectionNote: 'Alphabetical unranked selection.',
        })
      }
      if (url.endsWith('/api/v1/research/funds/122639')) return jsonResponse(makeDetail(fundA))
      if (url.endsWith('/api/v1/research/funds/118778')) return jsonResponse(makeDetail(fundB))
      if (url.endsWith('/api/v1/financial/goal-projection')) {
        return jsonResponse({
          targetAmount: '100000.00',
          projectedBalance: '80000.00',
          remainingGap: '20000.00',
          requiredMonthlyContribution: '4166.67',
          monthsToTarget: 20,
          feasible: false,
          assumptions: 'No investment return assumed.',
        })
      }
      if (url.endsWith('/api/v1/financial/fd-scenario')) {
        return jsonResponse({ maturityAmount: '106398.00', interestEarned: '6398.00', assumptions: 'Quarterly compounding.' })
      }
      if (url.endsWith('/api/v1/financial/sip-scenario')) {
        return jsonResponse({
          monthlyContribution: '5000.00',
          annualRatePercent: '12.00',
          tenureMonths: 120,
          investedAmount: '600000.00',
          estimatedValue: '1150193.45',
          estimatedGain: '550193.45',
          assumptions: 'Hypothetical monthly compounding.',
        })
      }
      if (url.endsWith('/api/v1/assistant/copilot')) {
        return jsonResponse({
          conversationId: 'copilot-1',
          answer: 'Quarterly compounding adds interest every 3 months so later quarters earn interest on prior interest.',
          sources: [],
          warnings: ['Quick guidance only — not investment advice or guaranteed returns.'],
          run: { runId: 'crun-1', model: 'test-model', toolsUsed: [], durationMillis: 28 },
        })
      }
      if (url.endsWith('/api/v1/assistant')) {
        return jsonResponse({
          conversationId: 'conv-1',
          answer: '## Sample Plan\n\nHere is your plan.',
          assumptions: ['Sample assumption'],
          sources: ['FinPilot profile'],
          warnings: ['Decision support only.'],
          clarificationQuestion: null,
          researchExamples: [],
          followUpQuestions: [],
          run: { runId: 'run-1', model: 'test-model', toolsUsed: ['getFinancialSummary'], durationMillis: 42 },
        })
      }
      return jsonResponse({}, 404)
    }))
  })

  afterEach(() => {
    cleanup()
    sessionStorage.clear()
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('opens dedicated comparison view at top on Compare click, switches periods, opens fund detail, returns to comparison, and clears cleanly', async () => {
    render(<App />)
    await screen.findByText(/A clearer view of your money/i)

    fireEvent.click(screen.getByRole('button', { name: /Product research/i }))
    await screen.findByText(fundA.schemeName)

    scrollToSpy.mockClear()
    fireEvent.click(screen.getByLabelText(`Compare ${fundA.schemeName}`))
    fireEvent.click(screen.getByLabelText(`Compare ${fundB.schemeName}`))

    const compareBar = screen.getByRole('region', { name: /Selected schemes for comparison/i })
    expect(within(compareBar).getByText(/ready to compare/i)).toBeInTheDocument()

    fireEvent.click(within(compareBar).getByRole('button', { name: /Compare selected/i }))
    expect(scrollToSpy).toHaveBeenCalledWith({ top: 0, behavior: 'smooth' })
    await screen.findByRole('heading', { name: /Compare 2 mutual-fund schemes/i })
    await screen.findByRole('heading', { name: /Scheme comparison · 5-year view/i })

    // Switch horizon directly inside Comparison view
    fireEvent.click(screen.getByRole('button', { name: '1Y' }))
    expect(screen.getByRole('heading', { name: /Scheme comparison · 1-year view/i })).toBeInTheDocument()

    // Click fund name in comparison header -> detail view -> Back to comparison
    scrollToSpy.mockClear()
    fireEvent.click(screen.getByRole('button', { name: fundA.schemeName }))
    expect(scrollToSpy).toHaveBeenCalledWith({ top: 0, behavior: 'smooth' })
    await screen.findByRole('heading', { name: /Risk & long-term history/i })
    expect(screen.getByText('19.40%')).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: /← Back to comparison/i }))
    await screen.findByRole('heading', { name: /Compare 2 mutual-fund schemes/i })

    // Clear & exit returns to catalogue with no selections
    fireEvent.click(screen.getByRole('button', { name: /Clear & exit/i }))
    await screen.findByText(fundA.schemeName)
    expect(screen.queryByRole('region', { name: /Selected schemes for comparison/i })).not.toBeInTheDocument()
  })

  it('scrolls to top on pagination and prefills Assistant when clicking Ask FinPilot about this fund', async () => {
    render(<App />)
    await screen.findByText(/A clearer view of your money/i)
    fireEvent.click(screen.getByRole('button', { name: /Product research/i }))
    await screen.findByText(fundA.schemeName)

    scrollToSpy.mockClear()
    fireEvent.click(screen.getByRole('button', { name: 'Next' }))
    expect(scrollToSpy).toHaveBeenCalledWith({ top: 0, behavior: 'smooth' })

    await screen.findByText(fundA.schemeName)
    fireEvent.click(screen.getByRole('button', { name: fundA.schemeName }))
    await screen.findByRole('button', { name: /Ask FinPilot about this fund/i })
    fireEvent.click(screen.getByRole('button', { name: /Ask FinPilot about this fund/i }))

    const textarea = await screen.findByLabelText<HTMLTextAreaElement>(/What would you like to understand/i)
    expect(textarea.value).toContain('122639')
    expect(textarea).toHaveFocus()
  })

  it('fixes Goal Planner Step 3 reference, jumps straight to Profile goals section, focuses edit forms, and provides dismissible sticky alerts', async () => {
    render(<App />)
    await screen.findByText(/A clearer view of your money/i)

    // Goal Planner -> Profile Step 3
    fireEvent.click(screen.getByRole('button', { name: /Goal planner/i }))
    expect(await screen.findByText(/Targets from Step 3 of your profile/i)).toBeInTheDocument()
    scrollIntoViewSpy.mockClear()
    fireEvent.click(screen.getByRole('button', { name: /Manage goals/i }))
    await waitFor(() => expect(scrollIntoViewSpy).toHaveBeenCalled())

    // Profile Save -> sticky dismissible success alert
    const saveButtons = await screen.findAllByRole('button', { name: 'Save profile' })
    fireEvent.click(saveButtons[0])
    const alert = await screen.findByRole('status')
    expect(alert).toHaveTextContent('Your profile is saved.')
    fireEvent.click(screen.getByRole('button', { name: 'Dismiss message' }))
    expect(screen.queryByText('Your profile is saved.')).not.toBeInTheDocument()

    // Goal Edit focuses input and scrolls
    scrollIntoViewSpy.mockClear()
    fireEvent.click(screen.getByRole('button', { name: 'Edit' }))
    await waitFor(() => expect(scrollIntoViewSpy).toHaveBeenCalled())
    expect(screen.getByLabelText('Goal name')).toHaveFocus()

    // FD calculator scrolls result into view & Edit focuses Bank name
    fireEvent.click(screen.getByRole('button', { name: /FD calculator/i }))
    scrollIntoViewSpy.mockClear()
    fireEvent.click(await screen.findByRole('button', { name: 'Calculate estimate' }))
    await screen.findByText(/Maturity:/i)
    await waitFor(() => expect(scrollIntoViewSpy).toHaveBeenCalledWith({ behavior: 'smooth', block: 'nearest' }))

    scrollIntoViewSpy.mockClear()
    fireEvent.click(screen.getByRole('button', { name: 'Edit' }))
    await waitFor(() => expect(scrollIntoViewSpy).toHaveBeenCalledWith({ behavior: 'smooth', block: 'start' }))
    expect(screen.getByLabelText('Bank name')).toHaveFocus()

    // SIP Edit focuses Fund or scheme name
    fireEvent.click(screen.getByRole('button', { name: /SIP planner/i }))
    scrollIntoViewSpy.mockClear()
    fireEvent.click(await screen.findByRole('button', { name: 'Edit' }))
    await waitFor(() => expect(scrollIntoViewSpy).toHaveBeenCalledWith({ behavior: 'smooth', block: 'start' }))
    expect(screen.getByLabelText('Fund or scheme name')).toHaveFocus()
  })

  it('scrolls to the start of the new Assistant response instead of the bottom textarea', async () => {
    render(<App />)
    await screen.findByText(/A clearer view of your money/i)
    fireEvent.click(screen.getByRole('button', { name: /Assistant/i }))

    const textarea = await screen.findByLabelText(/What would you like to understand/i)
    fireEvent.change(textarea, { target: { value: 'Build my plan' } })
    scrollIntoViewSpy.mockClear()
    fireEvent.click(screen.getByRole('button', { name: 'Ask FinPilot' }))

    await screen.findByText(/Sample Plan/i)
    await waitFor(() => expect(scrollIntoViewSpy).toHaveBeenCalledWith({ behavior: 'smooth', block: 'start' }))
    expect(scrollIntoViewSpy).not.toHaveBeenCalledWith({ behavior: 'smooth', block: 'end' })
  })

  it('renders interactive radial gauges with hover highlights, presets, and live API slider updates across Goal, FD, and SIP calculators', async () => {
    render(<App />)
    await screen.findByText(/A clearer view of your money/i)

    // Goal Planner gauge + hover breakdown + slider update
    fireEvent.click(screen.getByRole('button', { name: /Goal planner/i }))
    await screen.findByText('GOAL PROGRESS')
    const gapButton = (await screen.findAllByRole('button', { name: /Remaining gap/i }))[0]
    fireEvent.pointerEnter(gapButton)
    expect(await screen.findByText(/Remaining gap \(20\.0%\)/i)).toBeInTheDocument()
    fireEvent.pointerLeave(gapButton)

    const targetSlider = screen.getByLabelText('Target amount slider')
    fireEvent.change(targetSlider, { target: { value: '250000' } })
    expect(screen.getByLabelText(/Target amount \(₹\)/i)).toHaveValue(250000)

    // FD Calculator gauge + quick preset + hover interest segment
    fireEvent.click(screen.getByRole('button', { name: /FD calculator/i }))
    await screen.findByText('FD MATURITY BREAKDOWN')
    fireEvent.click(screen.getByRole('button', { name: '7.5%' }))
    expect(screen.getByLabelText('Annual rate (%)')).toHaveValue(7.5)
    const interestBtn = (await screen.findAllByRole('button', { name: /Estimated interest/i }))[0]
    fireEvent.pointerEnter(interestBtn)
    expect(await screen.findByText(/Estimated interest \(6\.0%\)/i)).toBeInTheDocument()

    // SIP Planner gauge + illustrative preset + hover gain segment
    fireEvent.click(screen.getByRole('button', { name: /SIP planner/i }))
    await screen.findByText('SIP GROWTH PROJECTION')
    fireEvent.click(screen.getByRole('button', { name: '15% p.a. (illustrative)' }))
    expect(screen.getByLabelText('Hypothetical annual return (%)')).toHaveValue(15)
    const gainBtn = (await screen.findAllByRole('button', { name: /Hypothetical gain/i }))[0]
    fireEvent.pointerEnter(gainBtn)
    expect(await screen.findByText(/Hypothetical gain \(47\.8%\)/i)).toBeInTheDocument()
  })

  it('renders enhanced My Profile hero, completeness ring, clickable stepper, API snapshot card, quick goal ideas, and Plan handoff', async () => {
    render(<App />)
    await screen.findByText(/A clearer view of your money/i)

    fireEvent.click(screen.getByRole('button', { name: /My profile/i }))
    expect(await screen.findByLabelText(/Profile completeness 100 percent/i)).toBeInTheDocument()
    expect(screen.getByText(/3\/3 steps ready/i)).toBeInTheDocument()
    expect(screen.getByText(/SAVED SNAPSHOT \(API\)/i)).toBeInTheDocument()
    expect(screen.getByText('43.75%')).toBeInTheDocument()

    // Interactive stepper jumps directly to section
    scrollIntoViewSpy.mockClear()
    const stepper = screen.getByRole('navigation', { name: /Profile sections/i })
    fireEvent.click(within(stepper).getByRole('button', { name: /Your goals/i }))
    expect(scrollIntoViewSpy).toHaveBeenCalledWith({ behavior: 'smooth', block: 'start' })

    // Quick goal idea pill populates Goal name input
    fireEvent.click(screen.getByRole('button', { name: 'Car purchase' }))
    expect(screen.getByLabelText('Goal name')).toHaveValue('Car purchase')

    // Plan -> hands off saved goal target directly into Goal Planner
    fireEvent.click(screen.getByRole('button', { name: 'Plan →' }))
    await screen.findByText('GOAL PROGRESS')
    expect(screen.getByLabelText(/Target amount \(₹\)/i)).toHaveValue(300000)
  })

  it('opens Finn side drawer with screen-aware context, answers without leaving the screen, hides on Assistant page, and escalates cleanly', async () => {
    render(<App />)
    await screen.findByText(/A clearer view of your money/i)

    // Available on FD calculator with FD-specific chips & live snapshot
    fireEvent.click(screen.getByRole('button', { name: /FD calculator/i }))
    await screen.findByText('FD MATURITY BREAKDOWN')
    fireEvent.click(screen.getByRole('button', { name: /Open Finn/i }))
    expect(await screen.findByRole('dialog', { name: 'Finn' })).toBeInTheDocument()
    expect(screen.getByText(/FD principal/i)).toBeInTheDocument()

    // Click contextual starter chip -> gets answer while staying on FD calculator
    fireEvent.click(screen.getByRole('button', { name: 'Explain quarterly compounding here' }))
    expect(await screen.findByText(/Quarterly compounding adds interest every 3 months/i)).toBeInTheDocument()
    expect(screen.getByText('FD MATURITY BREAKDOWN')).toBeInTheDocument()

    // Escalate straight to full strategic Assistant with the question prefilled
    fireEvent.click(screen.getByRole('button', { name: /Open full Assistant/i }))
    const textarea = await screen.findByLabelText<HTMLTextAreaElement>(/What would you like to understand/i)
    expect(textarea.value).toBe('Explain quarterly compounding here')

    // Floating Finn trigger is hidden on the full Assistant page (no duplicate chat!)
    expect(screen.queryByRole('button', { name: /Open Finn/i })).not.toBeInTheDocument()
  })
})

import '@testing-library/jest-dom/vitest'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import App from '../src/App'
import { LinkedText, MarkdownContent } from '../src/MarkdownContent'

function jsonResponse(body: unknown, status = 200) {
  return Promise.resolve(new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } }))
}

const baseProfile = {
  fullName: 'Test User', preferredName: 'Test', city: 'Pune', state: 'Maharashtra', ageRange: 'AGE_25_34',
  companyName: '', jobTitle: '', industry: '', dependentsCount: 0,
  monthlyIncome: '50000', monthlyExpenses: '20000', savingsBalance: '50000',
  liabilitiesBalance: '0', monthlyObligations: '0', employmentType: 'FULL_TIME',
}

const baseSummary = {
  monthlySurplus: '30000', savingsRatePercent: '60.00', monthlyObligations: '0', netWorth: '50000',
  emergencyTargetMonths: 6, emergencyFundTarget: '120000', emergencyFundGap: '70000',
  emergencyCoverageMonths: '2.50', healthStatus: 'BUILDING_RESERVES', assumptions: 'Test.',
}

const fundA = {
  schemeCode: '122639', schemeName: 'Parag Parikh Flexi Cap Fund - Direct Plan - Growth',
  fundHouse: 'PPFAS Mutual Fund', planType: 'Direct', optionType: 'Growth', isin: 'INF879O01027',
  category: 'Equity Scheme', subCategory: 'Flexi Cap Fund', marketCapGroup: 'Flexi Cap Fund',
  latestNav: '95.64', latestNavDate: '2026-12-24', dormant: false,
}
const fundB = {
  schemeCode: '118778', schemeName: 'Nippon India Small Cap Fund - Direct Plan Growth Plan - Growth Option',
  fundHouse: 'Nippon India Mutual Fund', planType: 'Direct', optionType: 'Growth', isin: 'INF204K01K15',
  category: 'Equity Scheme', subCategory: 'Small Cap Fund', marketCapGroup: 'Small Cap Fund',
  latestNav: '204.82', latestNavDate: '2026-12-24', dormant: false,
}

function makeDetail(scheme: typeof fundA) {
  return {
    scheme, fundStructure: 'Open Ended', earliestNavDate: '2013-05-28', launchDate: '2013-05-13',
    averageAumRupees: '985446133000', aumPeriod: 'Jul - Sep 2026', aumPeriodEnd: '2026-09-30',
    performance: [1, 3, 5].map(years => ({
      years, startDate: '2021-12-24', endDate: '2026-12-24', fundCagrPercent: '12.00',
      fundTotalReturnPercent: '20.00', sipXirrPercent: '13.00', sipInvestedAmount: '60000',
      sipValueAtEnd: '70000', chart: [],
    })),
    sourceName: 'mfnav.in · NAV data from AMFI', sourceUrl: `https://mfnav.in/html/fund/${scheme.schemeCode}`,
    methodology: [], limitations: 'Historical only.', providerMetrics: null,
  }
}

function urlOf(input: string | URL | Request) {
  return typeof input === 'string' ? input : input instanceof URL ? input.toString() : input.url
}

describe('Deployment readiness checks', () => {
  beforeEach(() => {
    window.location.hash = '#/overview'
    Object.defineProperty(window, 'scrollTo', { value: vi.fn(), writable: true, configurable: true })
    Element.prototype.scrollIntoView = vi.fn()
  })

  afterEach(() => {
    cleanup()
    sessionStorage.clear()
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('neutralizes XSS payloads, javascript: links, and raw HTML in MarkdownContent and LinkedText', () => {
    const hostile = [
      '## Safe Heading',
      '[Click me](javascript:alert(1))',
      '[Real link](https://www.amfiindia.com/net-asset-value)',
      '<script>alert("xss")</script>',
      '<img src=x onerror=alert(1)>',
    ].join('\n\n')

    const { container } = render(
      <div>
        <MarkdownContent text={hostile} />
        <LinkedText text="Visit javascript:alert(1) or https://investor.sebi.gov.in/ for info." />
      </div>,
    )

    expect(container.querySelector('script')).toBeNull()
    expect(container.querySelector('img')).toBeNull()
    const links = Array.from(container.querySelectorAll('a'))
    expect(links.every(a => a.getAttribute('href')?.startsWith('https://'))).toBe(true)
    expect(links.some(a => a.getAttribute('href') === 'https://www.amfiindia.com/net-asset-value')).toBe(true)
    expect(links.some(a => a.getAttribute('href') === 'https://investor.sebi.gov.in/')).toBe(true)
    expect(links.every(a => a.getAttribute('rel') === 'noreferrer')).toBe(true)
  })

  it('uses HttpOnly cookies without storing tokens in sessionStorage and handles 401 login failures', async () => {
    const fetchMock = vi.fn((input: string | URL | Request, init?: RequestInit) => {
      const url = urlOf(input)
      expect(init?.credentials).toBe('include')
      if (url.endsWith('/api/v1/auth/me')) return jsonResponse({ message: 'Unauthorized' }, 401)
      if (url.endsWith('/api/v1/auth/login')) return jsonResponse({ message: 'Email or password is incorrect.' }, 401)
      return jsonResponse({}, 404)
    })
    vi.stubGlobal('fetch', fetchMock)
    render(<App />)

    expect(await screen.findByRole('heading', { name: 'Create your account' })).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(screen.getByRole('heading', { name: 'Welcome back' })).toBeInTheDocument()

    fireEvent.change(screen.getByLabelText('Email address'), { target: { value: 'bad@example.com' } })
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'wrong-password-123' } })
    fireEvent.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Email or password is incorrect.')
    expect(sessionStorage.getItem('finpilot.accessToken')).toBeNull()
    expect(sessionStorage.length).toBe(0)
  })

  it('signs in via cookie response without writing JWT to sessionStorage and returns to auth on 401', async () => {
    let signedIn = false
    vi.stubGlobal('fetch', vi.fn((input: string | URL | Request) => {
      const url = urlOf(input)
      if (url.endsWith('/api/v1/auth/me')) return jsonResponse({ id: 'u-1', email: 'test@example.com' }, signedIn ? 200 : 401)
      if (url.endsWith('/api/v1/auth/login')) {
        signedIn = true
        return jsonResponse({ accessToken: 'server-also-sets-cookie', user: { id: 'u-1', email: 'test@example.com' } })
      }
      if (url.endsWith('/api/v1/profile')) return jsonResponse({ message: 'Session expired' }, 401)
      return jsonResponse({}, 404)
    }))

    render(<App />)
    await screen.findByRole('heading', { name: 'Create your account' })
    fireEvent.click(screen.getByRole('button', { name: 'Sign in' }))
    fireEvent.change(screen.getByLabelText('Email address'), { target: { value: 'test@example.com' } })
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'valid-password-123' } })
    fireEvent.click(screen.getByRole('button', { name: 'Sign in' }))

    await waitFor(() => expect(screen.getByRole('heading', { name: 'Welcome back' })).toBeInTheDocument())
    expect(sessionStorage.getItem('finpilot.accessToken')).toBeNull()
    expect(sessionStorage.length).toBe(0)
  })

  it('coerces nullable profile fields to empty strings with no React null input warnings', async () => {
    const consoleError = vi.spyOn(console, 'error').mockImplementation(() => undefined)
    vi.stubGlobal('fetch', vi.fn((input: string | URL | Request) => {
      const url = urlOf(input)
      if (url.endsWith('/api/v1/auth/me')) return jsonResponse({ id: 'u-1', email: 'nulltest@example.com' })
      if (url.endsWith('/api/v1/profile')) {
        return jsonResponse({
          fullName: null, preferredName: null, city: null, state: null, ageRange: null,
          companyName: null, jobTitle: null, industry: null, dependentsCount: null,
          monthlyIncome: '0', monthlyExpenses: '0', savingsBalance: '0',
          liabilitiesBalance: '0', monthlyObligations: '0', employmentType: null,
        })
      }
      if (url.endsWith('/api/v1/goals')) return jsonResponse([])
      if (url.endsWith('/api/v1/financial/summary')) return jsonResponse(baseSummary)
      if (url.includes('/api/v1/investments?')) return jsonResponse([])
      return jsonResponse({}, 404)
    }))

    render(<App />)
    await screen.findByText(/A clearer view of your money/i)
    fireEvent.click(screen.getByRole('button', { name: /My profile/i }))
    expect(await screen.findByLabelText('Full name')).toHaveValue('')
    expect(screen.getByLabelText('City')).toHaveValue('')
    expect(screen.getByLabelText('Company or employer')).toHaveValue('')

    const nullInputErrors = consoleError.mock.calls.filter(call => String(call[0]).includes('should not be null'))
    expect(nullInputErrors).toHaveLength(0)
  })

  it('recovers from Compare API failures via Retry and preserves FD screen when Finn returns 503', async () => {
    let failCompare = true

    vi.stubGlobal('fetch', vi.fn((input: string | URL | Request) => {
      const url = urlOf(input)
      if (url.endsWith('/api/v1/auth/me')) return jsonResponse({ id: 'u-1', email: 'test@example.com' })
      if (url.endsWith('/api/v1/profile')) return jsonResponse(baseProfile)
      if (url.endsWith('/api/v1/goals')) return jsonResponse([])
      if (url.endsWith('/api/v1/financial/summary')) return jsonResponse(baseSummary)
      if (url.includes('/api/v1/investments?')) return jsonResponse([])
      if (url.endsWith('/api/v1/financial/fd-scenario')) {
        return jsonResponse({ maturityAmount: '106398.00', interestEarned: '6398.00', assumptions: 'Quarterly.' })
      }
      if (url.includes('/api/v1/research/funds?')) {
        return jsonResponse({
          items: [fundA, fundB], page: 0, size: 30, totalItems: 2,
          sourceName: 'mfnav.in', sourceTermsUrl: 'https://mfnav.in/terms', selectionNote: 'Unranked.',
        })
      }
      if (url.endsWith('/api/v1/research/funds/122639')) {
        return failCompare ? jsonResponse({ detail: 'Provider temporarily unavailable.' }, 503) : jsonResponse(makeDetail(fundA))
      }
      if (url.endsWith('/api/v1/research/funds/118778')) {
        return failCompare ? jsonResponse({ detail: 'Provider temporarily unavailable.' }, 503) : jsonResponse(makeDetail(fundB))
      }
      if (url.endsWith('/api/v1/assistant/copilot')) {
        return jsonResponse({ detail: 'The assistant is disabled.' }, 503)
      }
      return jsonResponse({}, 404)
    }))

    render(<App />)
    await screen.findByText(/A clearer view of your money/i)

    fireEvent.click(screen.getByRole('button', { name: /Product research/i }))
    await screen.findByText(fundA.schemeName)
    fireEvent.click(screen.getByLabelText(`Compare ${fundA.schemeName}`))
    fireEvent.click(screen.getByLabelText(`Compare ${fundB.schemeName}`))
    const bar = screen.getByRole('region', { name: /Selected schemes for comparison/i })
    fireEvent.click(within(bar).getByRole('button', { name: /Compare selected/i }))

    expect(await screen.findByText(/Provider temporarily unavailable/i)).toBeInTheDocument()
    failCompare = false
    fireEvent.click(screen.getByRole('button', { name: 'Retry' }))
    await screen.findByRole('heading', { name: /Scheme comparison · 5-year view/i })

    fireEvent.click(screen.getByRole('button', { name: /FD calculator/i }))
    await screen.findByText('FD MATURITY BREAKDOWN')
    fireEvent.click(screen.getByRole('button', { name: /Open Finn/i }))
    fireEvent.click(screen.getByRole('button', { name: 'Explain quarterly compounding here' }))
    expect(await screen.findByText(/The assistant is disabled/i)).toBeInTheDocument()
    expect(screen.getByText('FD MATURITY BREAKDOWN')).toBeInTheDocument()
  })

  it('preserves prior Assistant turns if a follow-up request fails with 503', async () => {
    let callCount = 0

    vi.stubGlobal('fetch', vi.fn((input: string | URL | Request) => {
      const url = urlOf(input)
      if (url.endsWith('/api/v1/auth/me')) return jsonResponse({ id: 'u-1', email: 'test@example.com' })
      if (url.endsWith('/api/v1/profile')) return jsonResponse(baseProfile)
      if (url.endsWith('/api/v1/goals')) return jsonResponse([])
      if (url.endsWith('/api/v1/financial/summary')) return jsonResponse(baseSummary)
      if (url.includes('/api/v1/investments?')) return jsonResponse([])
      if (url.endsWith('/api/v1/assistant')) {
        callCount++
        if (callCount === 1) {
          return jsonResponse({
            conversationId: 'conv-1', answer: 'First answer stays visible.',
            assumptions: [], sources: [], warnings: ['Decision support only.'],
            clarificationQuestion: null, researchExamples: [], followUpQuestions: [],
            run: { runId: 'run-1', model: 'test', toolsUsed: [], durationMillis: 20 },
          })
        }
        return jsonResponse({ detail: 'Assistant temporarily unavailable.' }, 503)
      }
      return jsonResponse({}, 404)
    }))

    render(<App />)
    await screen.findByText(/A clearer view of your money/i)
    fireEvent.click(screen.getByRole('button', { name: /Assistant/i }))
    const input = await screen.findByLabelText(/What would you like to understand/i)
    fireEvent.change(input, { target: { value: 'First question' } })
    fireEvent.click(screen.getByRole('button', { name: 'Ask FinPilot' }))
    await screen.findByText('First answer stays visible.')

    fireEvent.change(screen.getByLabelText(/Ask a follow-up/i), { target: { value: 'Second question' } })
    fireEvent.click(screen.getByRole('button', { name: 'Ask FinPilot' }))
    expect(await screen.findByText(/Assistant temporarily unavailable/i)).toBeInTheDocument()
    expect(screen.getByText('First answer stays visible.')).toBeInTheDocument()
  })
})

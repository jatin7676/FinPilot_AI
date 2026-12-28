import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { MarkdownContent } from './MarkdownContent'

export type CopilotTurn = {
  question: string
  answer: string
  warnings: string[]
  sources: string[]
  pageLabel: string
}

export type CopilotApiResponse = {
  conversationId: string
  answer: string
  sources: string[]
  warnings: string[]
  run: { runId: string; model: string; toolsUsed: string[]; durationMillis: number }
}

/**
 * Compact, context-aware side helper distinct from the full strategic Assistant page.
 * Renders as a floating bottom-right trigger + non-blocking right-side drawer.
 */
export function CopilotDrawer({
  open,
  setOpen,
  pageKey,
  pageLabel,
  screenSnapshot,
  starters,
  liftAboveBar,
  turns,
  loading,
  error,
  onSend,
  onClear,
  onEscalate,
}: {
  open: boolean
  setOpen: (value: boolean) => void
  pageKey: string
  pageLabel: string
  screenSnapshot: string
  starters: string[]
  liftAboveBar: boolean
  turns: CopilotTurn[]
  loading: boolean
  error: string
  onSend: (message: string) => void
  onClear: () => void
  onEscalate: (prefill: string) => void
}) {
  const [draft, setDraft] = useState('')
  const inputRef = useRef<HTMLTextAreaElement>(null)
  const feedEndRef = useRef<HTMLDivElement>(null)

  useEffect(() => {
    if (!open) return
    inputRef.current?.focus({ preventScroll: true })
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setOpen(false)
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [open, setOpen])

  useEffect(() => {
    if (open && turns.length > 0) {
      feedEndRef.current?.scrollIntoView?.({ behavior: 'smooth', block: 'end' })
    }
  }, [open, turns.length, loading])

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const trimmed = draft.trim()
    if (!trimmed || loading) return
    onSend(trimmed)
    setDraft('')
  }

  const lastQuestion = turns.length > 0 ? turns[turns.length - 1].question : draft.trim()

  return (
    <>
      {!open && (
        <button
          type="button"
          className={`copilot-fab ${liftAboveBar ? 'lifted' : ''}`}
          aria-label="Open Finn"
          onClick={() => setOpen(true)}
        >
          <span className="copilot-fab-mark" aria-hidden="true">✦</span>
          <span>Ask Finn</span>
        </button>
      )}

      {open && (
        <aside className="copilot-drawer" role="dialog" aria-modal="false" aria-label="Finn">
          <header className="copilot-header">
            <div className="copilot-title-group">
              <span className="copilot-badge-icon" aria-hidden="true">✦</span>
              <div>
                <strong>Finn</strong>
                <small>Quick help · Viewing {pageLabel}</small>
              </div>
            </div>
            <div className="copilot-header-actions">
              {turns.length > 0 && (
                <button type="button" className="copilot-icon-btn" onClick={onClear} disabled={loading} title="Start a new chat with Finn">
                  New
                </button>
              )}
              <button type="button" className="copilot-close-btn" aria-label="Close Finn" onClick={() => setOpen(false)}>
                ×
              </button>
            </div>
          </header>

          {screenSnapshot && (
            <div className="copilot-context-strip" data-page={pageKey}>
              <span className="copilot-context-dot" aria-hidden="true" />
              <span>{screenSnapshot}</span>
            </div>
          )}

          <div className="copilot-body">
            {turns.length === 0 ? (
              <div className="copilot-empty">
                <p>Ask a quick question about what&apos;s on this screen. I keep answers short and tied to your current view.</p>
                <div className="copilot-chips">
                  {starters.map(starter => (
                    <button
                      type="button"
                      key={starter}
                      className="copilot-chip"
                      disabled={loading}
                      onClick={() => onSend(starter)}
                    >
                      {starter}
                    </button>
                  ))}
                </div>
              </div>
            ) : (
              <div className="copilot-feed" aria-live="polite">
                {turns.map((turn, idx) => (
                  <div className="copilot-exchange" key={`${idx}-${turn.question.slice(0, 12)}`}>
                    <div className="copilot-user-bubble">
                      <small>{turn.pageLabel}</small>
                      <p>{turn.question}</p>
                    </div>
                    <div className="copilot-bot-bubble">
                      <MarkdownContent text={turn.answer} />
                      {turn.warnings.length > 0 && (
                        <small className="copilot-warning-note">{turn.warnings[0]}</small>
                      )}
                    </div>
                  </div>
                ))}
                {loading && (
                  <div className="copilot-bot-bubble copilot-thinking" role="status">
                    Thinking…
                  </div>
                )}
                <div ref={feedEndRef} />
              </div>
            )}
            {error && <p className="alert error copilot-error" role="alert">{error}</p>}
          </div>

          <form className="copilot-composer" onSubmit={handleSubmit}>
            <div className="copilot-input-row">
              <textarea
                ref={inputRef}
                rows={2}
                maxLength={1000}
                placeholder={`Ask Finn about ${pageLabel.toLowerCase()}…`}
                aria-label="Ask Finn"
                value={draft}
                onChange={event => setDraft(event.target.value)}
                onKeyDown={event => {
                  if (event.key === 'Enter' && !event.shiftKey) {
                    event.preventDefault()
                    if (draft.trim() && !loading) {
                      onSend(draft.trim())
                      setDraft('')
                    }
                  }
                }}
              />
              <button type="submit" className="copilot-send-btn" disabled={loading || !draft.trim()} aria-label="Send question to Finn">
                ↑
              </button>
            </div>
            <div className="copilot-footer-bar">
              <small>Quick Q&amp;A · Esc to close</small>
              <button
                type="button"
                className="copilot-escalate-btn"
                onClick={() => onEscalate(lastQuestion)}
              >
                Open full Assistant ↗
              </button>
            </div>
          </form>
        </aside>
      )}
    </>
  )
}

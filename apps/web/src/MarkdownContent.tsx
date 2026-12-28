import type { ReactNode } from 'react'

/**
 * Lightweight, zero-dependency, XSS-safe Markdown renderer for Assistant responses.
 * Supports headings, tables, ordered/unordered lists, blockquotes, horizontal rules,
 * bold, italic, inline code, markdown links, and bare http(s) URLs without dangerouslySetInnerHTML.
 */
export function MarkdownContent({ text }: { text: string }) {
  const blocks = parseBlocks(text)
  return <div className="md-content">{blocks.map((block, index) => renderBlock(block, index))}</div>
}

type Block =
  | { type: 'heading'; level: 2 | 3 | 4; text: string }
  | { type: 'hr' }
  | { type: 'quote'; lines: string[] }
  | { type: 'ul'; items: string[] }
  | { type: 'ol'; items: string[] }
  | { type: 'table'; headers: string[]; rows: string[][] }
  | { type: 'paragraph'; lines: string[] }

function isTableSeparator(line: string): boolean {
  const trimmed = line.trim()
  return trimmed.includes('|') && /^\|?[\s:|-]+\|?$/.test(trimmed) && trimmed.includes('-')
}

function splitTableRow(line: string): string[] {
  const trimmed = line.trim().replace(/^\|/, '').replace(/\|$/, '')
  return trimmed.split('|').map(cell => cell.trim())
}

function parseBlocks(source: string): Block[] {
  const lines = source.replace(/\r\n/g, '\n').split('\n')
  const blocks: Block[] = []
  let i = 0

  while (i < lines.length) {
    const raw = lines[i]
    const trimmed = raw.trim()

    if (!trimmed) {
      i++
      continue
    }
    if (/^(-{3,}|\*{3,}|_{3,})$/.test(trimmed)) {
      blocks.push({ type: 'hr' })
      i++
      continue
    }
    const headingMatch = /^(#{1,4})\s+(.+)$/.exec(trimmed)
    if (headingMatch) {
      const level = Math.min(4, Math.max(2, headingMatch[1].length + 1)) as 2 | 3 | 4
      blocks.push({ type: 'heading', level, text: headingMatch[2].trim() })
      i++
      continue
    }
    if (trimmed.includes('|') && i + 1 < lines.length && isTableSeparator(lines[i + 1])) {
      const headers = splitTableRow(raw)
      i += 2
      const rows: string[][] = []
      while (i < lines.length && lines[i].trim().includes('|') && lines[i].trim() !== '') {
        rows.push(splitTableRow(lines[i]))
        i++
      }
      blocks.push({ type: 'table', headers, rows })
      continue
    }
    if (trimmed.startsWith('>')) {
      const quoteLines: string[] = []
      while (i < lines.length && lines[i].trim().startsWith('>')) {
        quoteLines.push(lines[i].trim().replace(/^>\s?/, ''))
        i++
      }
      blocks.push({ type: 'quote', lines: quoteLines })
      continue
    }
    if (/^[-*•]\s+/.test(trimmed)) {
      const items: string[] = []
      while (i < lines.length && /^[-*•]\s+/.test(lines[i].trim())) {
        items.push(lines[i].trim().replace(/^[-*•]\s+/, ''))
        i++
      }
      blocks.push({ type: 'ul', items })
      continue
    }
    if (/^\d+\.\s+/.test(trimmed)) {
      const items: string[] = []
      while (i < lines.length && /^\d+\.\s+/.test(lines[i].trim())) {
        items.push(lines[i].trim().replace(/^\d+\.\s+/, ''))
        i++
      }
      blocks.push({ type: 'ol', items })
      continue
    }

    const paragraphLines: string[] = []
    while (i < lines.length) {
      const next = lines[i].trim()
      if (!next || /^#{1,4}\s+/.test(next) || /^(-{3,}|\*{3,}|_{3,})$/.test(next)
        || next.startsWith('>') || /^[-*•]\s+/.test(next) || /^\d+\.\s+/.test(next)
        || (next.includes('|') && i + 1 < lines.length && isTableSeparator(lines[i + 1]))) {
        break
      }
      paragraphLines.push(next)
      i++
    }
    if (paragraphLines.length) blocks.push({ type: 'paragraph', lines: paragraphLines })
  }
  return blocks
}

function renderBlock(block: Block, key: number): ReactNode {
  switch (block.type) {
    case 'hr':
      return <hr className="md-hr" key={key} />
    case 'heading':
      if (block.level === 2) return <h2 key={key}>{renderInline(block.text)}</h2>
      if (block.level === 3) return <h3 key={key}>{renderInline(block.text)}</h3>
      return <h4 key={key}>{renderInline(block.text)}</h4>
    case 'quote':
      return <blockquote className="md-quote" key={key}>{block.lines.map((line, idx) => <p key={idx}>{renderInline(line)}</p>)}</blockquote>
    case 'ul':
      return <ul className="md-list" key={key}>{block.items.map((item, idx) => <li key={idx}>{renderInline(item)}</li>)}</ul>
    case 'ol':
      return <ol className="md-list" key={key}>{block.items.map((item, idx) => <li key={idx}>{renderInline(item)}</li>)}</ol>
    case 'table':
      return (
        <div className="md-table-wrap" key={key}>
          <table className="md-table">
            <thead>
              <tr>{block.headers.map((header, idx) => <th scope="col" key={idx}>{renderInline(header)}</th>)}</tr>
            </thead>
            <tbody>
              {block.rows.map((row, rowIdx) => (
                <tr key={rowIdx}>
                  {block.headers.map((_, colIdx) => <td key={colIdx}>{renderInline(row[colIdx] ?? '')}</td>)}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )
    case 'paragraph':
      return (
        <p key={key}>
          {block.lines.map((line, idx) => (
            <span key={idx}>
              {idx > 0 && <br />}
              {renderInline(line)}
            </span>
          ))}
        </p>
      )
  }
}

function safeHref(url: string): string | null {
  try {
    const parsed = new URL(url)
    return parsed.protocol === 'https:' || parsed.protocol === 'http:' ? parsed.toString() : null
  } catch {
    return null
  }
}

const inlinePattern = /(\[[^\]]+\]\(https?:\/\/[^\s)]+\)|\*\*[^*]+\*\*|`[^`]+`|\*[^*\n]+\*|https?:\/\/[^\s)<]+)/g

function renderInline(text: string): ReactNode[] {
  const parts: ReactNode[] = []
  let lastIndex = 0
  inlinePattern.lastIndex = 0
  let match: RegExpExecArray | null

  while ((match = inlinePattern.exec(text)) !== null) {
    if (match.index > lastIndex) parts.push(text.slice(lastIndex, match.index))
    const token = match[0]
    if (token.startsWith('[')) {
      const linkMatch = /^\[([^\]]+)\]\((https?:\/\/[^\s)]+)\)$/.exec(token)
      if (linkMatch) {
        const href = safeHref(linkMatch[2])
        parts.push(href ? <a key={match.index} href={href} target="_blank" rel="noreferrer">{linkMatch[1]}</a> : linkMatch[1])
      } else {
        parts.push(token)
      }
    } else if (token.startsWith('**') && token.endsWith('**')) {
      parts.push(<strong key={match.index}>{token.slice(2, -2)}</strong>)
    } else if (token.startsWith('`') && token.endsWith('`')) {
      parts.push(<code className="md-code" key={match.index}>{token.slice(1, -1)}</code>)
    } else if (token.startsWith('*') && token.endsWith('*')) {
      parts.push(<em key={match.index}>{token.slice(1, -1)}</em>)
    } else if (/^https?:\/\//.test(token)) {
      const trailingMatch = /([.,;:!?]+)$/.exec(token)
      const cleanedUrl = trailingMatch ? token.slice(0, -trailingMatch[1].length) : token
      const trailing = trailingMatch ? trailingMatch[1] : ''
      const href = safeHref(cleanedUrl)
      if (href) {
        parts.push(<a key={match.index} href={href} target="_blank" rel="noreferrer">{cleanedUrl}</a>)
        if (trailing) parts.push(trailing)
      } else {
        parts.push(token)
      }
    }
    lastIndex = match.index + token.length
  }

  if (lastIndex < text.length) parts.push(text.slice(lastIndex))
  return parts
}

/** Splits any text containing one or more http(s) URLs into plain spans and clickable links. */
export function LinkedText({ text }: { text: string }) {
  const urlRegex = /(https?:\/\/[^\s);,]+)/g
  const nodes: ReactNode[] = []
  let lastIndex = 0
  let match: RegExpExecArray | null
  while ((match = urlRegex.exec(text)) !== null) {
    if (match.index > lastIndex) nodes.push(text.slice(lastIndex, match.index))
    const href = safeHref(match[1])
    nodes.push(href ? <a key={match.index} href={href} target="_blank" rel="noreferrer">{match[1]}</a> : match[1])
    lastIndex = match.index + match[1].length
  }
  if (lastIndex < text.length) nodes.push(text.slice(lastIndex))
  return <>{nodes}</>
}

export function ButtonSymbol({ symbol }: { symbol: 'plus' | 'minus' | 'close' }) {
  if (symbol === 'close') {
    return <svg className="button-symbol" viewBox="-0.5 0 25 25" width="16" height="16" aria-hidden="true" focusable="false"
      fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round">
      <path d="M3 21.32L21 3.32001" />
      <path d="M3 3.32001L21 21.32" />
    </svg>
  }
  if (symbol === 'plus') {
    return <svg className="button-symbol" viewBox="0 0 24 24" width="16" height="16" aria-hidden="true" focusable="false" fill="currentColor">
      <path fillRule="evenodd" clipRule="evenodd" d="M11.25 12.75V18H12.75V12.75H18V11.25H12.75V6H11.25V11.25H6V12.75H11.25Z" />
    </svg>
  }
  return <svg className="button-symbol" viewBox="0 0 16 16" width="16" height="16" aria-hidden="true" focusable="false"
    fill="none" stroke="currentColor" strokeWidth="2" shapeRendering="crispEdges">
    <path d="M 4 8 H 12" />
  </svg>
}

export function valueFields(value: unknown): Record<string, unknown> {
  return isValueRecord(value) ? value : {}
}

export function isValueRecord(value: unknown): value is Record<string, unknown> {
  return isStructuredValue(value) && !Array.isArray(value)
}

export function isStructuredValue(value: unknown): value is object {
  return value !== null && typeof value === 'object'
}

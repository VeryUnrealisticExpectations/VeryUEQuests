import type { ComponentFieldCatalog, Criterion } from '../types.ts'
import { componentFieldPathKey, criterionLabels, criterionName, describeCriterion, isGroup, rangeText } from '../lib/criteria.ts'
import type { ComponentCondition } from '../lib/criteria.ts'
import { ValueSummary } from './ValueEditor.tsx'
import { isStructuredValue, valueFields } from '../lib/value.ts'

export function CriteriaSummary({ criterion, profiles }: { criterion: Criterion; profiles?: ComponentFieldCatalog }) {
  return <div className="criteria-list criteria-summary">
    <CriterionSummary criterion={criterion} profiles={profiles} root />
  </div>
}

function CriterionSummary({ criterion, profiles, root = false }:
  { criterion: Criterion; profiles?: ComponentFieldCatalog; root?: boolean }) {
  const type = criterionName(criterion.type)
  const title = describeCriterion(criterion)
  if (isGroup(type) && Array.isArray(criterion.value)) {
    const children = criterion.value as Criterion[]
    return <details open={root}>
      <summary className="criteria-row criteria-row-header criteria-summary-line" data-group={type}>
        <span className="criteria-arrow" aria-hidden="true" />
        <span>{title}</span>
      </summary>
      {children.length > 0 && <div className="criteria-children" data-group={type}>
        {children.map((child, index) => <CriterionSummary key={index} criterion={child} profiles={profiles} />)}
      </div>}
    </details>
  }

  const label = criterionLabels[type] ?? type
  const details = type === 'data_component'
    ? componentDetails(valueFields(criterion.value) as Partial<ComponentCondition>, profiles)
    : !criterionLabels[type] && isStructuredValue(criterion.value) ? <ValueSummary value={criterion.value} /> : undefined
  const description = <><span>{title}</span>{title !== label && <small>{label}</small>}</>
  return details
    ? <details>
      <summary className="criteria-row criteria-row-header criteria-summary-line">
        <span className="criteria-arrow" aria-hidden="true" />
        {description}
      </summary>
      <div className="criteria-summary-details">{details}</div>
    </details>
    : <div className="criteria-row criteria-row-header criteria-summary-line">{description}</div>
}

function componentDetails(value: Partial<ComponentCondition>, profiles?: ComponentFieldCatalog) {
  if (Array.isArray(value.fields) && value.fields.length > 0) {
    const specs = profiles?.[value.component ?? '']
    return <dl className="criteria-summary-fields">
      {value.fields.map(check => {
        const key = componentFieldPathKey(check.path)
        const spec = specs?.find(field => componentFieldPathKey(field.path) === key)
        const label = spec?.label ?? (check.path.join('.').replaceAll('_', ' ') || 'Value')
        return <div key={key}>
          <dt>{label}</dt>
          <dd>{check.range ? rangeText(check.range) : <>= <ValueSummary value={check.equals} /></>}</dd>
        </div>
      })}
    </dl>
  }
  if (isStructuredValue(value.equals)) {
    return <ValueSummary value={value.equals} />
  }
}


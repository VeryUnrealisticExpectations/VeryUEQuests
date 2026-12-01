import {useId} from 'react'
import {GRID_SNAP_STEPS} from '../lib/quests.ts'

export function GridSnapSlider({step, onChange}: {step: number; onChange: (step: number) => void}) {
  const id = useId()
  return <div className="grid-snap">
    <label htmlFor={id}>Grid snap: <span>{step ? step : 'Off'}</span></label>
    <div className="grid-snap-control">
      <input id={id} type="range" className="mc-slider" min={0} max={GRID_SNAP_STEPS.length - 1} step={1}
      value={GRID_SNAP_STEPS.findIndex(value => value === step)} aria-label="Grid snap"
      aria-valuetext={step ? `${step} units` : 'Off'}
      onChange={event => onChange(GRID_SNAP_STEPS[Number(event.target.value)])}/>
      <div className="grid-snap-ticks" aria-hidden="true">
        {GRID_SNAP_STEPS.map((value, index) => <span key={value} className="grid-snap-tick"
          style={{left: `${index / (GRID_SNAP_STEPS.length - 1) * 100}%`}}><span>{value || 'Off'}</span></span>)}
      </div>
    </div>
  </div>
}

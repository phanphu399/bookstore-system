import { memo } from 'react'
import { ARCHITECTURE_SCENARIOS } from '../data/architecture-scenarios.ts'
import { Sparkles, ShoppingCart, Cpu, Search } from 'lucide-react'

interface ScenarioSelectorProps {
  selectedId: string
  onSelect: (scenarioId: string) => void
}

const SCENARIO_ICONS: Record<string, typeof Sparkles> = {
  'ai-advisor-flow': Sparkles,
  'semantic-book-search': Search,
  'atomic-order-checkout': ShoppingCart,
  'document-ingestion-worker': Cpu,
}

export const ScenarioSelector = memo(function ScenarioSelector({
  selectedId,
  onSelect,
}: ScenarioSelectorProps) {
  return (
    <div className="flex items-center gap-2 overflow-x-auto pb-1 sm:flex-wrap sm:overflow-visible scrollbar-none">
      {ARCHITECTURE_SCENARIOS.map((sc) => {
        const isSelected = sc.id === selectedId
        const Icon = SCENARIO_ICONS[sc.id] || Sparkles

        return (
          <button
            key={sc.id}
            onClick={() => onSelect(sc.id)}
            className={`flex items-center gap-2 rounded-full border pl-1.5 pr-3 py-1.5 text-xs font-mono font-medium transition-all shrink-0 ${
              isSelected
                ? 'border-indigo-500/70 bg-indigo-500/15 text-indigo-200 shadow-sm'
                : 'border-slate-800/80 bg-slate-900/60 text-slate-400 hover:border-slate-700 hover:bg-slate-800/80 hover:text-slate-200'
            }`}
          >
            <span
              className={`flex h-6 w-6 shrink-0 items-center justify-center rounded-full transition-colors ${
                isSelected ? 'bg-indigo-600 text-white shadow-xs' : 'bg-slate-800 text-slate-400'
              }`}
            >
              <Icon className="h-3.5 w-3.5" />
            </span>
            <span className="truncate font-semibold">{sc.shortTitle}</span>
            <span
              className={`hidden sm:inline rounded-full px-2 py-0.5 text-[9px] font-mono ${
                isSelected ? 'bg-indigo-500/30 text-indigo-300 border border-indigo-500/40' : 'bg-slate-800 text-slate-500 dark:text-slate-400'
              }`}
            >
              {sc.steps.length} BƯỚC
            </span>
          </button>
        )
      })}
    </div>
  )
})
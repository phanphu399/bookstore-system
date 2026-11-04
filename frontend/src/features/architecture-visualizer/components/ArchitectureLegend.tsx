import { memo, useState } from 'react'
import { HelpCircle, ChevronDown, ChevronUp } from 'lucide-react'

export const ArchitectureLegend = memo(function ArchitectureLegend() {
  const [isOpen, setIsOpen] = useState(false)

  return (
    <div className="rounded-2xl border border-slate-800 bg-slate-900/90 shadow-xl backdrop-blur-xl overflow-hidden text-xs">
      <button
        onClick={() => setIsOpen(!isOpen)}
        className="flex w-full items-center justify-between p-3.5 font-semibold text-slate-200 hover:bg-slate-800/60 transition-colors"
      >
        <div className="flex items-center gap-2">
          <HelpCircle className="h-4 w-4 text-indigo-400" />
          <span className="font-mono">Chú thích Luồng gói tin & Giao thức truyền tải (Packet Protocol Legend)</span>
        </div>
        {isOpen ? <ChevronUp className="h-4 w-4 text-slate-400" /> : <ChevronDown className="h-4 w-4 text-slate-400" />}
      </button>

      {isOpen && (
        <div className="border-t border-slate-800 p-4 space-y-3.5 bg-slate-950/60 font-mono text-[11px]">
          {/* 1. Packet Types */}
          <div>
            <span className="font-bold text-slate-400 uppercase tracking-wider block mb-2">
              Phân loại gói tin (Data Packet Matrix)
            </span>
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-2.5">
              <div className="flex items-center gap-2 rounded-lg bg-slate-900 p-2 border border-slate-800">
                <span className="h-2.5 w-2.5 rounded-full bg-sky-400 shadow-[0_0_8px_#38bdf8]" />
                <span className="text-slate-300">HTTP / REST API</span>
              </div>
              <div className="flex items-center gap-2 rounded-lg bg-slate-900 p-2 border border-slate-800">
                <span className="h-2.5 w-2.5 rounded-full bg-amber-400 shadow-[0_0_8px_#fbbf24]" />
                <span className="text-slate-300">JWT / Auth Claim</span>
              </div>
              <div className="flex items-center gap-2 rounded-lg bg-slate-900 p-2 border border-slate-800">
                <span className="h-2.5 w-2.5 rounded-full bg-emerald-400 shadow-[0_0_8px_#34d399]" />
                <span className="text-slate-300">JPA / SQL Query</span>
              </div>
              <div className="flex items-center gap-2 rounded-lg bg-slate-900 p-2 border border-slate-800">
                <span className="h-2.5 w-2.5 rounded-full bg-teal-400 shadow-[0_0_8px_#2dd4bf]" />
                <span className="text-slate-300">1536d Cosine Vector</span>
              </div>
              <div className="flex items-center gap-2 rounded-lg bg-slate-900 p-2 border border-slate-800">
                <span className="h-2.5 w-2.5 rounded-full bg-fuchsia-400 shadow-[0_0_8px_#e879f9]" />
                <span className="text-slate-300">LLM Prompt / Inference</span>
              </div>
              <div className="flex items-center gap-2 rounded-lg bg-slate-900 p-2 border border-slate-800">
                <span className="h-2.5 w-2.5 rounded-full bg-indigo-400 shadow-[0_0_8px_#818cf8]" />
                <span className="text-slate-300">Internal Event / Job</span>
              </div>
              <div className="flex items-center gap-2 rounded-lg bg-slate-900 p-2 border border-slate-800">
                <span className="h-2.5 w-2.5 rounded-full bg-green-400 shadow-[0_0_8px_#4ade80]" />
                <span className="text-slate-300">SSE Stream Response</span>
              </div>
            </div>
          </div>

          {/* 2. Interactive Guidance */}
          <div className="border-t border-slate-800/80 pt-2.5 text-slate-400">
            Click vào node bất kỳ để mở Drawer thông tin chi tiết Bounded Context, quy tắc chống phụ thuộc (anti-coupling) và công nghệ triển khai. Phím <strong className="text-indigo-300">Space</strong> để phát / tạm dừng luồng mô phỏng.
          </div>
        </div>
      )}
    </div>
  )
})

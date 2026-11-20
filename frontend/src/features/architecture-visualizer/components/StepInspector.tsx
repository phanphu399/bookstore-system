import { memo, useState } from 'react'
import {
  Terminal,
  Code2,
  BookOpen,
  Copy,
  Check,
  Zap,
  ArrowRight,
  ShieldCheck,
  Layers,
} from 'lucide-react'
import type { ExecutionStep, StepLogEntry } from '../types/visualizer.types.ts'

interface StepInspectorProps {
  currentStep?: ExecutionStep
  logs: StepLogEntry[]
}

type TabType = 'payload' | 'logs' | 'architecture'

export const StepInspector = memo(function StepInspector({
  currentStep,
  logs,
}: StepInspectorProps) {
  const [activeTab, setActiveTab] = useState<TabType>('payload')
  const [copied, setCopied] = useState(false)

  const onCopy = (text: string) => {
    navigator.clipboard.writeText(text)
    setCopied(true)
    setTimeout(() => setCopied(false), 2000)
  }

  if (!currentStep) {
    return (
      <div className="flex h-44 items-center justify-center rounded-2xl border border-dashed border-slate-800 bg-slate-900/40 p-6 text-center text-slate-400">
        <p className="font-mono text-sm">Nhấn "Bắt đầu" (hoặc phím Space) để khởi động mô phỏng luồng hệ thống.</p>
      </div>
    )
  }

  return (
    <div className="flex flex-col rounded-xl border border-slate-800/80 bg-slate-900/80 shadow-md backdrop-blur-md overflow-hidden">
      {/* Terminal Title Bar Chrome with Traffic Light Dots */}
      <div className="flex items-center justify-between border-b border-slate-800 bg-slate-950 px-3 sm:px-4 py-2">
        <div className="flex items-center gap-2 min-w-0">
          {/* Mac/Unix Style Window Controls */}
          <div className="hidden sm:flex items-center gap-1.5 mr-2 shrink-0">
            <span className="h-2.5 w-2.5 rounded-full bg-rose-500/80 inline-block" />
            <span className="h-2.5 w-2.5 rounded-full bg-amber-500/80 inline-block" />
            <span className="h-2.5 w-2.5 rounded-full bg-emerald-500/80 inline-block" />
          </div>

          <span className="font-mono text-[10px] sm:text-[11px] font-bold text-slate-400 tracking-wider truncate">
            SYSTEM INSPECTOR // {currentStep.category.toUpperCase()}
          </span>
        </div>

        {/* Step Source -> Target Chip */}
        <div className="flex items-center gap-1.5 text-[10px] sm:text-[11px] font-mono font-medium text-slate-400 bg-slate-900 px-2 sm:px-3 py-0.5 sm:py-1 rounded-full border border-slate-800 shrink-0">
          <span className="text-indigo-300 font-semibold">{currentStep.sourceNodeId}</span>
          <ArrowRight className="h-3 w-3 text-slate-600 dark:text-slate-400" />
          <span className="text-slate-200 font-semibold">{currentStep.targetNodeId}</span>
        </div>
      </div>

      {/* Tab Navigation Header (Horizontally scrollable on mobile) */}
      <div className="flex items-center justify-between border-b border-slate-800 bg-slate-900/60 px-3 sm:px-4 py-2 overflow-hidden">
        <div className="flex items-center gap-1.5 overflow-x-auto pb-0.5 scrollbar-none w-full">
          <button
            onClick={() => setActiveTab('payload')}
            className={`flex items-center gap-1.5 rounded-lg px-2.5 sm:px-3 py-1.5 text-xs font-semibold font-mono transition-all shrink-0 ${
              activeTab === 'payload'
                ? 'bg-slate-800 text-slate-100 border border-slate-700'
                : 'text-slate-400 hover:text-slate-200'
            }`}
          >
            <Code2 className="h-3.5 w-3.5 text-indigo-400" />
            <span>Gói dữ liệu (Payload)</span>
          </button>

          <button
            onClick={() => setActiveTab('architecture')}
            className={`flex items-center gap-1.5 rounded-lg px-2.5 sm:px-3 py-1.5 text-xs font-semibold font-mono transition-all shrink-0 ${
              activeTab === 'architecture'
                ? 'bg-slate-800 text-slate-100 border border-slate-700'
                : 'text-slate-400 hover:text-slate-200'
            }`}
          >
            <BookOpen className="h-3.5 w-3.5 text-indigo-400" />
            <span>Giải thích kiến trúc</span>
          </button>

          <button
            onClick={() => setActiveTab('logs')}
            className={`flex items-center gap-1.5 rounded-lg px-2.5 sm:px-3 py-1.5 text-xs font-semibold font-mono transition-all shrink-0 ${
              activeTab === 'logs'
                ? 'bg-slate-800 text-slate-100 border border-slate-700'
                : 'text-slate-400 hover:text-slate-200'
            }`}
          >
            <Terminal className="h-3.5 w-3.5 text-indigo-400" />
            <span>Nhật ký ({logs.length})</span>
          </button>
        </div>
      </div>

      {/* Content Area */}
      <div className="p-4 bg-slate-900/60">
        {/* TAB 1: DATA PACKET PAYLOAD */}
        {activeTab === 'payload' && (
          <div className="space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="flex items-center gap-2">
                <span className="rounded bg-slate-800 px-2 py-0.5 text-xs font-mono font-bold text-slate-300 border border-slate-700/60">
                  {currentStep.packet.protocol}
                </span>
                <span className="text-xs font-mono text-slate-400">
                  Size: <strong className="text-slate-300">{currentStep.packet.size || '1.2 KB'}</strong>
                </span>
              </div>

              {currentStep.packet.payloadPreview && (
                <button
                  onClick={() => onCopy(currentStep.packet.payloadPreview || '')}
                  className="flex items-center gap-1 text-[11px] font-mono text-slate-300 hover:text-white bg-slate-800/90 px-2.5 py-1 rounded-lg border border-slate-700/80 transition-all shadow-xs"
                >
                  {copied ? (
                    <>
                      <Check className="h-3 w-3 text-indigo-400" />
                      <span>Đã sao chép</span>
                    </>
                  ) : (
                    <>
                      <Copy className="h-3 w-3" />
                      <span>Sao chép JSON Payload</span>
                    </>
                  )}
                </button>
              )}
            </div>

            {/* Code Block Payload */}
            <div className="relative rounded-xl border border-slate-800 bg-[#070a12] p-4 font-mono text-xs text-slate-300 shadow-inner overflow-x-auto max-h-56 scrollbar-thin">
              <pre className="leading-relaxed whitespace-pre-wrap">
                {currentStep.packet.payloadPreview || 'No payload body for this control packet.'}
              </pre>
            </div>

            {/* 3-Stage State Transformation Pipeline */}
            {currentStep.stateTransformation && (
              <div className="grid grid-cols-1 md:grid-cols-3 gap-2 border-t border-slate-800/80 pt-3 text-xs font-mono">
                {/* Input State */}
                <div className="rounded-lg bg-slate-950/60 border border-slate-800 p-2.5">
                  <div className="flex items-center gap-1.5 text-[9px] font-bold text-slate-400 uppercase tracking-wider mb-1">
                    <span>Dữ liệu đầu vào (Input)</span>
                  </div>
                  <p className="text-slate-300 text-[11px] font-mono leading-relaxed">
                    {currentStep.stateTransformation.inputState}
                  </p>
                </div>

                {/* Transformation Engine */}
                <div className="rounded-lg bg-slate-950/60 border border-slate-800 p-2.5">
                  <div className="flex items-center gap-1.5 text-[9px] font-bold text-indigo-300 uppercase tracking-wider mb-1">
                    <span>Động cơ xử lý (Transformation)</span>
                  </div>
                  <p className="text-slate-300 text-[11px] font-mono leading-relaxed">
                    {currentStep.stateTransformation.transformation}
                  </p>
                </div>

                {/* Output State */}
                <div className="rounded-lg bg-slate-950/60 border border-emerald-500/40 p-2.5">
                  <div className="flex items-center gap-1.5 text-[9px] font-bold text-emerald-400 uppercase tracking-wider mb-1">
                    <span>Trạng thái đầu ra (Output)</span>
                  </div>
                  <p className="text-slate-200 text-[11px] font-mono leading-relaxed">
                    {currentStep.stateTransformation.outputState}
                  </p>
                </div>
              </div>
            )}

            {/* Business Impact Footer */}
            {currentStep.stateTransformation?.businessImpact && (
              <div className="flex items-center gap-2 rounded-lg bg-indigo-950/30 border border-indigo-500/20 px-3 py-1.5 text-[11px]">
                <span className="font-semibold text-indigo-300 shrink-0">Bảo đảm nghiệp vụ:</span>
                <span className="text-slate-300 truncate">
                  {currentStep.stateTransformation.businessImpact}
                </span>
              </div>
            )}

            <p className="text-xs text-slate-400 leading-relaxed font-sans pt-1">
              {currentStep.description}
            </p>
          </div>
        )}

        {/* TAB 2: ARCHITECTURAL DESIGN & PATTERN */}
        {activeTab === 'architecture' && (
          <div className="space-y-3 font-sans">
            <div className="flex items-center gap-2">
              <span className="rounded bg-slate-800 px-3 py-1 text-xs font-semibold text-slate-200 border border-slate-700/70 flex items-center gap-1.5 font-mono">
                <ShieldCheck className="h-3.5 w-3.5 text-indigo-400" />
                <span>Pattern: {currentStep.technicalExplanation.pattern}</span>
              </span>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-2 gap-3 text-xs">
              <div className="rounded-xl border border-slate-800 bg-slate-950/60 p-3.5">
                <span className="font-semibold text-slate-200 flex items-center gap-1.5 mb-1.5">
                  <Zap className="h-3.5 w-3.5 text-indigo-400" />
                  <span>Tại sao áp dụng thiết kế này?</span>
                </span>
                <p className="text-slate-400 leading-relaxed">
                  {currentStep.technicalExplanation.rationale}
                </p>
              </div>

              <div className="rounded-xl border border-slate-800 bg-slate-950/60 p-3.5">
                <span className="font-semibold text-slate-200 flex items-center gap-1.5 mb-1.5">
                  <Layers className="h-3.5 w-3.5 text-indigo-400" />
                  <span>Chi tiết thực thi mã nguồn:</span>
                </span>
                <p className="text-slate-400 leading-relaxed">
                  {currentStep.technicalExplanation.details}
                </p>
              </div>
            </div>

            {currentStep.technicalExplanation.codeSnippet && (
              <div className="rounded-xl border border-slate-800 bg-[#070a12] p-3.5 font-mono text-xs text-slate-300 overflow-x-auto">
                <pre>{currentStep.technicalExplanation.codeSnippet}</pre>
              </div>
            )}
          </div>
        )}

        {/* TAB 3: LIVE TERMINAL CONSOLE LOGS */}
        {activeTab === 'logs' && (
          <div className="rounded-xl border border-slate-800 bg-[#070a12] p-3.5 font-mono text-xs text-slate-300 shadow-inner max-h-56 overflow-y-auto space-y-1.5 scrollbar-thin">
            {logs.length === 0 ? (
              <div className="text-slate-500 dark:text-slate-400 italic py-2">
                Chưa có log được ghi nhận. Bắt đầu mô phỏng để nhận log.
              </div>
            ) : (
              logs.map((log, idx) => (
                <div key={idx} className="flex items-start gap-2 leading-relaxed">
                  <span className="text-slate-500 dark:text-slate-400 shrink-0">[{log.timestamp}]</span>
                  <span className="shrink-0 font-bold px-1.5 py-0.2 rounded text-[9px] bg-slate-800 text-slate-300 border border-slate-700/60">
                    {log.level}
                  </span>
                  <span className="text-indigo-400 shrink-0 font-semibold">
                    [{log.source}]:
                  </span>
                  <span className="text-slate-300">{log.message}</span>
                </div>
              ))
            )}
          </div>
        )}
      </div>
    </div>
  )
})

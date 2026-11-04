import { ArchitectureVisualizer } from '../components/ArchitectureVisualizer.tsx'
import { Link } from 'react-router-dom'
import { ArrowLeft, BookOpen, Layers, ShieldCheck, Activity, Cpu } from 'lucide-react'

export function ArchitectureVisualizerPage() {
  return (
    <div className="dark min-h-screen bg-[#05070e] text-slate-100 py-3 sm:py-5 px-2 sm:px-6 lg:px-8 selection:bg-indigo-500/30 selection:text-indigo-300 relative overflow-x-hidden">
      {/* 1. Atmospheric Ambient Tech Glows */}
      <div className="pointer-events-none fixed inset-0 z-0 overflow-hidden">
        {/* Top Center Cybernetic Indigo Spotlight */}
        <div className="absolute top-0 left-1/2 -translate-x-1/2 w-[1200px] h-[550px] bg-[radial-gradient(ellipse_at_top,rgba(99,102,241,0.14),transparent_65%)]" />

        {/* Ambient Left Emerald Hue */}
        <div className="absolute bottom-1/4 -left-48 w-[600px] h-[600px] bg-[radial-gradient(circle,rgba(16,185,129,0.06),transparent_60%)]" />

        {/* Ambient Right Cyan/Sky Hue */}
        <div className="absolute top-1/3 -right-48 w-[600px] h-[600px] bg-[radial-gradient(circle,rgba(56,189,248,0.06),transparent_60%)]" />

        {/* Engineering Blueprint Micro-Grid */}
        <div
          className="absolute inset-0 opacity-[0.035]"
          style={{
            backgroundImage:
              'linear-gradient(to right, #94a3b8 1px, transparent 1px), linear-gradient(to bottom, #94a3b8 1px, transparent 1px)',
            backgroundSize: '40px 40px',
          }}
        />
      </div>

      <div className="relative z-10 mx-auto max-w-7xl space-y-3 sm:space-y-3.5">
        {/* 2. Top Navigation & System Health Header */}
        <div className="flex flex-wrap items-center justify-between gap-2 sm:gap-3 rounded-xl border border-slate-800/80 bg-slate-900/70 px-3 sm:px-4 py-2 sm:py-2.5 shadow-lg backdrop-blur-xl">
          <div className="flex items-center gap-2 sm:gap-3">
            <Link
              to="/"
              className="flex items-center gap-1.5 sm:gap-2 text-xs font-mono font-semibold text-slate-400 hover:text-indigo-300 transition-colors"
            >
              <ArrowLeft className="h-4 w-4 shrink-0" />
              <span>&larr; <span className="hidden sm:inline">Cửa hàng </span>(Storefront)</span>
            </Link>

            <span className="hidden sm:inline text-slate-700 dark:text-slate-300">|</span>

            {/* Architecture Badges */}
            <div className="hidden lg:flex items-center gap-1.5 font-mono text-[10px] text-slate-400">
              <span className="flex items-center gap-1 rounded bg-slate-800/80 px-2 py-0.5 border border-slate-700/50">
                <Cpu className="h-3 w-3 text-indigo-400" />
                <span>Spring Boot 3.3.4</span>
              </span>
              <span className="flex items-center gap-1 rounded bg-slate-800/80 px-2 py-0.5 border border-slate-700/50">
                <ShieldCheck className="h-3 w-3 text-emerald-400" />
                <span>Postgres 16 ACID</span>
              </span>
              <span className="flex items-center gap-1 rounded bg-slate-800/80 px-2 py-0.5 border border-slate-700/50">
                <Layers className="h-3 w-3 text-teal-400" />
                <span>Qdrant 1536d</span>
              </span>
            </div>
          </div>

          <div className="flex items-center gap-2 sm:gap-2.5">
            <span className="inline-flex items-center gap-1.5 font-mono text-[10px] sm:text-[11px] text-emerald-400 bg-emerald-500/10 border border-emerald-500/20 rounded-full px-2 sm:px-2.5 py-0.5">
              <Activity className="h-3 w-3 animate-pulse shrink-0" />
              <span className="hidden sm:inline">Cluster </span>Online
            </span>

            <Link
              to="/admin"
              className="flex items-center gap-1 sm:gap-1.5 rounded-lg border border-slate-700/80 bg-slate-800/80 px-2.5 sm:px-3 py-1 font-mono text-xs text-slate-300 hover:bg-slate-700 hover:text-white transition-all shadow-xs"
            >
              <BookOpen className="h-3.5 w-3.5 text-indigo-400 shrink-0" />
              <span><span className="hidden sm:inline">Admin </span>Studio &rarr;</span>
            </Link>
          </div>
        </div>

        {/* 3. Master Visualizer Component */}
        <ArchitectureVisualizer />
      </div>
    </div>
  )
}
